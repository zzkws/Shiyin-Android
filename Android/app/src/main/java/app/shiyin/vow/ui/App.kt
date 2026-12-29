package app.shiyin.vow.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.shiyin.vow.*
import app.shiyin.vow.core.cleaned
import app.shiyin.vow.core.scalars

@Composable
fun ShiyinApp(vm: ShiyinModel) = Theme {
    val focus = LocalFocusManager.current
    val positions = Tab.entries.map { rememberScrollState() }
    BackHandler(enabled = vm.selected != null || vm.tab != Tab.WRITE || vm.working) { vm.back() }
    Box(Modifier.fillMaxSize()) {
        Desk()
        val record = vm.current
        Box(Modifier.fillMaxSize().systemBarsPadding().imePadding().displayCutoutPadding(),
            contentAlignment = Alignment.TopCenter) {
            when {
                !vm.ready -> Column(Modifier.align(Alignment.Center).padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    if (vm.loading) CircularProgressIndicator(color = palette.red)
                    else Action("重新读取本机资料", action = vm::load)
                }
                record == null -> Home(vm, positions)
                else -> key(record.id) {
                    val scroll = rememberScrollState()
                    if (vm.preview) Reader(vm, record, trace = false)
                    else Receipt(vm, record, scroll)
                }
            }
        }
        vm.panel?.let { panel ->
            LaunchedEffect(panel) { focus.clearFocus() }
            Sheet(vm, panel)
        }
        vm.alert?.let { alert -> ConfirmationAlert(vm, alert) }
    }
}

internal fun useTopTabs(width: Float, height: Float) = minOf(width, height) >= 600f

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Home(vm: ShiyinModel, positions: List<ScrollState>) {
    val focus = LocalFocusManager.current
    val ime = WindowInsets.isImeVisible
    // Use the whole app window so the keyboard never moves the tabs between edges.
    val window = LocalWindowInfo.current.containerSize
    val tablet = with(LocalDensity.current) { useTopTabs(window.width.toDp().value, window.height.toDp().value) }
    val nameFocus = remember { FocusRequester() }
    var writing by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val narrow = maxWidth < 380.dp
        val pad = if (narrow) 15.dp else 18.dp
        val tab = vm.tab
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (tablet) TabStrip(vm, top = true)
            key(tab) {
                Column(Modifier.weight(1f).widthIn(max = 680.dp).fillMaxWidth().clipViewport().verticalScroll(positions[tab.ordinal])
                    .padding(start = pad, end = pad, top = if (tab == Tab.WRITE) 7.dp else 19.dp,
                        bottom = if (ime) 26.dp else 14.dp)) {
                    when (tab) {
                        Tab.WRITE -> ComposePage(vm, narrow, nameFocus) { writing = it }
                        Tab.BOOK -> BookPage(vm, narrow)
                        Tab.KEYS -> KeysPage(vm)
                    }
                }
            }
            if (ime && writing && tab == Tab.WRITE) {
                val next = vm.draft.by.cleaned.scalars !in 1..20
                Row(Modifier.fillMaxWidth().background(palette.glass), horizontalArrangement = Arrangement.End) {
                    Label(if (next) "下一项" else "完成",
                        Modifier.tap { if (next) nameFocus.requestFocus() else focus.clearFocus() }
                            .padding(horizontal = 20.dp, vertical = 12.dp), color = palette.red, weight = FontWeight.SemiBold)
                }
            }
            if (!ime && !tablet) TabStrip(vm, top = false)
        }
    }
}

