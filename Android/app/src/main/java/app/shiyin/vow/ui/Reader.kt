package app.shiyin.vow.ui

import android.annotation.SuppressLint
import android.view.ContextThemeWrapper
import android.view.MotionEvent
import android.view.View
import android.content.Context
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import app.shiyin.vow.*
import app.shiyin.vow.R
import app.shiyin.vow.core.*
import app.shiyin.vow.data.Record
import java.util.Base64
import kotlinx.coroutines.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

@Serializable
private data class TraceState(
    val record: Backup, val batch: Observation?, val online: Boolean,
    val confirmations: Int?, val exportable: Boolean
)
@Serializable
private data class ReaderState(
    val id: String, val conflict: Boolean, val checking: Boolean, val review: Report?, val time: Long?
)

private const val REFRESH = "shiyin://review"
private const val READER = "https://appassets.androidplatform.net/reader.html"

// The signed HTML reader already understands the iOS refresh message. For the
// in-app copy only, translate that one fixed message into a consumed navigation.
// No JS-to-Java object, arbitrary URL handler, file access or WebView networking.
private fun inAppPreview(template: String, item: Record): String {
    val hook = "window.webkit={messageHandlers:{shiyin:{postMessage:function(m){if(m==='refresh')location.href='$REFRESH'}}}};"
    val hash = Base64.getEncoder().encodeToString(hook.utf8.sha256)
    val local = template.replaceFirst("script-src 'sha256-", "script-src 'sha256-$hash' 'sha256-")
        .replaceFirst("<body>", "<body data-shiyin-reader><script>$hook</script>")
    return Letter.render(local, item.entry)
}

@Composable
fun Reader(vm: ShiyinModel, item: Record, trace: Boolean) {
    val h = item.history
    val obs = h.observation
    val report = vm.reports[item.id] ?: h.review
    val checking = vm.tasks[item.id] == Task.REVIEW
    val state = if (trace) "" else json.encodeToString(ReaderState(item.id, h.conflict, checking, report, report?.at))
    val canRead = remember { runCatching { WebView.getCurrentWebViewPackage() != null }.getOrDefault(false) }
    var useNative by remember(trace, item.id) { mutableStateOf(!canRead) }
    val html by produceState<String?>(null, trace, item.entry.backup, if (trace) obs else null, item.ready, useNative) {
        if (useNative) return@produceState
        val exportable = vm.owns && item.ready
        value = withContext(Dispatchers.IO) {
            runCatching {
                if (trace) {
                    val data = TraceState(item.entry.backup, obs?.takeIf { it.batch }, item.ready,
                        obs?.confirmations, exportable)
                    vm.asset("TraceKit.html").replace("%%SY_TRACE%%", json.encodeToString(data).utf8.base64)
                } else inAppPreview(vm.asset("LetterKit.html"), item)
            }.getOrDefault("")
        }
    }
    Column(Modifier.fillMaxSize().background(palette.paper)) {
        if (!trace) TopBar("凭证预览", close = true, onBack = vm::back) {
            Row(Modifier.background(palette.soft, CircleShape)) {
                CircleButton(Symbol.SIGN, "签名详情", false, palette.red) { vm.push(Panel.SIGNATURE) }
                if (vm.owns && item.ready) {
                    Spacer(Modifier.width(19.dp))
                    CircleButton(Symbol.SHARE, "分享", false, palette.red) { vm.push(Panel.SHARE) }
                }
            }
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val page = html
            when {
                useNative || page == "" -> NativeReader(vm, item, trace)
                page == null -> ReaderProgress(trace)
                else -> key(page) { TrustedReader(page, state, if (trace) vm.traceFeed(item) else null, { useNative = true }) {
                    if (!trace && vm.preview && vm.current?.id == item.id && vm.panel == null) vm.review()
                } }
            }
        }
    }
}

