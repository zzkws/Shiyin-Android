package app.shiyin.vow.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.shiyin.vow.*
import app.shiyin.vow.core.*
import app.shiyin.vow.data.Record

@Composable
fun BookPage(vm: ShiyinModel, narrow: Boolean) {
    val focus = LocalFocusManager.current
    val choices = vm.directory.profiles.size > 1
    val hint = if (choices) "搜索标题、正文、署名或密钥" else "搜索标题、正文或署名"
    val query = vm.search.cleaned
    val records = vm.records.filter { item ->
        val vow = item.vow
        val localName = if (choices) vm.directory.profile(vow.key)?.name else null
        query.isEmpty() || listOfNotNull(vow.title, vow.by, vow.text, localName)
            .any { it.contains(query, ignoreCase = true) }
    }
    Paper(padding = PaddingValues(horizontal = if (narrow) 19.dp else 23.dp, vertical = 22.dp), gap = 15) {
        FlexLine(left = { Title("誓言簿", 30) }, right = {
            Row(Modifier.heightIn(min = 46.dp).tap { focus.clearFocus(); vm.effects.trySend(Effect.Import) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Glyph(Symbol.LOAD, 19, palette.red)
                Label("导入凭证", size = 16, color = palette.red, weight = FontWeight.Medium)
            }
        })
        if (vm.records.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(1.dp))
                Glyph(Symbol.BOOK, 38, palette.muted, 1.15f)
                Title("你的誓言会收在这里", 20)
                Label("签署后，随时回来查看进度和凭证。", size = 15, color = palette.muted, align = TextAlign.Center)
                Spacer(Modifier.height(1.dp))
                Action("写下誓言", compact = true) { vm.select(Tab.WRITE) }
                Action("查看示例凭证", ButtonStyle.QUIET) { vm.example() }
            }
            Column {
                Rule()
                TransferGuide()
            }
        } else {
            Row(Modifier.fillMaxWidth().background(palette.soft, RoundedCornerShape(13.dp))
                .padding(start = 13.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                if (!largeText) Glyph(Symbol.FIND, 18, palette.muted, 2f)
                BasicTextField(vm.search, { vm.search = it.take(1024) }, Modifier.weight(1f)
                    .semantics { contentDescription = hint }, textStyle = style(), singleLine = true,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }), cursorBrush = SolidColor(palette.red)) { inner ->
                    Box(Modifier.fillMaxWidth().heightIn(min = 46.dp), contentAlignment = Alignment.CenterStart) {
                        if (vm.search.isEmpty()) Label(if (largeText) "搜索" else hint, color = palette.muted, size = 16)
                        inner()
                    }
                }
                if (vm.search.isNotEmpty()) ClearButton("清空搜索") { vm.search = "" }
            }
            if (records.isEmpty()) Note("没有找到相关誓言", Modifier.padding(vertical = 18.dp))
            Column {
                records.forEachIndexed { index, item ->
                    if (index > 0) Rule()
                    EntryRow(vm, item)
                }
            }
            if (records.size > 1 && query.isEmpty()) Label("本机保存 · ${records.size} 份",
                Modifier.fillMaxWidth(), 13, palette.muted, align = TextAlign.Center)
        }
    }
}

@Composable
private fun EntryRow(vm: ShiyinModel, item: Record) {
    val v = item.vow
    val profile = vm.directory.profile(v.key)
    val status = receiptStatus(item, vm.tasks[item.id], Origin.BOOK, profile != null)
    Row(Modifier.fillMaxWidth().tap { vm.open(item) }.padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlexLine(spread = false, gap = 9, left = { Label(day(v.created), size = 15, color = palette.muted) }, right = {
                if (profile == null) Label("收到的凭证", size = 13, color = palette.muted)
                else if (vm.directory.profiles.size > 1)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Glyph(Symbol.KEY, 15, palette.muted)
                        Label(profile.name, size = 13, color = palette.muted)
                    }
            })
            val lines = if (largeText) 4 else 2
            v.title?.let { Label(it, size = 20, weight = FontWeight.Bold, maxLines = lines, serif = true) }
            Label(v.text, size = if (v.title == null) 19 else 17,
                weight = if (v.title == null) FontWeight.Bold else FontWeight.Normal,
                color = if (v.title == null) palette.ink else palette.muted, line = 24, maxLines = lines, serif = v.title == null)
            FlexLine(gap = 14, spread = false, left = { Label(v.displayBy, size = 15, color = palette.muted) },
                right = { Label(status.short, size = 15, color = if (item.entry.complete || item.history.conflict)
                    status.tone.color else palette.wait, weight = FontWeight.Medium) })
        }
        if (!largeText) {
            if (item.id in vm.tasks) Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            } else Wax(42)
        }
    }
}

