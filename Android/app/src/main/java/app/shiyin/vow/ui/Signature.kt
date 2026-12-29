package app.shiyin.vow.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.shiyin.vow.*
import app.shiyin.vow.core.*
import app.shiyin.vow.data.Record
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.delay

@Composable
fun SignaturePanel(vm: ShiyinModel, item: Record) {
    val v = item.vow
    val profile = vm.directory.profile(v.key)
    val focus = LocalFocusManager.current
    SoftBox {
        Notice("签名有效")
        v.title?.let { Title(it, 23) }
        Label(v.text, size = 20, weight = if (v.title == null) FontWeight.Bold else FontWeight.Normal, line = 28, serif = true)
        FlexLine(left = { Note("发誓人") }, right = { Label(v.displayBy) })
        Note("署名由发誓人填写，真实身份需另行确认。")
        if (profile != null) {
            Rule()
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Glyph(Symbol.KEY, 19)
                Label("${profile.name}　·　${profile.shortId}", size = 15, weight = FontWeight.Medium)
            }
        }
    }
    if (profile != null) {
        var replying by remember(v.id) { mutableStateOf(false) }
        if (!replying) {
            if (vm.claimed) {
                Column(Modifier.fillMaxWidth().background(palette.good.copy(alpha = .07f), RoundedCornerShape(12.dp))
                    .padding(15.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Notice("认领成功")
                    Note("本机刚用原私钥签名，已通过这份誓言的公钥核验。")
                    Note("本次结果只在当前页面显示。", size = 14)
                }
            } else {
                Note("签署已经完成。需要认领时，可用本机的原密钥再次核对，不会改动原件。")
                Action(if (vm.working) "正在核对…" else "认领这份誓言", icon = Symbol.SIGN, compact = true,
                    enabled = !vm.working, action = vm::claim)
            }
            Rule()
        }
        Disclosure("回应对方的核对码", replying, { focus.clearFocus(); replying = it }) {
            var request by remember { mutableStateOf("") }
            var answer by remember { mutableStateOf("") }
            if (answer.isEmpty()) {
                Note("请只回应你认识的人。对方会用回应码核对你的签名。")
                Label("对方发来的核对码", size = 15)
                Field(request, "对方发来的核对码", "SYQ1. 开头", multi = true) { request = it }
                Action(if (vm.working) "正在签名…" else "签名并生成回应码",
                    enabled = request.isNotBlank() && !vm.working, compact = true) {
                    focus.clearFocus()
                    val query = request
                    vm.answer(query) { if (replying && request == query) answer = it }
                }
            } else {
                Notice("回应码已生成")
                Note("把这段回应码发回给提出核对的人。")
                Code("回应码", answer)
                Action("复制回应码", ButtonStyle.LINE, Symbol.COPY) { vm.copy(answer) }
                Action("回应另一条核对码", ButtonStyle.QUIET) { request = ""; answer = "" }
            }
        }
    } else Challenge(vm, v)
    Rule()
    Disclosure("核对已知公钥") {
        var input by remember { mutableStateOf("") }
        var match by remember { mutableStateOf<Boolean?>(null) }
        Code("签名公钥 · Ed25519", v.key)
        Code("公钥指纹 · SHA-256", v.fingerprint)
        Note("从你信任的渠道取得对方的公钥，对照原件里的签名公钥。")
        Field(input, "已知公钥", "粘贴公钥或完整公钥指纹", multi = true) { input = it; match = null }
        Action("比对公钥", ButtonStyle.LINE, enabled = input.isNotBlank()) {
            focus.clearFocus()
            match = v.matches(input)
        }
        match?.let { Notice(if (it) "公钥一致，原件签名有效。" else "公钥不匹配，请核对来源和完整内容。", !it) }
    }
    if (profile != null) Note("私钥始终留在本机。向别人证明时，只需发回这一次的回应码。")
}