@Composable
private fun TabStrip(vm: ShiyinModel, top: Boolean) {
    val focus = LocalFocusManager.current
    val width = when {
        largeText -> 440.dp
        top -> 300.dp
        else -> 282.dp
    }
    Row(Modifier.padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 9.dp)
        .widthIn(max = width).fillMaxWidth().selectableGroup()
        .shadow(8.dp, CircleShape, spotColor = Color.Black.copy(.3f))
        .background(palette.glass, CircleShape).border(.9.dp, palette.paper.copy(.78f), CircleShape)
        .padding(5.dp), verticalAlignment = Alignment.CenterVertically) {
        Tab.entries.forEach { item ->
            val chosen = item == vm.tab
            val ink by animateColorAsState(if (chosen) palette.red else palette.ink, label = "标签")
            val background by animateColorAsState(if (chosen) palette.selection else Color.Transparent, label = "选中")
            Column(Modifier.weight(1f).clip(CircleShape).background(background)
                .selectable(selected = chosen, role = Role.Tab) { focus.clearFocus(); vm.select(item) }
                .heightIn(min = if (top) 48.dp else 55.dp).padding(horizontal = 3.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                if (!top) {
                    val symbol = when (item) {
                        Tab.WRITE -> Symbol.WRITE
                        Tab.BOOK -> Symbol.BOOK
                        Tab.KEYS -> Symbol.KEY
                    }
                    Glyph(symbol, 25, ink, if (chosen) 2.3f else 2f, filled = item != Tab.WRITE)
                }
                Label(item.label, size = if (top) 16 else 11, color = ink, weight = FontWeight.SemiBold,
                    line = if (top) 22 else 16, align = TextAlign.Center)
            }
        }
    }
}

@Composable
fun TopBar(title: String, close: Boolean = false, onBack: () -> Unit, trailing: @Composable RowScope.() -> Unit = {}) {
    val back = if (close) Symbol.CLOSE else Symbol.BACK
    val label = if (close) "关闭预览" else "返回"
    Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 4.dp)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 50.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.align(Alignment.CenterStart)) {
                CircleButton(back, label, color = if (close) palette.red else palette.ink, action = onBack)
            }
            if (!largeText) Label(title, Modifier.padding(horizontal = 98.dp).semantics { heading() },
                weight = FontWeight.SemiBold, align = TextAlign.Center)
            Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically, content = trailing)
        }
        if (largeText) Title(title, 22, Modifier.padding(vertical = 6.dp))
    }
}