@Composable
fun KeysPage(vm: ShiyinModel) {
    val keys = vm.directory.profiles
    Paper(gap = 17) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Title("我的密钥", 30, Modifier.weight(1f))
            if (keys.isNotEmpty()) Box(Modifier.background(palette.soft, CircleShape)) {
                CircleButton(Symbol.PLUS, "创建密钥", false) { vm.nameKey() }
            }
        }
        if (keys.isEmpty()) {
            Note("第一次签署时，会自动为你创建签名密钥。你也可以现在创建，给它起个名字。")
            Action("创建密钥", ButtonStyle.LINE, Symbol.PLUS) { vm.nameKey() }
        } else KeyList(vm, choose = false)
        Notice(vm.notice)
        Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Glyph(Symbol.LOCK, 17)
                Label("私钥只保存在这台设备上", size = 15, weight = FontWeight.Medium)
            }
            Note("凭证和备份不含私钥。认领旧誓言时，请使用原设备上签署时的 App。卸载或清除应用数据会丢失私钥。")
        }
    }
}

@Composable
private fun KeyList(vm: ShiyinModel, choose: Boolean) {
    val selected = vm.draft.selected ?: vm.directory.preferred
    Column {
        for (key in vm.directory.profiles) {
            Rule()
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
                contentDescription = (if (choose) "选择密钥，" else "管理密钥，") + key.name
                if (choose) this.selected = selected == key.key
            }.tap { if (choose) vm.choose(key) else vm.keyDetails(key) }.padding(vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                if (!largeText) Box(Modifier.size(41.dp).background(palette.red.copy(.07f), CircleShape),
                    contentAlignment = Alignment.Center) { Glyph(Symbol.KEY, 21, palette.red) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FlexLine(spread = false, gap = 7, left = { Label(key.name, weight = FontWeight.SemiBold) }, right = {
                        if (vm.directory.preferred == key.key)
                            Label("默认", Modifier.background(palette.red.copy(.08f), RoundedCornerShape(5.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp), 12, palette.red, FontWeight.Medium)
                    })
                    if (!choose) Label("已签署 ${vm.records.count { it.vow.key == key.key }} 份誓言", size = 14, color = palette.muted)
                }
                if (choose) {
                    if (key.key == selected) SuccessMark(palette.red)
                    else Box(Modifier.size(21.dp).border(1.4.dp, palette.rule, CircleShape))
                } else Glyph(Symbol.NEXT, 18, palette.muted)
            }
        }
        Rule()
    }
}

@Composable
fun KeyPicker(vm: ShiyinModel) {
    if (vm.directory.profiles.isEmpty()) Note("首次签署时会自动创建。想提前命名，也可以现在创建。")
    else {
        Note("选择只对这份誓言生效。密钥名称仅自己可见。")
        KeyList(vm, choose = true)
    }
    Action("创建密钥", ButtonStyle.LINE, Symbol.PLUS) { vm.nameKey() }
}

@Composable
fun NameKey(vm: ShiyinModel) {
    val key = vm.directory.profile(vm.keyId)
    var value by remember(key?.key) { mutableStateOf(key?.name.orEmpty()) }
    val focus = LocalFocusManager.current
    val button = if (key != null) "保存名称" else if (Panel.PICK_KEY in vm.panels) "创建并使用" else "创建"
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Label("密钥名称", size = 15, weight = FontWeight.Medium)
        Field(value, "密钥名称", vm.directory.suggestion, 160, onDone = { focus.clearFocus() }) { value = it }
        Note("最多 16 个字，只在本机显示。不会写进誓言。")
    }
    Note(if (key != null) "修改名称会保留原来的密钥，已签署的誓言不受影响。"
        else "公钥会随誓言保存。私钥受本机 Android 密钥库保护，换手机时不会自动转移。")
    Action(if (vm.working) "正在保存…" else button, compact = true,
        enabled = !vm.working && (key == null || value.isNotBlank())) { vm.saveName(value) }
}

