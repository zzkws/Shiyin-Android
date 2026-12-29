package app.shiyin.vow

import android.app.Application
import android.content.Context
import androidx.test.runner.AndroidJUnitRunner
import app.shiyin.vow.core.*
import java.io.File
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.delay

class OfflineRunner : AndroidJUnitRunner() {
    override fun newApplication(cl: ClassLoader, className: String, context: Context): Application =
        super.newApplication(cl, LocalApplication::class.java.name, context)
}

// Instrumentation only. Each run has its own directory, and even an unexpected
// request fails locally. Production APKs contain neither fixtures nor switches
// for bypassing the normal network or verification path.
class LocalApplication : Application(), TransportProvider {
    private var subdir = "ui-initial"
    override fun getNoBackupFilesDir(): File = File(cacheDir, subdir).apply { mkdirs() }
    override var transport = FixtureService()
    fun reset() {
        subdir = "ui-" + randomBytes(8).hex
        transport = FixtureService().also { fixture ->
            fixture.sample = assets.open("sample.json").use { Letter.read(it.readBytes()) }
        }
    }
}

class FixtureService : Transport {
    lateinit var sample: Entry
    val requests = CopyOnWriteArrayList<Query>()
    @Volatile var accept = false
    @Volatile var conflict = false
    @Volatile var unreachable = false
    @Volatile var confirmations = 0
    @Volatile var loseAck = false
    @Volatile var denyStop = false
    override suspend fun exchange(request: Query): Response {
        requests += request
        val url = request.url
        if (unreachable) throw IOException()
        if (request.share) {
            val body = json.decodeFromString<Map<String, String>>(requireNotNull(request.body).decodeStrict())
            val code = Grant(body.getValue("grant")).code
            val stop = url.endsWith("/stop")
            if (loseAck || (stop && denyStop)) throw IOException()
            return Response(200, """{"code":"$code","stopped":$stop}""".utf8)
        }
        if (request.calendar && url.endsWith("/digest")) {
            if (!accept) throw IOException()
            require(request.body?.size == 32)
            val host = url.removeSuffix("/digest").utf8
            val len = byteArrayOf((host.size + 1).toByte(), host.size.toByte())
            return Response(200, "0083dfe30d2ef90c8e".unhex(9) + len + host)
        }
        if (request.calendar) return if (confirmations == 0) Response(404) else Response(404,
            "Timestamped by transaction ${"a".repeat(64)}; waiting for 6 confirmations".utf8)
        val first = sample.chain.first()
        if ("/tx/" in url) return Response(200,
            """{"confirmed":true,"block_height":${first.height},"block_hash":"${first.id}"}""".utf8)
        if (url.endsWith("/tip/height")) return Response(200, (first.height + confirmations - 1).toString().utf8)
        if (url.contains("/api/blocks/")) return Response(404)
        val last = sample.chain.last()
        val source = Source.entries.find { it.address(last.height) == url } ?: error("Unexpected test request")
        if (source == Source.BTCSCAN && conflict) {
            delay(120)
            return Response(200, "0".repeat(64).utf8)
        }
        return if (source in listOf(Source.MEMPOOL, Source.BLOCKSTREAM)) Response(200, last.id.utf8)
            else Response(404)
    }
}
