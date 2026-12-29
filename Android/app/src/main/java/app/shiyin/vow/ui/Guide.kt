package app.shiyin.vow.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.shiyin.vow.ShiyinModel
import java.io.IOException

@Composable
private fun Heading(symbol: Symbol, name: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Glyph(symbol, 20)
        Label(name, Modifier.semantics { heading() }, weight = FontWeight.SemiBold)
    }
}

@Composable
fun TransferGuide() {
    Disclosure("怎样带回旧誓言？") {
        Heading(Symbol.KEY, "请先保留原来的 App")
        Note("在原来的 App 打开已完成的誓言，点「保存凭证」保存 HTML 文件。也可以从「更多操作」导出完整的 JSON 备份。")
        Note("在这里打开「誓言簿」，点「导入凭证」。选好文件，核对后点「收进誓言簿」。")
        Note("文件不含私钥或链接管理权限。认领旧誓言、回应核对码或停用原链接，仍需使用原设备上签署时的 App。同名密钥也不能代替原密钥。")
    }
}

@Composable
fun DataPrivacy() {
    Title("原文何时会离开设备？", 23)
    Label("签署时只提交数字指纹。只有你选择分享，别人才能通过你发出的文件或链接看到原文。")
    PrivacyItem(Symbol.LOCK, "保存在本机", "草稿和誓言簿保存在 App 内。签名私钥由这台设备的 Android 密钥库保护。凭证、完整备份和核对回应都不含私钥。卸载或清除应用数据会丢失私钥。")
    PrivacyItem(Symbol.CLOCK, "时间证明", "App 向 OpenTimestamps 服务提交数字指纹，随后查询回执和区块。比特币网络记录合并后的指纹，不能从中找回你的原文。")
    PrivacyItem(Symbol.SHIELD, "核验凭证", "导入后使用本机程序检查签名和证明。联网复核时，会向公开区块查询服务发送区块高度，不发送你的原文或署名。")
    PrivacyItem(Symbol.LINK, "分享进度", "创建链接或二维码时，分享服务会收到签名原件和证明。拿到链接的人都能读到标题、正文、署名、时间和进度，也能转发链接。")
    PrivacyItem(Symbol.REMOVE, "停用与移除", "从原来的 App 打开誓言，点「分享」再点「停用进度链接」。旧链接和二维码会一起失效。移除本机记录前请先处理链接，别人已经保存的副本无法收回。")
    Note("联网时，接收请求的服务可以看到 IP 地址。导出文件后，保存位置和访问权限由你选择的应用或云盘管理。")
}

@Composable
private fun PrivacyItem(symbol: Symbol, name: String, detail: String) {
    Rule()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Heading(symbol, name)
        Note(detail)
    }
}

private data class Library(val name: String, val version: String, val license: String, val file: String)

private fun ShiyinModel.noticeFile(name: String) = try {
    asset("notices/$name")
} catch (_: IOException) {
    null
}

@Composable
private fun catalog(vm: ShiyinModel) = remember(vm) {
    vm.noticeFile("libraries.tsv")?.lineSequence()?.mapNotNull { line ->
        val fields = line.split('\t')
        if (fields.size == 4) Library(fields[0], fields[1], fields[2], fields[3]) else null
    }?.toList().orEmpty()
}

@Composable
fun Libraries(vm: ShiyinModel, open: (String) -> Unit) {
    val all = catalog(vm)
    val focus = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    val matches = all.filter {
        it.name.contains(query.trim(), ignoreCase = true) || it.license.contains(query.trim(), ignoreCase = true)
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Field(query, "搜索组件", "搜索组件", 128, onDone = { focus.clearFocus() }) { query = it }
        when {
            all.isEmpty() -> Note("暂时无法读取许可文本")
            matches.isEmpty() -> Note("没有找到相关组件")
            else -> LazyColumn(Modifier.clipViewport(), contentPadding = PaddingValues(bottom = 18.dp)) {
                items(matches, key = { it.name }) { item ->
                    Row(Modifier.fillMaxWidth().tap { focus.clearFocus(); open(item.name) }
                        .padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Label(item.name, size = 16, weight = FontWeight.Medium)
                            Note(item.version + " · " + item.license, size = 14)
                        }
                        Glyph(Symbol.NEXT, 17, palette.muted)
                    }
                    Rule()
                }
            }
        }
    }
}

@Composable
fun LicenseText(vm: ShiyinModel, name: String) {
    val library = catalog(vm).find { it.name == name }
    val text = remember(library) { library?.let { vm.noticeFile(it.file) } }
    if (library == null || text.isNullOrBlank()) {
        Note("暂时无法读取许可文本")
        return
    }
    SelectionContainer {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Label(library.name + " " + library.version, weight = FontWeight.SemiBold)
            Note(library.license)
            Rule()
            // A single 35 KB paragraph can exceed the text layout height on a narrow screen.
            for (paragraph in remember(text) { text.trim().split("\n\n") }) {
                Label(paragraph, size = 15)
            }
        }
    }
}