@Composable
private fun ReaderProgress(trace: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator(color = palette.red)
        Note(if (trace) "正在打开证明过程…" else "正在打开凭证…")
    }
}

// A vertically draggable Compose sheet must not take over a scroll that
// started in the proof reader. The sheet header remains draggable.
private class DocumentView(context: Context) : WebView(ContextThemeWrapper(context, R.style.ShiyinTheme)) {
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) parent?.requestDisallowInterceptTouchEvent(true)
        return super.dispatchTouchEvent(event)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun BoxScope.TrustedReader(page: String, state: String, feed: TraceFeed?, fallback: () -> Unit, refresh: () -> Unit) {
    val color = palette.paper.toArgb()
    val currentRefresh by rememberUpdatedState(refresh)
    val open = LocalUriHandler.current
    val preview = state.isNotEmpty()
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(loaded) {
        if (!loaded) { delay(25_000); fallback() }
    }
    AndroidView<View>(modifier = Modifier.fillMaxSize(), factory = { context ->
        val browser = try { DocumentView(context) }
        catch (_: RuntimeException) { return@AndroidView View(context).apply { post { fallback() } } }
        browser.apply {
            // Only the scrolling document uses software rendering. Some GPU
            // drivers composite a blank layer over a fully loaded WebView.
            setLayerType(View.LAYER_TYPE_SOFTWARE, null)
            setBackgroundColor(color)
            settings.apply {
                javaScriptEnabled = true
                javaScriptCanOpenWindowsAutomatically = false
                allowContentAccess = false
                allowFileAccess = false
                domStorageEnabled = false
                blockNetworkLoads = true
                setSupportMultipleWindows(false)
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (!preview || !request.isForMainFrame || !request.hasGesture()) return true
                    val uri = request.url
                    if (uri.toString() == REFRESH) currentRefresh()
                    else if (uri.scheme == "https" && uri.authority in setOf(
                            "mempool.space", "opentimestamps.org", "shiyin-vow.zzkws.chatgpt.site"
                        )) runCatching { open.openUri(uri.toString()) }
                    return true
                }
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                    when {
                        request.isForMainFrame && request.url.toString() == READER ->
                            WebResourceResponse("text/html", "utf-8", page.byteInputStream()).apply {
                                responseHeaders = mapOf("Cache-Control" to "no-store")
                            }
                        request.url.scheme == "data" && !request.isForMainFrame -> null
                        feed != null && !request.isForMainFrame && request.method == "GET" -> {
                            // WebView calls this on a worker thread. The native client
                            // reconstructs the GET and sends no headers from the reader.
                            val bytes = runCatching { runBlocking { feed.read(request.url.toString()) } }.getOrNull()
                            WebResourceResponse("text/plain", "utf-8", bytes?.inputStream()).apply {
                                responseHeaders = mapOf("Cache-Control" to "no-store",
                                    "Access-Control-Allow-Origin" to "https://appassets.androidplatform.net")
                            }
                        }
                        else -> WebResourceResponse("text/plain", "utf-8", null)
                    }
                override fun onPageFinished(view: WebView, url: String) {
                    val handler = if (preview) "shiyinReceive" else "shiyinTrace"
                    view.evaluateJavascript("typeof window.$handler === 'function'") {
                        if (it == "true") loaded = true else fallback()
                    }
                }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError) {
                    if (request.isForMainFrame) fallback()
                }
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    fallback()
                    return true
                }
            }
            loadUrl(READER)
        }
    }, onRelease = { (it as? WebView)?.destroy() }, update = {
        // State contains only allowlisted source results, hashes, counts and
        // booleans. No draft, username, file content, or executable input.
        if (loaded && preview && it is WebView) it.evaluateJavascript("window.shiyinReceive($state)", null)
    })
    if (!loaded) Box(Modifier.fillMaxSize().background(palette.paper), contentAlignment = Alignment.Center) {
        ReaderProgress(!preview)
    }
}

