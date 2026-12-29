package app.shiyin.vow.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import java.nio.ByteBuffer
import java.nio.ByteOrder

@Serializable
data class Observation(
    val height: Int?, val hash: String?, val confirmations: Int, val sources: List<String>,
    val txid: String? = null, val target: Int? = null, val calendar: String? = null,
    val headers: List<Header> = emptyList()
) {
    val batch get() = calendar != null
}
data class Update(val entry: Entry, val observation: Observation?, val unavailable: Boolean = false) {
    val verified get() = entry.complete && observation?.batch == false &&
        observation.sources.distinct().size >= 2 && observation.confirmations >= REQUIRED &&
        observation.headers == entry.chain
}

@Serializable
private data class TxStatus(val confirmed: Boolean, val block_height: Int? = null, val block_hash: String? = null)

@Serializable
private data class BlockInfo(
    val id: String, val height: Int, val version: Long, val previousblockhash: String,
    val merkle_root: String, val timestamp: Long, val bits: Long, val nonce: Long
) {
    fun checked(expected: Int, prior: Header?): Header {
        consistent(height == expected && listOf(version, timestamp, bits, nonce).all { it in 0L..0xffffffffL })
        val raw = ByteBuffer.allocate(80).order(ByteOrder.LITTLE_ENDIAN).putInt(version.toInt())
            .put(previousblockhash.unhex(32).reversedArray()).put(merkle_root.unhex(32).reversedArray())
            .putInt(timestamp.toInt()).putInt(bits.toInt()).putInt(nonce.toInt()).array()
        val header = Header.checked(raw.hex, height, prior)
        consistent(id == header.id)
        return header
    }
}

private val providers = listOf("mempool.space", "blockstream.info")

// While the original proof is pending, TraceKit can independently check
// the public batch transaction. It may only request these six fixed GETs.
// Neither an opened HTML file nor a completed proof gets a network feed.
class TraceFeed(private val transport: Transport, batch: Observation) {
    private val requests: Map<String, Query> = buildMap {
        val txid = batch.txid ?: return@buildMap
        val height = batch.height ?: return@buildMap
        if (!batch.batch || !txid.isHash || batch.hash?.isHash != true || height !in 1..MAX_HEIGHT ||
            batch.confirmations < 1) return@buildMap
        val tip = height + minOf(REQUIRED, batch.confirmations) - 1
        if (tip > MAX_HEIGHT) return@buildMap
        for (host in providers) {
            val base = "https://$host/api/"
            for ((path, limit) in listOf("blocks/$tip" to 32768, "tx/$txid/hex" to 32768,
                    "tx/$txid/merkle-proof" to 5000)) {
                val url = base + path
                put(url, Query(url, limit, timeout = 8))
            }
        }
    }

    suspend fun read(url: String): ByteArray? {
        val query = requests[url] ?: return null
        return transport.exchange(query).success()
    }
}
private val advisory = Regex("Timestamped by transaction ([0-9a-f]{64}); waiting for ([1-9][0-9]{0,2}) confirmations")

// An unavailable provider is inconclusive. An explicit contradiction blocks
// certification even if another provider has already returned a valid result.
private suspend fun <T, R : Any> collectResults(items: Collection<T>, read: suspend (T) -> R?): List<R> =
    coroutineScope {
        items.map { item ->
            async {
                try { read(item) }
                catch (e: CancellationException) { throw e }
                catch (e: Issue) { if (e.conflict) throw e else null }
                catch (_: Exception) { null }
            }
        }.awaitAll().filterNotNull()
    }

class ProofClient(private val transport: Transport) {
    private suspend fun get(host: String, path: String, max: Int = 256) =
        transport.exchange(Query("https://$host/api/$path", max)).success().decodeStrict().trim()

    suspend fun submit(entry: Entry, attempt: Int): String {
        ensure(!entry.backup.hasEvidence && attempt >= 0, "已经收到回执，请直接查询进度。")
        val server = calendars.keys.elementAt(listOf(1, 0, 2)[attempt % 3])
        val digest = entry.id.unhex(32)
        val response = transport.exchange(Query("$server/digest", 4096, 15, digest, calendar = true))
        return Ots(response.success(), digest).pending.firstOrNull { it.server == server }?.receipt
            ?: throw Issue("回执与时间戳服务不符。")
    }

    private suspend fun tip(host: String, height: Int): Int {
        val tip = get(host, "blocks/tip/height", 32).toInt()
        ensure(tip in height..MAX_HEIGHT)
        return tip
    }

    private suspend fun tx(host: String, id: String): TxStatus {
        ensure(id.isHash)
        return json.decodeFromString(get(host, "tx/$id/status", 1200))
    }

