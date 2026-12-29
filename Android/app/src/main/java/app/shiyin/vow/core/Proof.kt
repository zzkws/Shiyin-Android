package app.shiyin.vow.core

import kotlinx.serialization.Serializable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Instant

const val REQUIRED = 6
const val MAX_HEIGHT = 10_000_000
val calendars = linkedMapOf(
    "https://alice.btc.calendar.opentimestamps.org" to "Alice",
    "https://bob.btc.calendar.opentimestamps.org" to "Bob",
    "https://finney.calendar.eternitywall.com" to "Finney"
)

data class Step(val tag: Int, val size: Int, val hash: String?)
data class Pending(
    val server: String, val message: String, val path: ByteArray, val receipt: String, val steps: List<Step>
) {
    val name get() = calendars.getValue(server)
    // Decode only a recognized calendar index. It is neither a local clock
    // observation nor an independent time proof.
    val calendarAt: Instant? get() {
        if (message.length != 88 || steps.size < 3) return null
        val (a, b, c) = steps.takeLast(3)
        if (a.tag != 8 || a.hash != message.substring(8, 72) || b.tag != 0xf1 || b.size != 36 ||
            c.tag != 0xf0 || c.size != 44) return null
        return Instant.ofEpochSecond(message.take(8).toLong(16))
    }
}

data class Proof(val height: Int, val root: String, val data: String, val steps: List<Step>) {
    val candidate: String? get() {
        var i = steps.lastIndex
        while (i >= 2 && steps[i].tag == 8 && steps[i-1].tag == 8 &&
            steps[i-2].tag in 0xf0..0xf1 && steps[i-2].size == 64) i -= 3
        return if (i >= 2 && steps[i].tag == 8 && steps[i-1].tag == 8 && steps[i-2].size >= 70)
            steps[i].hash?.unhex(32)?.reversedArray()?.hex else null
    }
}

// Bounded parser for the project's OpenTimestamps profile. Every path starts
// from SHA-256 of the exact signed bytes. Unknown remote hosts are rejected.
class Ots(raw: ByteArray, digest: ByteArray) {
    private class Cursor(val bytes: ByteArray) {
        var i = 0
        fun take(n: Int): ByteArray {
            ensure(n in 0..(bytes.size - i))
            return bytes.copyOfRange(i, i + n).also { i += n }
        }
        fun one(): Int {
            ensure(i < bytes.size)
            return bytes[i++].toInt() and 255
        }
        fun variable(max: Int): Int {
            var value = 0L
            for (index in 0..4) {
                val b = one()
                value = value or ((b.toLong() and 127) shl (7 * index))
                ensure(value <= max)
                if (b < 128) {
                    ensure(index == 0 || b > 0)
                    return value.toInt()
                }
            }
            throw Issue(INVALID)
        }
        fun chunk(max: Int) = take(variable(max))
        fun finish() = ensure(i == bytes.size)
    }

    private val waiting = mutableListOf<Pending>()
    private val paths = mutableListOf<Proof>()
    val pending: List<Pending> get() = waiting
    val proof: Proof? get() = paths.firstOrNull()
    private var steps = 0

    init {
        ensure(raw.size <= 32768 && digest.size == 32)
        val cursor = Cursor(raw)
        visit(cursor, digest, byteArrayOf(), emptyList())
        cursor.finish()
        ensure(waiting.isNotEmpty() || paths.isNotEmpty(), "时间证明格式无效。")
    }

    private fun visit(c: Cursor, message: ByteArray, path: ByteArray, trace: List<Step>) {
        ensure(trace.size <= 160 && message.size <= 4096)
        do {
            ensure(++steps <= 320 && waiting.size + paths.size < 16)
            var tag = c.one()
            val more = tag == 0xff
            if (more) tag = c.one()
            val start = c.i - 1
            if (tag == 0) {
                val kind = c.take(8).hex
                val payload = Cursor(c.chunk(1024))
                val encoded = (path + c.bytes.copyOfRange(start, c.i)).base64
                when (kind) {
                    "0588960d73d71901" -> {
                        val height = payload.variable(MAX_HEIGHT)
                        payload.finish()
                        ensure(height > 0 && message.size == 32)
                        paths += Proof(height, message.reversedArray().hex, encoded, trace)
                    }
                    "83dfe30d2ef90c8e" -> {
                        val server = payload.chunk(200).decodeStrict()
                        payload.finish()
                        ensure(server in calendars && message.size in 1..128)
                        waiting += Pending(server, message.hex, path, encoded, trace)
                    }
                }
            } else {
                val next = when (tag) {
                    8 -> message.sha256
                    0xf0, 0xf1 -> {
                        val part = c.chunk(4096)
                        ensure(part.isNotEmpty() && part.size + message.size <= 4096)
                        if (tag == 0xf0) message + part else part + message
                    }
                    0xf2 -> message.reversedArray()
                    0xf3 -> message.hex.utf8
                    else -> throw Issue("时间证明格式无效。")
                }
                val step = Step(tag, next.size, if (tag == 8) next.hex else null)
                visit(c, next, path + c.bytes.copyOfRange(start, c.i), trace + step)
            }
        } while (more)
    }
}

