package app.shiyin.vow.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.bouncycastle.math.ec.rfc8032.Ed25519
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.Normalizer
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Base64
import java.util.Locale

const val DEFAULT_TITLE = "我的誓言"
const val FIRST_KEY = "我的签名"
const val NO_KEY = "这份誓言需要签署时的密钥，请在原设备上打开。"
const val INVALID = "凭证格式无效，请确认文件完整。"
const val DISAGREEMENT = "区块记录与证明不一致，已暂停导出和分享。"
const val STORAGE_ERROR = "本机未能保存，请检查存储空间。"
const val OFFLINE = "暂时无法核对，请联网后重试。"

class Issue(message: String, val conflict: Boolean = false) : Exception(message)
fun ensure(condition: Boolean, message: String = INVALID) {
    if (!condition) throw Issue(message)
}
fun consistent(condition: Boolean) {
    if (!condition) throw Issue(DISAGREEMENT, conflict = true)
}
fun Throwable.userMessage(fallback: String = INVALID): String =
    if (this is Issue) message ?: fallback else fallback

val json = Json { encodeDefaults = true; explicitNulls = false; ignoreUnknownKeys = true }
private val random = SecureRandom()
fun randomBytes(size: Int) = ByteArray(size).also(random::nextBytes)
val String.utf8: ByteArray get() = toByteArray(Charsets.UTF_8)
fun ByteArray.decodeStrict(): String = Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(this)).toString()
val ByteArray.base64: String get() = Base64.getUrlEncoder().withoutPadding().encodeToString(this)
val ByteArray.sha256: ByteArray get() = MessageDigest.getInstance("SHA-256").digest(this)
fun String.decode64(max: Int = 32768): ByteArray {
    ensure(isNotEmpty() && length <= (max * 4 + 2) / 3)
    val bytes = try { Base64.getUrlDecoder().decode(this) } catch (_: IllegalArgumentException) { throw Issue(INVALID) }
    ensure(bytes.size <= max && bytes.base64 == this)
    return bytes
}
private const val HEX = "0123456789abcdef"
val ByteArray.hex: String get() = buildString(size * 2) {
    for (b in this@hex) {
        append(HEX[(b.toInt() ushr 4) and 15])
        append(HEX[b.toInt() and 15])
    }
}
fun String.unhex(size: Int): ByteArray {
    ensure(length == size * 2)
    return ByteArray(size) { i ->
        val a = HEX.indexOf(this[i * 2])
        val b = HEX.indexOf(this[i * 2 + 1])
        ensure(a >= 0 && b >= 0)
        ((a shl 4) + b).toByte()
    }
}
val String.isHash: Boolean get() = length == 64 && all { it in HEX }
val String.cleaned: String get() = replace("\r\n", "\n").replace('\r', '\n').trim { it.isWhitespace() || it == '\u0085' }
val String.effectiveTitle: String get() = trim { it.isWhitespace() || it == '\u0085' || it == '\u200b' }.ifEmpty { DEFAULT_TITLE }
val String.scalars: Int get() = codePointCount(0, length)
val String.visible: Boolean get() = codePoints().anyMatch {
    !Character.isWhitespace(it) && !Character.isSpaceChar(it) && Character.getType(it) != Character.FORMAT.toInt() &&
        it !in 0xfe00..0xfe0f && it !in 0xe0100..0xe01ef && it !in 0x115f..0x1160 &&
        it !in 0x17b4..0x17b5 && it !in 0x180b..0x180f && it !in intArrayOf(0x034f, 0x3164, 0xffa0)
}
private fun validate(value: String, max: Int, multiline: Boolean = false) {
    ensure(value.scalars <= max, "最多可写 $max 个字。")
    ensure(value.utf8.decodeStrict() == value && value.none { c ->
        when (c.code) {
            10 -> !multiline
            in 0..31, in 127..159, in 0x2028..0x202e, in 0x2066..0x2069, 0xfeff -> true
            else -> false
        }
    }, "请移除不可见的控制符后再试。")
}
private val dateFormat = DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.CHINA).withZone(ZoneOffset.ofHours(8))
private val timeFormat = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm:ss", Locale.CHINA).withZone(ZoneOffset.ofHours(8))
fun day(date: Instant = Instant.now()): String = dateFormat.format(date)
fun time(date: Instant): String = timeFormat.format(date)
fun time(millis: Long): String = time(Instant.ofEpochMilli(millis))

