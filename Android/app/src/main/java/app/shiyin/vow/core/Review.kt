package app.shiyin.vow.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.io.InterruptedIOException
import java.util.Locale

enum class Source(val host: String, val label: String) {
    MEMPOOL("mempool.space", "mempool.space"),
    BLOCKSTREAM("blockstream.info", "Blockstream"),
    BTCSCAN("btcscan.org", "BTCScan"),
    BLOCKCHAIN("api.blockchain.info", "Blockchain.com"),
    BLOCKCYPHER("api.blockcypher.com", "BlockCypher");

    fun address(height: Int): String {
        ensure(height in REQUIRED..MAX_HEIGHT)
        val path = when (this) {
            BLOCKCHAIN -> "/haskoin-store/btc/block/height/$height?notx=true"
            BLOCKCYPHER -> "/v1/btc/main/blocks/$height?txstart=1&limit=1"
            else -> "/api/block-height/$height"
        }
        return "https://$host$path"
    }
}

@Serializable
data class Reply(val id: String, val state: String, val hash: String? = null) {
    val conflict get() = state in setOf("mismatch", "height", "different")
    val status get() = when (state) {
        "match" -> "一致"
        "pending" -> "查询中"
        "mismatch" -> "不一致"
        "height" -> "高度不一致"
        "different" -> "记录不一致"
        "timeout" -> "连接超时"
        "limited" -> "请求受限"
        "missing" -> "未查到"
        "invalid" -> "响应无效"
        "service" -> "服务不可用"
        else -> "未连上"
    }
}

@Serializable
data class Report(val height: Int, val expected: String, val rows: List<Reply>, val at: Long) {
    val matches get() = rows.count { it.state == "match" && it.hash == expected }
    val conflicts get() = rows.count { it.conflict || (it.hash != null && it.hash != expected) }
    val pending get() = rows.count { it.state == "pending" }
    val unavailable get() = rows.count { it.state == "offline" || it.state == "timeout" }
    val passed get() = pending == 0 && conflicts == 0 && matches >= 2 &&
        rows.map { it.id } == Source.entries.map { it.host }
}

@Serializable
private data class IndexRow(
    val height: Int, val hash: String, val previous: String? = null, val mainchain: Boolean? = null,
    val prev_block: String? = null, val chain: String? = null
)

class ReviewClient(private val transport: Transport) {
    private fun parse(source: Source, text: String, last: Header, prior: Header): Reply {
        val host = source.host
        val hash: String
        if (source == Source.BLOCKCHAIN || source == Source.BLOCKCYPHER) {
            val item = if (source == Source.BLOCKCHAIN) {
                val all = json.decodeFromString<List<IndexRow>>(text)
                ensure(all.size <= 32)
                if (all.isEmpty()) return Reply(host, "missing")
                val main = all.filter { it.mainchain == true }
                if (main.size > 1) return Reply(host, "different")
                main.single()
            } else {
                json.decodeFromString<IndexRow>(text).also { ensure(it.chain == "BTC.main") }
            }
            hash = item.hash.lowercase(Locale.ROOT)
            ensure(hash.isHash && item.height in 1..MAX_HEIGHT)
            if (item.height != last.height) return Reply(host, "height", hash)
            val previous = if (source == Source.BLOCKCHAIN) item.previous else item.prev_block
            if (hash == last.id && previous != null) {
                val id = previous.lowercase(Locale.ROOT)
                ensure(id.isHash)
                if (id != prior.id) return Reply(host, "different", hash)
            }
        } else {
            hash = text.trim().lowercase(Locale.ROOT)
            ensure(hash.isHash)
        }
        return Reply(host, if (hash == last.id) "match" else "mismatch", hash)
    }

    private suspend fun lookup(source: Source, target: Header, previous: Header): Reply {
        val host = source.host
        return try {
            val res = transport.exchange(Query(source.address(target.height), 8192, 8))
            when (res.status) {
                200 -> try { parse(source, res.body.decodeStrict(), target, previous) }
                    catch (_: Exception) { Reply(host, "invalid") }
                404 -> Reply(host, "missing")
                401, 403, 429 -> Reply(host, "limited")
                else -> Reply(host, "service")
            }
        } catch (e: CancellationException) { throw e }
        catch (_: InterruptedIOException) { Reply(host, "timeout") }
        catch (_: Issue) { Reply(host, "invalid") }
        catch (_: Exception) { Reply(host, "offline") }
    }

    // One report per allowlisted source. Never return after the first two
    // matches: a slower, disagreeing source must still suspend publication.
    suspend fun review(entry: Entry, onUpdate: (Report) -> Unit = {}): Report {
        val verified = Entry.read(entry.backup)
        ensure(verified.complete, "需要完整时间证明和六个连续区块。")
        val last = verified.chain.last()
        val previous = verified.chain[REQUIRED - 2]
        val rows = Source.entries.map { Reply(it.host, "pending") }.toMutableList()
        fun snapshot() = Report(last.height, last.id, rows.toList(), System.currentTimeMillis())
        onUpdate(snapshot())
        coroutineScope {
            Source.entries.forEachIndexed { index, source ->
                launch {
                    val result = lookup(source, last, previous)
                    synchronized(rows) {
                        rows[index] = result
                        onUpdate(snapshot())
                    }
                }
            }
        }
        return snapshot()
    }
}