@Serializable
data class Header(val height: Int, val id: String, val raw: String, val seconds: Long) {
    val date get() = Instant.ofEpochSecond(seconds)
    val root get() = raw.substring(72, 136).unhex(32).reversedArray().hex

    companion object {
        fun checked(raw: String, height: Int, prior: Header? = null): Header {
            consistent(height in 1..MAX_HEIGHT)
            val data = raw.unhex(80)
            val buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            val degree = data[75].toInt() and 255
            val mantissa = buffer.getInt(72) and 0xffffff
            consistent(degree in 3..29 && mantissa in 0x8000..0x7fffff && (degree != 29 || mantissa <= 0xffff))
            val target = ByteArray(32)
            for (i in 0..2) target[32 - degree + i] = data[74 - i]
            val hash = data.sha256.sha256.reversedArray().hex
            consistent(hash <= target.hex)
            if (prior != null) {
                consistent(height == prior.height + 1 && data.copyOfRange(4, 36).reversedArray().hex == prior.id)
                consistent(height % 2016 == 0 || raw.substring(144, 152) == prior.raw.substring(144, 152))
            }
            return Header(height, hash, raw, buffer.getInt(68).toLong() and 0xffffffffL)
        }
    }
}

@Serializable
data class Snapshot(val height: Int, val hash: String, val header: String, val successors: List<String>? = null) {
    fun verified(proof: Proof): List<Header> {
        consistent(height == proof.height && (successors == null || successors.size == REQUIRED - 1))
        val first = Header.checked(header, height)
        consistent(first.id == hash && first.root == proof.root)
        val chain = mutableListOf(first)
        for (next in successors.orEmpty()) chain += Header.checked(next, height + chain.size, chain.last())
        return chain
    }
}

// Ownership, review results and sharing capabilities never enter Backup.
class Entry private constructor(
    val backup: Backup, val vow: Vow, val received: Instant?, val pending: List<Pending>,
    val proof: Proof?, val chain: List<Header>
) {
    val id get() = vow.id
    val complete get() = proof != null && chain.size == REQUIRED
    private val strength get() = when {
        complete -> 4
        chain.isNotEmpty() -> 3
        proof != null -> 2
        pending.isNotEmpty() -> 1
        else -> 0
    }
    fun merged(incoming: Entry): Entry {
        ensure(backup.doc == incoming.backup.doc)
        if (incoming.strength <= strength) return this
        return read(incoming.backup.copy(
            stamps = backup.stamps.ifEmpty { incoming.backup.stamps },
            receiptNote = backup.receiptNote ?: incoming.backup.receiptNote
        ))
    }
    fun detached(): ByteArray {
        val magic = "004f70656e54696d657374616d7073000050726f6f6600bf89e2e884e892940108"
        ensure(backup.hasEvidence, "尚未收到回执。")
        return magic.unhex(magic.length / 2) + id.unhex(32) +
            backup.proof.ifEmpty { backup.stamps.first() }.decode64()
    }
    companion object {
        fun read(b: Backup): Entry {
            ensure(b.v == 1 && b.stamps.size <= 4)
            val vow = Vow.parse(b.doc)
            ensure(b.tx.isEmpty() || b.tx.isHash)
            ensure(b.ar.isEmpty() || (vow.mode == "public" && b.ar.decode64(32).size == 32))
            val digest = vow.id.unhex(32)
            val pending = b.stamps.map { Ots(it.decode64(4096), digest).pending.firstOrNull()
                ?: throw Issue("时间戳回执无法核对，请检查原文件。") }
            val proof = if (b.proof.isEmpty()) null else
                Ots(b.proof.decode64(), digest).proof ?: throw Issue("时间证明不完整。")
            val chain = b.bitcoinHeader?.verified(proof ?: throw Issue(INVALID)).orEmpty()
            return Entry(b, vow, b.received(vow), pending, proof, chain)
        }
    }
}