@Serializable
data class Draft(
    val title: String = DEFAULT_TITLE,
    val text: String = "",
    val by: String = "",
    val selected: String? = null
) {
    fun prepared(): Draft {
        val input = copy(title = title.effectiveTitle, text = text.cleaned, by = by.cleaned)
        validate(input.title, 32)
        validate(input.text, 240, true)
        validate(input.by, 20)
        ensure(input.title.visible, "请填写可见的标题，或清空以恢复「我的誓言」。")
        ensure(input.text.visible, "请先写下你的誓言。")
        ensure(input.by.visible, "请填写发誓人的名字或昵称。")
        return input
    }
}

@Serializable
data class Profile(val key: String, val name: String) {
    val fingerprint get() = key.decode64(32).sha256.hex
    val shortId get() = fingerprint.take(8).uppercase(Locale.ROOT)
}

fun profileName(input: String, profiles: List<Profile>, except: String? = null): String {
    val name = Normalizer.normalize(input.cleaned, Normalizer.Form.NFC)
    ensure(name.isNotEmpty(), "给这把密钥起个名字，方便以后选择。")
    ensure(name.scalars <= 16 && name.utf8.size <= 160, "密钥名称最多写 16 个字。")
    validate(name, 16)
    ensure(name.visible && name.none { it.code in intArrayOf(0x061c, 0x200b, 0x200e, 0x200f) }, "请用一行看得见的文字给密钥命名。")
    fun comparable(s: String) = Normalizer.normalize(s, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
    ensure(profiles.none { it.key != except && comparable(it.name) == comparable(name) }, "已经有一把同名密钥，换个名字就能分清了。")
    return name
}

// The signing implementation opens a device-protected seed only for the
// duration of a single operation. Views and portable records see public data.
interface Signer {
    val key: String
    fun sign(message: ByteArray): String
}

object Signatures {
    fun publicKey(seed: ByteArray): String {
        ensure(seed.size == Ed25519.SECRET_KEY_SIZE, NO_KEY)
        return ByteArray(Ed25519.PUBLIC_KEY_SIZE).also { Ed25519.generatePublicKey(seed, 0, it, 0) }.base64
    }
    fun sign(seed: ByteArray, message: ByteArray): String {
        ensure(seed.size == Ed25519.SECRET_KEY_SIZE, NO_KEY)
        return ByteArray(Ed25519.SIGNATURE_SIZE).also {
            Ed25519.sign(seed, 0, message, 0, message.size, it, 0)
        }.base64
    }
    fun verify(key: String, message: ByteArray, signature: String): Boolean {
        val publicKey = key.decode64(32)
        val sig = signature.decode64(64)
        return publicKey.size == 32 && sig.size == 64 && Ed25519.validatePublicKeyFull(publicKey, 0) &&
            Ed25519.verify(sig, 0, publicKey, 0, message, 0, message.size)
    }
    fun test(signer: Signer, expected: String) {
        ensure(signer.key == expected, NO_KEY)
        val challenge = "SHIYIN-DEVICE-CHECK/1\n".utf8 + randomBytes(32)
        ensure(verify(expected, challenge, signer.sign(challenge)), NO_KEY)
    }
}

// A parsed Vow is constructed only from bytes that passed signature checks.
// In particular, no title is ever invented for a signed SHIYIN/1 original.
class Vow private constructor(
    val doc: String, val id: String, val created: Instant, val mode: String,
    val key: String, val nonce: String, val by: String, val title: String?,
    val text: String, val signature: String
) {
    val displayBy get() = by.ifEmpty { "匿名" }
    val number get() = id.take(12).uppercase(Locale.ROOT)
    val fingerprint get() = key.decode64(32).sha256.hex
    fun matches(input: String) = input.cleaned == key || fingerprint.equals(input.cleaned, ignoreCase = true)

    companion object {
        fun sign(draft: Draft, signer: Signer, now: Instant = Instant.now()): Vow {
            val input = draft.prepared()
            ensure(input.selected == null || input.selected == signer.key, NO_KEY)
            val body = listOf(
                "SHIYIN/2", "Time: ${now.truncatedTo(ChronoUnit.SECONDS)}", "Mode: link",
                "Key: ${signer.key}", "Nonce: ${randomBytes(16).base64}", "By: ${input.by}",
                "Title: ${input.title}", "", input.text
            ).joinToString("\n")
            return parse((body + "\n\nSignature: " + signer.sign(body.utf8) + "\n").utf8.base64)
        }
        fun parse(doc: String): Vow {
            val raw = doc.decode64(1500)
            val s = raw.decodeStrict()
            val marker = "\n\nSignature: "
            val end = s.lastIndexOf(marker)
            ensure(end > 0 && s.endsWith("\n") && '\r' !in s)
            val body = s.take(end)
            val parts = body.split('\n')
            val v2 = parts[0] == "SHIYIN/2"
            val gap = if (v2) 7 else 6
            ensure((v2 || parts[0] == "SHIYIN/1") && parts.size >= gap + 2 && parts[gap].isEmpty())
            fun field(index: Int, name: String): String {
                ensure(parts[index].startsWith("$name: "))
                return parts[index].drop(name.length + 2)
            }
            val date = field(1, "Time")
            val created = Instant.parse(date)
            ensure(date.length == 20 && created.toString() == date)
            val mode = field(2, "Mode")
            ensure(mode == "link" || mode == "public")
            val key = field(3, "Key")
            val nonce = field(4, "Nonce")
            ensure(nonce.decode64(16).size == 16)
            val by = field(5, "By")
            val title = if (v2) field(6, "Title") else null
            if (title != null) {
                validate(title, 32)
                ensure(title.effectiveTitle == title && title.visible)
            }
            val text = parts.drop(gap + 1).joinToString("\n")
            validate(text, 240, true)
            validate(by, 20)
            ensure(text.isNotEmpty() && text.cleaned == text && by.cleaned == by)
            val signature = s.substring(end + marker.length, s.length - 1)
            ensure(Signatures.verify(key, body.utf8, signature), "签名不匹配，誓言或署名可能被改动。")
            return Vow(doc, raw.sha256.hex, created, mode, key, nonce, by, title, text, signature)
        }
    }
}

@Serializable
data class Backup(
    val v: Int, val doc: String, val tx: String, val ar: String, val stamps: List<String>,
    val proof: String, val bitcoinHeader: Snapshot? = null, val receiptNote: String? = null
) {
    constructor(vow: Vow) : this(1, vow.doc, "", "", emptyList(), "")
    val hasEvidence get() = stamps.isNotEmpty() || proof.isNotEmpty()
    fun markReceived(vow: Vow, signer: Signer, at: Instant = Instant.now()): Backup {
        ensure(doc == vow.doc && signer.key == vow.key && stamps.isNotEmpty() && receiptNote == null)
        val seconds = at.epochSecond
        ensure(seconds in 1_000_000_000..9_999_999_999)
        val sig = signer.sign(note(vow.id, seconds))
        return copy(receiptNote = "t${seconds}_$sig").also { it.received(vow) }
    }
    fun received(vow: Vow): Instant? {
        val value = receiptNote ?: return null
        ensure(hasEvidence && value.length == 98 && value.startsWith("t") && value[11] == '_')
        val seconds = value.substring(1, 11)
        ensure(seconds.matches(Regex("[1-9][0-9]{9}")))
        ensure(Signatures.verify(vow.key, note(vow.id, seconds.toLong()), value.drop(12)), "设备的回执时间签名不匹配。")
        return Instant.ofEpochSecond(seconds.toLong())
    }
    private fun note(id: String, sec: Long) = "SHIYIN-RECEIPT/1\nDocument: $id\nReceived: $sec\n".utf8
}

