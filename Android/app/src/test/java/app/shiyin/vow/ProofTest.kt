package app.shiyin.vow

import app.shiyin.vow.core.*
import app.shiyin.vow.data.*
import java.io.File
import java.io.IOException
import java.util.Collections
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

private fun fixture() = Letter.read(root.resolve("Web/kit/vow.html").readBytes())
private val headers get() = root.resolve("Web/tests/confirmation-headers.json").readText()
private fun index(entry: Entry, q: Query, count: Int = 6): Response {
    val first = entry.chain.first()
    val value = when {
        q.url.endsWith("/height") -> (first.height + count - 1).toString()
        q.url.endsWith("/block-height/${first.height}") -> first.id
        q.url.endsWith("/block/${first.id}/header") -> first.raw
        q.url.contains("/blocks/") -> json.parseToJsonElement(headers).let {
            kotlinx.serialization.json.JsonArray((it as kotlinx.serialization.json.JsonArray).takeLast(count))
        }.toString()
        q.url.contains("/tx/") -> """{"confirmed":true,"block_height":${first.height},"block_hash":"${first.id}"}"""
        else -> return Response(404)
    }
    return Response(200, value.utf8)
}
private fun pass(q: Query, e: Entry): Response {
    val h = e.chain.last()
    val previous = e.chain[4].id
    val value = when {
        "blockchain.info" in q.url -> """[{"mainchain":true,"height":${h.height},"hash":"${h.id}","previous":"$previous"}]"""
        "blockcypher.com" in q.url -> """{"chain":"BTC.main","height":${h.height},"hash":"${h.id}","prev_block":"$previous"}"""
        else -> h.id
    }
    return Response(200, value.utf8)
}

class ProofTest {
    @Test fun traceCanOnlyReadPublicBatchIdentifiers() = runBlocking {
        val v = fixture()
        val h = v.chain.first()
        val batch = Observation(h.height, h.id, 8, emptyList(), "a".repeat(64), 6, "Bob")
        val requests = mutableListOf<Query>()
        val feed = TraceFeed({ q -> requests += q; Response(200, "ok".utf8) }, batch)
        val base = "https://mempool.space/api/"
        val path = "blocks/${h.height + 5}"
        assertNull(feed.read("https://example.org/api/" + path))
        assertNull(feed.read(base + path + "?doc=" + v.id))
        assertNull(feed.read(base + "tx/${v.id}/hex"))
        assertNotNull(feed.read(base + path))
        assertNotNull(feed.read(base + "tx/${batch.txid}/merkle-proof"))
        assertEquals(2, requests.size)
        assertTrue(requests.all { it.body == null && !it.share && !it.calendar && it.limit <= 32768 })
    }

    @Test fun unavailableHeadersCannotFreezeAnUnverifiedCalendarUpgrade() = runBlocking {
        val e = fixture()
        val pending = Entry.read(e.backup.copy(proof = "", bitcoinHeader = null))
        val p = pending.pending.first { e.backup.proof.decode64().take(it.path.size) == it.path.toList() }
        val result = ProofClient { q ->
            if (q.calendar && q.url.endsWith(p.message))
                Response(200, e.backup.proof.decode64().drop(p.path.size).toByteArray())
            else Response(503)
        }.poll(pending)
        assertTrue(result.unavailable)
        assertFalse(result.verified)
        assertEquals(pending.backup, result.entry.backup)
    }
    @Test fun onlyOneFixedCalendarAnd32BytesAreSubmitted() = runBlocking {
        val e = Entry.read(Backup(sign()))
        var calls = 0
        val receipt = fixture().pending.first { it.name == "Bob" }.receipt
        val client = ProofClient { q ->
            calls++
            assertEquals("https://bob.btc.calendar.opentimestamps.org/digest", q.url)
            assertArrayEquals(e.id.unhex(32), q.body)
            assertEquals(4096, q.limit)
            assertTrue(q.calendar && !q.share)
            Response(200, receipt.decode64())
        }
        assertEquals(receipt, client.submit(e, 0))
        val stamped = Entry.read(e.backup.copy(stamps = listOf(receipt)))
        assertTrue(runCatching { client.submit(stamped, 1) }.isFailure)
        assertEquals(1, calls)
    }

    @Test fun sixConfirmationsForBatchStillNeedFullProof() = runBlocking {
        val e = fixture()
        val pending = Entry.read(e.backup.copy(proof = "", bitcoinHeader = null))
        val client = ProofClient { q ->
            assertNull(q.body)
            if (q.calendar) Response(404, "Timestamped by transaction ${"a".repeat(64)}; waiting for 6 confirmations".utf8)
            else index(e, q)
        }
        val update = client.poll(pending)
        assertEquals(6, update.observation!!.confirmations)
        assertEquals(6, update.observation!!.headers.size)
        assertTrue(update.observation!!.batch)
        assertFalse(update.verified)
        assertFalse(Record(pending).updated(update).ready)
        rejects { Letter.render(template(), update.entry) }
    }

