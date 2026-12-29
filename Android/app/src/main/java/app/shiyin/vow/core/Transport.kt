package app.shiyin.vow.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit

data class Query(
    val url: String, val limit: Int, val timeout: Int = 10,
    val body: ByteArray? = null, val calendar: Boolean = false, val share: Boolean = false
)
data class Response(val status: Int, val body: ByteArray = byteArrayOf()) {
    fun success(): ByteArray {
        ensure(status == 200, if (status == 429) "服务繁忙，请稍后重试。" else OFFLINE)
        return body
    }
}

fun interface Transport { suspend fun exchange(request: Query): Response }

fun InputStream.bounded(limit: Int): ByteArray {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val count = read(buffer)
        if (count == -1) return output.toByteArray()
        ensure(count > 0 && output.size() + count <= limit, "文件或响应过大。")
        output.write(buffer, 0, count)
    }
}

// No cookies, redirects, cache or retries, including on a failed digest POST.
// The only public operations build URLs from fixed service names and bounded
// values. Neither an imported document nor WebView can supply a network URL.
class HttpsTransport : Transport {
    private val client = OkHttpClient.Builder()
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
        .connectTimeout(8, TimeUnit.SECONDS).build()

    override suspend fun exchange(request: Query): Response = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(request.url).header("Cache-Control", "no-store")
        if (request.calendar) builder.header("Accept", "application/vnd.opentimestamps.v1")
        if (request.share) builder.header("X-Shiyin-Client", "Android/1").header("Accept", "application/json")
        request.body?.let {
            val mime = if (request.share) "application/json" else "application/octet-stream"
            builder.post(it.toRequestBody(mime.toMediaType()))
        }
        val http = builder.build()
        ensure(http.isHttps)
        val call = client.newCall(http)
        call.timeout().timeout(request.timeout.toLong(), TimeUnit.SECONDS)
        call.execute().use { result ->
            val max = when {
                result.code == 200 -> request.limit
                result.code == 404 && request.calendar -> 256
                else -> return@use Response(result.code)
            }
            val body = result.body ?: return@use Response(result.code)
            if (body.contentLength() > max && result.code == 404) return@use Response(404)
            ensure(body.contentLength() <= max)
            Response(result.code, body.byteStream().bounded(max))
        }
    }
}