@Composable
private fun Challenge(vm: ShiyinModel, v: Vow) {
    val focus = LocalFocusManager.current
    var session by remember { mutableStateOf<SignerCheck?>(null) }
    var response by remember { mutableStateOf("") }
    var verified by remember { mutableStateOf(false) }
    var expired by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    fun begin() {
        session?.cancel()
        verified = false
        response = ""
        error = ""
        expired = false
        session = SignerCheck(v, elapsed = android.os.SystemClock::elapsedRealtime)
    }
    val current = session
    LaunchedEffect(current) {
        if (current != null) {
            while (current.active) delay(1000)
            if (!verified) expired = true
        }
    }
    DisposableEffect(current) { onDispose { current?.cancel() } }
    if (current == null) {
        Note("想确认对方还能使用这份誓言的签名密钥？把一次性核对码发给对方，请对方签名回应。")
        Action("生成核对码", compact = true) { begin() }
    } else {
        when {
            verified -> Notice("核对通过。对方刚用签署这份誓言的原密钥作了回应。本次核对码已失效。")
            expired -> Notice("核对码已失效，请重新生成。", error = true)
            else -> {
                Code("① 把核对码发给对方", current.request)
                Action("复制核对码", ButtonStyle.LINE, Symbol.COPY) { vm.copy(current.request) }
                Note("请对方在签署时的设备上打开这份誓言，轻点署名，选择「回应对方的核对码」。")
                Note("核对码 5 分钟内有效。请保持本页打开，生成新码会让旧码失效。")
                Label("② 粘贴对方的回应码", size = 15)
                Field(response, "对方的回应码", "SYA1. 开头", multi = true) { response = it; error = "" }
                Notice(error, true)
                Action("核对回应", compact = true, enabled = response.isNotBlank()) {
                    focus.clearFocus()
                    try { current.check(response); verified = true }
                    catch (e: Exception) { error = e.userMessage() }
                }
            }
        }
        Action(if (verified) "再次核对" else "重新生成核对码", ButtonStyle.QUIET) { begin() }
    }
}

@Composable
fun SharePanel(vm: ShiyinModel, item: Record) {
    val working = vm.tasks[item.id] == Task.LINK
    val active = item.history.grant?.confirmed == true
    val enabled = !vm.busy && !vm.working
    when {
        item.history.conflict -> Note("暂时不能分享。你仍可停用之前的链接。")
        vm.tasks[item.id] == Task.REVIEW -> Note("正在复核，稍后即可分享。")
        item.publishable && vm.owns -> {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Glyph(Symbol.LINK, 19); Label("进度链接", weight = FontWeight.SemiBold)
                }
                Note("收到链接的人可以查看誓言内容、署名、时间和进度，不能下载凭证。")
                Note("创建链接会将整份誓言和证明提交给分享服务。请只发给信任的人。", size = 13)
                if (vm.notice.isNotEmpty() && !active) Notice(vm.notice)
                Action(if (working) "正在准备链接…" else if (active) "分享进度链接" else "创建并分享链接",
                    compact = true, enabled = enabled) { vm.publish(LinkUse.SEND) }
                Column {
                    val copied = active && vm.notice == "链接已复制。"
                    ActionRow(if (copied) "链接已复制" else if (active) "复制链接" else "创建并复制链接",
                        icon = if (copied) Symbol.CHECK else Symbol.COPY,
                        chevron = null, enabled = enabled, height = 48) { vm.publish(LinkUse.COPY) }
                    Rule()
                    ActionRow(if (active) "显示二维码" else "创建进度二维码", icon = Symbol.QR,
                        enabled = enabled, height = 48) { vm.publish(LinkUse.QR) }
                }
            }
        }
        else -> Note("收到回执后，就可以分享进度。")
    }
    if (vm.owns && item.ready) {
        Rule()
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Glyph(Symbol.PREVIEW, 19)
            Label("完整凭证", weight = FontWeight.SemiBold)
        }
        Note("HTML 文件含原文、署名、签名公钥和完整证明。对方可永久保存，发送后无法撤回。")
        Action("发送凭证文件", ButtonStyle.LINE, Symbol.SHARE, enabled = enabled) { vm.export(Format.HTML, send = true) }
    }
    if (vm.owns && item.history.grant != null) {
        Rule()
        Action("停用进度链接", ButtonStyle.QUIET, enabled = enabled, color = palette.red, action = vm::confirmRevoke)
    }
}

@Composable
fun ShareLink(vm: ShiyinModel) {
    val value = vm.link
    val qr = remember(value) {
        val code = QRCodeWriter().encode(value, BarcodeFormat.QR_CODE, 768, 768,
            mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 4))
        val pixels = IntArray(code.width * code.height) { i -> if (code[i % code.width, i / code.width]) -16777216 else -1 }
        android.graphics.Bitmap.createBitmap(pixels, code.width, code.height, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Image(qr, "查看誓言进度的二维码", Modifier.widthIn(max = 365.dp).fillMaxWidth().aspectRatio(1f)
            .background(Color.White, RoundedCornerShape(15.dp)).padding(10.dp), filterQuality = FilterQuality.None)
    }
    Note("扫码只显示誓言、署名、时间和进度。请只分享给信任的人。")
    Action("分享链接", icon = Symbol.SHARE) { vm.shareText(value) }
    Action("复制链接", ButtonStyle.LINE, Symbol.COPY) { vm.copy(value) }
}