    @Test fun verifyUpgradeAndRequireMatchingTwoSourceSeries() = runBlocking {
        val e = fixture()
        val pending = Entry.read(e.backup.copy(proof = "", bitcoinHeader = null))
        val p = pending.pending.first { e.backup.proof.decode64().take(it.path.size) == it.path.toList() }
        val client = ProofClient { q ->
            assertNull(q.body)
            if (q.calendar) {
                if (q.url.endsWith(p.message)) Response(200, e.backup.proof.decode64().drop(p.path.size).toByteArray())
                else Response(404)
            } else index(e, q)
        }
        val result = client.poll(pending)
        assertTrue(result.verified)
        assertEquals(e.chain, result.entry.chain)
        assertTrue(Record(pending).updated(result).ready)
        assertEquals(e.backup.doc, result.entry.backup.doc)
        assertEquals(e.backup.stamps, result.entry.backup.stamps)
        assertEquals(e.received, result.entry.received)
    }

    @Test fun aShortChainOneSourceOrConflictingProviderCannotAuthorizeExport() = runBlocking {
        val e = fixture()
        val partial = Entry.read(e.backup.copy(bitcoinHeader = null))
        for (count in 1..5) {
            val result = ProofClient { index(e, it, count) }.poll(partial)
            assertEquals(count, result.observation!!.confirmations)
            assertFalse(result.verified)
            assertFalse(result.entry.complete)
        }
        val one = ProofClient { if ("blockstream.info" in it.url) throw IOException() else index(e, it) }.poll(partial)
        assertFalse(one.verified)
        val bad = ProofClient {
            if ("blockstream.info" in it.url && it.url.endsWith("/header")) Response(200, e.chain.last().raw.utf8)
            else index(e, it)
        }
        assertTrue((runCatching { bad.poll(partial) }.exceptionOrNull() as Issue).conflict)
    }

    @Test fun waitForAllReviewSourcesAndRememberConflictAcrossOfflineRetry() = runBlocking {
        val e = fixture()
        val queries = Collections.synchronizedList(mutableListOf<String>())
        val conflict = ReviewClient { q ->
            queries.add(q.url)
            assertNull(q.body)
            if ("btcscan.org" in q.url) { delay(15); Response(200, "0".repeat(64).utf8) } else pass(q, e)
        }.review(e)
        assertEquals(5, queries.size)
        assertTrue(queries.all { e.chain.last().height.toString() in it && e.id !in it })
        assertEquals(4, conflict.matches)
        assertEquals(1, conflict.conflicts)
        assertFalse(conflict.passed)
        val locked = History(checkedAt = 1L).reviewed(e, conflict)
        assertFalse(Record(e, locked).ready)
        assertFalse(Record(e, locked).publishable)
        val offline = ReviewClient { throw IOException() }.review(e)
        val retry = locked.reviewed(e, offline)
        assertTrue(retry.conflict)
        val good = ReviewClient { pass(it, e) }.review(e)
        assertEquals(5, good.matches)
        assertTrue(Record(e, retry.reviewed(e, good)).ready)
        assertFalse(good.copy(rows = List(5) { good.rows.first() }).passed)
        val one = ReviewClient { if ("mempool.space" in it.url) pass(it, e) else Response(429) }.review(e)
        assertFalse(one.passed)
        assertEquals(1, one.matches)
    }

    @Test fun postingAndStoppingRequireSignedAuthorizationAndConfirmedCode() = runBlocking {
        val key = TestSigner()
        val v = sign(key)
        val b = Backup(v).copy(stamps = fixture().backup.stamps.take(1)).markReceived(v, key)
        val entry = Entry.read(b)
        val grant = Grant.create(entry, key)
        val out = File("build/interop").apply { mkdirs() }
        val service = Publication { q ->
            assertTrue(q.share && !q.calendar)
            val path = q.url.substringAfterLast('/')
            out.resolve("$path.json").writeBytes(q.body!!)
            Response(200, """{"code":"${grant.code}","stopped":${path == "stop"}}""".utf8)
        }
        service.post(entry, grant, key, false)
        service.post(entry, grant, key, true)
        assertNotEquals(grant.code, Grant.create(entry, key).code)
        assertFalse("grant" in Letter.backup(entry).decodeStrict())
        assertFalse(grant.token in grant.url)
        val untrusted = Publication { Response(200, """{"code":"wrong"}""".utf8) }
        assertTrue(runCatching { untrusted.post(entry, grant, key, false) }.isFailure)
        assertTrue(runCatching { service.post(entry, grant, TestSigner(), true) }.isFailure)
    }
}

