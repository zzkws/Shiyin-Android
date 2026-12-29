package app.shiyin.vow.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

private const val SITE = "https://shiyin-vow.zzkws.chatgpt.site/"

@Serializable
data class Grant(val token: String, val confirmed: Boolean = false) {
    val code get() = "SHIYIN-VIEW/1\nGrant: $token\n".utf8.sha256.base64
    val url get() = "${SITE}s#$code"
    fun verify(vow: Vow) {
        val parts = token.split('.')
        ensure(parts.size == 2 && parts[0].decode64(16).size == 16 &&
            Signatures.verify(vow.key, message(vow, parts[0]), parts[1]), "无法确认本机保存的分享授权。")
    }
    companion object {
        private fun message(v: Vow, nonce: String) = "SHIYIN-SHARE/2\nDocument: ${v.id}\nNonce: $nonce\n".utf8
        fun create(entry: Entry, signer: Signer): Grant {
            val v = entry.vow
            ensure(entry.backup.hasEvidence && v.by.isNotEmpty() && v.mode == "link" && signer.key == v.key)
            val nonce = randomBytes(16).base64
            return Grant(nonce + "." + signer.sign(message(v, nonce))).also { it.verify(v) }
        }
    }
}

@Serializable
private data class Confirmation(val code: String, val stopped: Boolean = false)

class Publication(private val transport: Transport) {
    suspend fun post(entry: Entry, grant: Grant, key: Signer, stop: Boolean) {
        val checked = Entry.read(entry.backup)
        val v = checked.vow
        ensure(key.key == v.key, NO_KEY)
        grant.verify(v)
        val values = if (stop) {
            val signature = key.sign("SHIYIN-REVOKE/1\nDocument: ${v.id}\nGrant: ${grant.token}\n".utf8)
            mapOf("id" to v.id, "key" to v.key, "grant" to grant.token, "stop" to signature)
        } else {
            ensure(checked.backup.hasEvidence && v.by.isNotEmpty() && v.mode == "link")
            Signatures.test(key, v.key)
            mapOf("doc" to v.doc, "stamp" to checked.pending.firstOrNull()?.receipt.orEmpty(),
                "proof" to checked.backup.proof, "receiptNote" to checked.backup.receiptNote.orEmpty(),
                "grant" to grant.token)
        }
        val endpoint = if (stop) "stop" else "share"
        val request = Query("${SITE}api/$endpoint", 180, if (stop) 20 else 40,
            body = json.encodeToString(values).utf8, share = true)
        val response = transport.exchange(request)
        ensure(response.status != 403, "分享服务尚未开放 Android 访问。原件仍保存在本机。")
        val reply = json.decodeFromString<Confirmation>(response.success().decodeStrict())
        ensure(reply.code == grant.code && reply.stopped == stop, "分享结果与本机不符，请重试。")
    }
}