@Composable
fun KeyDetail(vm: ShiyinModel) {
    val key = vm.directory.profile(vm.keyId) ?: return
    val default = vm.directory.preferred == key.key
    val count = vm.records.count { it.vow.key == key.key }
    SoftBox {
        Title(key.name, 23)
        Note((if (default) "默认密钥　·　" else "") + "已签署 $count 份誓言")
    }
    Notice(vm.notice)
    if (!default) Action("设为默认密钥", enabled = !vm.working, compact = true) { vm.setDefault(key) }
    Column {
        ActionRow("修改名称", icon = Symbol.PENCIL, enabled = !vm.working) { vm.nameKey(key) }
        Rule()
        ActionRow(if ("配对成功" in vm.notice) "再次核对密钥" else "核对密钥",
            icon = Symbol.SHIELD, chevron = null, enabled = !vm.working) { vm.testKey(key) }
        Rule()
        Disclosure("公钥与指纹", Symbol.KEY) {
            Code("签名公钥", key.key)
            Action("复制公钥", ButtonStyle.QUIET, Symbol.COPY) { vm.copy(key.key, "公钥已复制。") }
            Code("公钥指纹 · SHA-256", key.fingerprint)
            Note("使用同一公钥签署的多份完整凭证可能被关联。")
        }
        Rule()
    }
    Label("怎样认领誓言？", weight = FontWeight.Medium)
    Note("从誓言簿打开誓言，点发誓人的署名，再点「认领这份誓言」。App 会找到当时使用的密钥。")
}

@Composable
fun AppSettings(vm: ShiyinModel) {
    SoftBox {
        Row(Modifier.fillMaxWidth().tap { vm.push(Panel.HELP) }.heightIn(min = 50.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label("誓言印章", weight = FontWeight.SemiBold)
                Note("版本 ${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）")
            }
            Glyph(Symbol.NEXT, 17, palette.muted)
        }
    }
    SoftBox {
        ActionRow("系统应用设置", icon = Symbol.SETTINGS) { vm.effects.trySend(Effect.AppSettings) }
    }
    Note("私钥只保存在这台设备上。请保留原应用，卸载或清除应用数据会丢失私钥。")
}

@Composable
fun Help(vm: ShiyinModel) {
    Title("为誓言盖章", 25)
    Label("写下誓言，填上发誓人，核对后签署。轻点「我的誓言」即可改标题，清空后恢复默认。")
    Action("查看示例凭证", ButtonStyle.LINE) { vm.example() }
    ActionRow("数据与隐私", icon = Symbol.SHIELD, tone = palette.red, titleColor = palette.red) { vm.push(Panel.PRIVACY) }
    val help = listOf(
        "签完可以离开吗？" to "签署后原件已存入本机。收到回执后，使用 App 时会自动更新进度。完整证明可能需要几小时。没收到回执就打开原件，点「重新提交」，不用再签一次。",
        "为什么要确认 6 次？" to "OpenTimestamps 把多份指纹合并，写入一笔比特币交易。收录这笔交易算第 1 次，后面再接 5 个区块。凭证还需要完整证明和核验结果。点「证明过程」可查看每一步。",
        "别人能看到什么？" to "签署时只向时间戳服务提交数字指纹。创建进度链接时，App 才把签名原件和时间证明发给分享网站核对。拿到链接的人都能看标题、正文、署名、时间和进度，也能转发。",
        "怎样停用链接？" to "在凭证右上角点「分享」，再点「停用进度链接」。旧链接和二维码会一起失效。已保存的内容和文件无法收回。",
        "如何保存和打开凭证？" to "凭证生成后点「保存凭证」，在系统文件选择器选择位置。可以用浏览器打开 HTML，或在「誓言簿」点「导入凭证」。导入只在本机核验，不运行外来文件中的脚本。",
        "凭证可以证明什么？" to "签名绑定标题、正文、署名和设备落款。主网核验通过，说明这份签名原件最迟在相应区块形成时已经存在。区块时间为近似值，设备时间可调整。署名由本人填写，身份需另行确认。",
        "离线核验和联网复核有什么区别？" to "离线核对原文、署名、签名和随附的区块证明。联网复核向五个公开来源查询区块高度。有来源不一致时，会暂停导出和分享。",
        "如何选择签名密钥？" to "首次签署时自动创建。点「签名」可为这份誓言更换密钥。「我的密钥」可以创建、改名、核对或设为默认。更换默认密钥不会改变以前的誓言。",
        "如何认领和核对签署人？" to "点凭证上的署名，选择「认领这份誓言」，用本机原密钥核对。也可以回应对方发来的核对码。私钥只在原设备，不随文件转移。换机前请保留原设备和原 App。"
    )
    Column {
        Rule()
        TransferGuide()
        help.forEach { (title, detail) -> Rule(); Disclosure(title) { Note(detail) } }
        Rule()
        ActionRow("开源组件与许可", titleColor = palette.muted) { vm.push(Panel.LICENSES) }
    }
    Note("誓言印章 ${BuildConfig.VERSION_NAME} · Android")
}

