package app.shiyin.vow.core

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.encodeToJsonElement
import java.text.Normalizer

object Letter {
    const val MAX_SIZE = 1_800_000
    private const val MARKER = "<meta name=\"shiyin-proof\" content=\""
    private val variables = Regex("%%SY_([A-Z]+)%%")

    fun fileBase(v: Vow): String {
        val name = Normalizer.normalize(v.by, Normalizer.Form.NFC)
            .replace(Regex("[^\\p{L}\\p{N}\\p{M}\\p{So}·]+"), "_")
            .replace(Regex("^[_·\\p{M}]+|[_·]+$"), "")
            .ifEmpty { if (v.by.isEmpty()) "匿名" else "已署名" }
        val day = time(v.created).take(10).replace('.', '-')
        return "誓言印章-$day-$name-${v.number}"
    }

    // iOS uses sorted JSON keys inside the portable reader. Matching the
    // order also reproduces its original HTML bytes for the same evidence.
    private fun ordered(value: JsonElement): JsonElement = if (value is JsonObject) {
        JsonObject(value.toSortedMap().mapValues { ordered(it.value) })
    } else value
    fun backup(entry: Entry) = ordered(json.encodeToJsonElement(entry.backup)).toString().utf8

    private fun escape(value: String) = value.replace("&", "&amp;")
        .replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;")

    private fun fields(v: Vow) = mapOf(
        "TITLE" to ("vow-title" to escape(v.title.orEmpty())),
        "TEXT" to ("oath" to escape(v.text)),
        "BY" to ("signer" to escape(v.displayBy)),
        "DATE" to ("created" to time(v.created)),
        "SERIAL" to ("serial" to v.number)
    )

    // The bytes of an incoming HTML file are data only. No DOM, file URI,
    // browser preview, external resource or sender-provided script is loaded.
    // Route by the format we verified, even if the document picker reported
    // a generic MIME type. Backups open on the receipt, HTML in the reader.
    data class Import(val entry: Entry, val html: Boolean = false)

    fun read(bytes: ByteArray): Entry = inspect(bytes).entry

    fun inspect(bytes: ByteArray): Import {
        ensure(bytes.size in 1..MAX_SIZE, "请选择不超过 1.8 MB 的非空凭证。")
        val raw = bytes.decodeStrict()
        if (raw.trimStart().startsWith('{')) return Import(fromJson(bytes))
        if (raw.startsWith("SHIYIN/")) return Import(Entry.read(Backup(Vow.parse(bytes.base64))))
        val index = raw.indexOf(MARKER)
        ensure(index >= 0 && index == raw.lastIndexOf(MARKER), "请选择由誓言印章生成的 HTML 凭证。")
        val start = index + MARKER.length
        val end = raw.indexOf("\">", start)
        ensure(end in start + 1..start + 114667)
        val record = fromJson(raw.substring(start, end).decode64(86000))
        for ((key, item) in fields(record.vow)) {
            val (id, expected) = item
            val prefix = " id=\"$id\">"
            val at = raw.indexOf(prefix)
            if (key == "TITLE" && at < 0 && record.vow.title == null) continue
            ensure(at >= 0 && at == raw.lastIndexOf(prefix) && raw.startsWith(expected + "</", at + prefix.length),
                "页面显示与签名原件不一致，请索取原始文件。")
        }
        return Import(record, html = true)
    }

    private fun fromJson(bytes: ByteArray): Entry {
        ensure(bytes.size < 86000, "誓言备份过大。")
        return Entry.read(json.decodeFromString<Backup>(bytes.decodeStrict()))
    }

    // Reconstruct a complete local reader using only the trusted application
    // template. Export additionally requires current authorization in Vault.
    fun render(template: String, entry: Entry): String {
        val checked = Entry.read(entry.backup)
        ensure(checked.complete && entry.id == checked.id, "需要完整时间证明和六个连续区块。")
        val first = checked.chain.first()
        val last = checked.chain.last()
        val values = fields(checked.vow).mapValues { it.value.second }.toMutableMap()
        values["HINT"] = "文件附有区块 #${first.height} 至 #${last.height} 的区块头。首个区块时间约为 ${time(first.date)}（北京时间）。"
        values["PACK"] = backup(checked).base64
        val html = variables.replace(template) {
            values.remove(it.groupValues[1]) ?: throw Issue("凭证模板损坏。")
        }
        ensure(values.isEmpty() && read(html.utf8).backup == checked.backup, "生成的凭证无法核对。")
        return html
    }
}