    private suspend fun batch(bytes: ByteArray, calendar: String): Observation? {
        if (bytes.size > 256) return null
        val match = advisory.matchEntire(bytes.decodeToString().trim()) ?: return null
        val (id, count) = match.destructured
        val target = count.toInt()
        if (target > 144) return null
        val results = collectResults(providers) { host ->
            val status = tx(host, id)
            val h = status.block_height
            if (!status.confirmed) {
                ensure(h == null && status.block_hash == null)
                Observation(null, null, 0, listOf(host), id, target, calendar)
            } else {
                ensure(h != null && h in 1..MAX_HEIGHT && status.block_hash?.isHash == true)
                Observation(h, status.block_hash, tip(host, h!!) - h + 1, listOf(host), id, target, calendar)
            }
        }
        val first = results.firstOrNull() ?: return null
        consistent(results.all { it.height == first.height && it.hash == first.hash })
        return first.copy(confirmations = results.minOf { it.confirmations }, sources = results.flatMap { it.sources })
    }

    // The calendar's 404 advisory can inform progress, never evidence.
    private data class Upgrade(val proof: Proof? = null, val observation: Observation? = null)
    private suspend fun upgrade(p: Pending, digest: ByteArray): Upgrade {
        val result = transport.exchange(Query("${p.server}/timestamp/${p.message}", 28500, 12, calendar = true))
        if (result.status == 404) return Upgrade(observation = batch(result.body, p.name))
        val tree = Ots(p.path + result.success(), digest)
        return Upgrade(proof = tree.proof)
    }

    private suspend fun chain(height: Int, hash: String, count: Int): List<Header> {
        ensure(height in 1..MAX_HEIGHT && count in 1..REQUIRED && height + count - 1 <= MAX_HEIGHT && hash.isHash)
        val lists = collectResults(providers) { host ->
            val infos = json.decodeFromString<List<BlockInfo>>(get(host, "blocks/${height + count - 1}", 32768))
            ensure(infos.size in count..32)
            val rows = mutableListOf<Header>()
            for (info in infos.take(count).asReversed()) {
                rows.add(info.checked(height + rows.size, rows.lastOrNull()))
            }
            consistent(rows.first().id == hash)
            rows.toList()
        }
        if (lists.size < 2) return emptyList()
        consistent(lists[0] == lists[1])
        return lists[0]
    }

    private data class Index(val host: String, val header: Header, val count: Int)
    private suspend fun block(proof: Proof, host: String): Index {
        val hash = get(host, "block-height/${proof.height}", 128)
        ensure(hash.isHash)
        val header = Header.checked(get(host, "block/$hash/header"), proof.height)
        consistent(header.id == hash && header.root == proof.root)
        return Index(host, header, tip(host, proof.height) - proof.height + 1)
    }

    suspend fun poll(entry: Entry): Update {
        ensure(entry.backup.hasEvidence && !entry.complete, "不需要更新进度。")
        val proof = entry.proof ?: run {
            val reports = collectResults(entry.pending) { upgrade(it, entry.id.unhex(32)) }
            val path = reports.firstNotNullOfOrNull { it.proof }
            if (path == null) {
                var observation = reports.mapNotNull { it.observation }.maxByOrNull { it.confirmations }
                if (observation != null && observation.height != null && observation.hash != null && observation.sources.size >= 2) {
                    observation = observation.copy(headers = chain(observation.height!!, observation.hash!!, observation.confirmations.coerceAtMost(REQUIRED)))
                }
                return Update(entry, observation, unavailable = reports.isEmpty())
            }
            path
        }
        val indexes = collectResults(providers) { block(proof, it) }
        // Do not pin a calendar's new path until we can compare its root
        // with a checked header. A later poll can ask the calendar again.
        if (indexes.isEmpty()) return Update(entry, null, unavailable = true)
        val data = entry.backup.copy(proof = entry.backup.proof.ifEmpty { proof.data })
        val header = indexes.first().header
        consistent(indexes.all { it.header == header })
        entry.chain.firstOrNull()?.let { consistent(it == header) }
        val count = indexes.minOf { it.count }
        val rows = if (indexes.size == 2) chain(header.height, header.id, count.coerceAtMost(REQUIRED)) else emptyList()
        val candidate = proof.candidate
        val txid = candidate?.takeIf {
            collectResults(providers) { host ->
                val status = tx(host, it)
                status.confirmed && status.block_height == header.height && status.block_hash == header.id
            }.any { found -> found }
        }
        val observation = Observation(header.height, header.id, count, indexes.map { it.host }, txid,
            headers = rows.ifEmpty { listOf(header) })
        val successors = if (rows.size == REQUIRED) rows.drop(1).map { it.raw } else null
        val snapshot = Snapshot(header.height, header.id, header.raw, successors)
        return Update(Entry.read(data.copy(bitcoinHeader = snapshot)), observation)
    }
}