private val Panel.title: String get() = when (this) {
    Panel.SETTINGS -> "设置"
    Panel.HELP -> "关于誓言印章"
    Panel.PRIVACY -> "数据与隐私"
    Panel.LICENSES -> "开源组件与许可"
    Panel.LICENSE -> "许可文本"
    Panel.CONFIRM -> "核对誓言"
    Panel.PICK_KEY -> "选择签名密钥"
    Panel.KEY_DETAIL -> "密钥详情"
    Panel.NAME_KEY -> "创建密钥"
    Panel.SIGNATURE -> "签名详情"
    Panel.PROOF -> "证明过程"
    Panel.DETAILS -> "凭证详情"
    Panel.REVIEW -> "联网复核"
    Panel.SHARE -> "分享"
    Panel.QR -> "进度二维码"
    Panel.BACKUP -> "导出备份"
    Panel.TRACE -> "从原文到区块"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(vm: ShiyinModel, panel: Panel) {
    val confirmation = panel == Panel.CONFIRM
    val blocked = vm.working || vm.tasks[vm.selected] == Task.LINK
    val locked by rememberUpdatedState(blocked)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || !locked })
    val compact = panel in setOf(Panel.CONFIRM, Panel.NAME_KEY, Panel.PICK_KEY, Panel.BACKUP) && !largeText
    val title = if (panel == Panel.NAME_KEY && vm.keyId != null) "修改密钥名称" else panel.title
    val round = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp, bottomStart = if (compact) 32.dp else 0.dp,
        bottomEnd = if (compact) 32.dp else 0.dp)
    ModalBottomSheet(
        onDismissRequest = vm::back, sheetState = sheetState,
        sheetMaxWidth = 680.dp, containerColor = Color.Transparent, scrimColor = Color.Black.copy(.24f),
        dragHandle = null, shape = RoundedCornerShape(0.dp),
        contentWindowInsets = { WindowInsets(0,0,0,0) }
    ) {
        // Android back and a drag both dismiss one level. Re-show the parent
        // after a nested Material sheet has completed its hide transition.
        LaunchedEffect(panel) { if (!sheetState.isVisible) sheetState.show() }
        BackHandler { vm.back() }
        val shell = if (compact) Modifier.navigationBarsPadding().padding(horizontal = 9.dp, vertical = 7.dp)
            else Modifier.statusBarsPadding().fillMaxHeight(.99f)
        Column(shell.fillMaxWidth().clip(round).background(palette.paper)
            .then(if (compact) Modifier else Modifier.navigationBarsPadding())) {
            Spacer(Modifier.padding(top = 6.dp).width(55.dp).height(4.dp).align(Alignment.CenterHorizontally)
                .background(palette.muted.copy(.34f), CircleShape))
            Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)
                .heightIn(min = 46.dp), contentAlignment = Alignment.Center) {
                val nested = vm.panels.size > 1
                if (panel == Panel.SETTINGS) {
                    Label("完成", Modifier.align(Alignment.CenterEnd).clip(CircleShape)
                        .tap { vm.back() }.padding(horizontal = 14.dp, vertical = 12.dp), weight = FontWeight.Medium)
                }
                Box(Modifier.align(Alignment.CenterStart)) {
                    if (confirmation && !largeText) Label("返回修改",
                        Modifier.shadow(2.dp, CircleShape, spotColor = Color.Black.copy(.28f))
                            .background(palette.paper, CircleShape).border(.7.dp, palette.rule.copy(.65f), CircleShape)
                            .clip(CircleShape).tap(enabled = !blocked) { vm.back() }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        size = 16, weight = FontWeight.Medium)
                    else if (panel != Panel.SETTINGS) CircleButton(if (nested || confirmation) Symbol.BACK else Symbol.CLOSE,
                        if (confirmation) "返回修改" else if (nested) "返回" else "关闭", enabled = !blocked) { vm.back() }
                }
                Label(title, Modifier.padding(horizontal = if (confirmation && !largeText) 94.dp else 50.dp)
                    .semantics { heading() }, weight = FontWeight.SemiBold, align = TextAlign.Center)
            }
            // Keep the parent sheet's scroll position when returning from details.
            val pages = rememberSaveableStateHolder()
            var library by rememberSaveable { mutableStateOf("") }
            pages.SaveableStateProvider(if (panel == Panel.LICENSE) "license/$library" else panel.name) {
                if (panel == Panel.TRACE) {
                    vm.current?.let { Reader(vm, it, trace = true) }
                } else if (panel == Panel.LICENSES) {
                    Libraries(vm) { library = it; vm.push(Panel.LICENSE) }
                } else {
                    Column(Modifier.weight(1f, fill = !compact).fillMaxWidth().clipViewport().verticalScroll(rememberScrollState())
                        .padding(start = 22.dp, end = 22.dp, top = 15.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        when (panel) {
                            Panel.SETTINGS -> AppSettings(vm)
                            Panel.HELP -> Help(vm)
                            Panel.PRIVACY -> DataPrivacy()
                            Panel.LICENSE -> LicenseText(vm, library)
                            Panel.CONFIRM -> ConfirmSheet(vm)
                            Panel.PICK_KEY -> KeyPicker(vm)
                            Panel.KEY_DETAIL -> KeyDetail(vm)
                            Panel.NAME_KEY -> NameKey(vm)
                            else -> vm.current?.let { ReceiptPanel(vm, it, panel) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfirmationAlert(vm: ShiyinModel, alert: Alert) {
    Dialog({ vm.alert = null }) {
        Column(Modifier.widthIn(max = 380.dp).clip(RoundedCornerShape(24.dp)).background(palette.paper)
            .verticalScroll(rememberScrollState()).padding(top = 24.dp)) {
            Label(alert.title, Modifier.fillMaxWidth().padding(horizontal = 20.dp), 18, weight = FontWeight.Bold, align = TextAlign.Center)
            Label(alert.message, Modifier.fillMaxWidth().padding(20.dp), 15, align = TextAlign.Center)
            Rule()
            Action(alert.action, ButtonStyle.QUIET, color = palette.red) { vm.alert = null; alert.accept?.invoke() }
            if (alert.alternate != null) {
                Rule()
                Action(alert.alternate, ButtonStyle.QUIET, color = palette.red) { vm.alert = null; alert.other?.invoke() }
            }
            if (alert.accept != null) {
                Rule()
                Action("取消", ButtonStyle.QUIET) { vm.alert = null }
            }
        }
    }
}

