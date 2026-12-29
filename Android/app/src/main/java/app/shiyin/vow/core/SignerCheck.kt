package app.shiyin.vow.core

// No identity claim, answer, or live challenge is persisted. The caller's
// wall clock and a monotonic clock both bound a single verification session.
class SignerCheck(
    private val vow: Vow,
    private val wall: () -> Long = System::currentTimeMillis,
    private val elapsed: () -> Long = { System.nanoTime() / 1_000_000L }
) {
    private val opened = wall()
    private val start = elapsed()
    private var used = false
    val request = "SYQ1." + vow.id.unhex(32).base64 + "." + randomBytes(16).base64
    val expires = opened + DURATION
    val active: Boolean get() {
        if (wall() !in opened until expires || elapsed() - start !in 0 until DURATION) used = true
        return !used
    }

    fun cancel() { used = true }
    fun check(reply: String) {
        ensure(active, "核对码已失效，请重新生成。")
        val text = reply.cleaned
        val matched = text.startsWith("SYA1.") && text.length == 91 && runCatching {
            Signatures.verify(vow.key, message(vow, request), text.drop(5))
        }.getOrDefault(false)
        ensure(matched, "核对未通过。请确认是同一份誓言和本次核对码。")
        used = true
    }

    companion object {
        const val DURATION = 300_000L
        private fun message(vow: Vow, input: String): ByteArray {
            val request = input.cleaned
            val missing = "请粘贴对方为这份誓言生成的核对码。"
            ensure(request.length == 71, missing)
            val parts = request.split('.')
            ensure(parts.size == 3 && parts.first() == "SYQ1" && parts[2].decode64(16).size == 16, missing)
            ensure(parts[1] == vow.id.unhex(32).base64, "核对码属于另一份誓言，请打开对应的原件。")
            return "SHIYIN-KEY-CHECK/1\nDocument: ${vow.id}\nChallenge: ${parts[2]}\n".utf8
        }
        fun answer(vow: Vow, request: String, signer: Signer): String {
            val data = message(vow, request)
            ensure(vow.key == signer.key, NO_KEY)
            val reply = signer.sign(data)
            ensure(Signatures.verify(vow.key, data, reply), NO_KEY)
            return "SYA1.$reply"
        }
        fun claim(vow: Vow, signer: Signer) {
            val session = SignerCheck(vow)
            session.check(answer(vow, session.request, signer))
        }
    }
}

