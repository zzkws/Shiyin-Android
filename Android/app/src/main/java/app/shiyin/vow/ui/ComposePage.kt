package app.shiyin.vow.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import app.shiyin.vow.*
import app.shiyin.vow.R
import app.shiyin.vow.core.*
import kotlinx.coroutines.launch

@Composable
fun ComposePage(vm: ShiyinModel, narrow: Boolean, nameFocus: FocusRequester, onWriting: (Boolean) -> Unit) {
    val focus = LocalFocusManager.current
    val titleFocus = remember { FocusRequester() }
    val bodyFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    var bodyError by remember { mutableStateOf(false) }
    var nameError by remember { mutableStateOf(false) }
    val bodyCount = vm.draft.text.cleaned.scalars
    val nameCount = vm.draft.by.cleaned.scalars
    LaunchedEffect(bodyCount) { if (bodyCount > 0) bodyError = false }
    val pad = if (narrow) 14.dp else 18.dp

    Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = if (narrow) 11.dp else 17.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (!narrow || !largeText) {
            Image(painterResource(R.drawable.brand), null, Modifier.size(40.dp).shadow(2.dp, RoundedCornerShape(10.dp)))
            Spacer(Modifier.width(9.dp))
        }
        FlexLine(Modifier.weight(1f), gap = 16, spread = false, left = {
            Label("誓言印章", size = 24, weight = FontWeight.Bold, tracking = 2.5f, serif = true)
        }, right = { Label("为誓言盖章", size = 15, color = palette.muted, weight = FontWeight.Medium, tracking = 1f) })
        CircleButton(Symbol.SETTINGS, "设置", glass = false) {
            focus.clearFocus()
            vm.push(Panel.SETTINGS)
        }
        CircleButton(Symbol.HELP, "使用说明", glass = false) {
            focus.clearFocus()
            vm.push(Panel.HELP)
        }
    }
    val inset = if (narrow) 23.dp else 27.dp
    Paper(framed = true, padding = PaddingValues(start = inset, end = inset, top = 26.dp, bottom = 13.dp)) {
        Label(day(), size = 15, color = palette.muted)
        TitleEditor(vm, titleFocus, bodyFocus)
        RuledEditor(vm, bodyFocus, narrow, onWriting)
        Allowance(bodyCount, 240, bodyError, "请写下你的誓言。")
        Spacer(Modifier.height(9.dp))
        val field = @Composable {
            BasicTextField(vm.draft.by, { if (it.length <= 4096) {
                vm.edit(vm.draft.copy(by = it))
                if (it.isNotBlank()) nameError = false
            } }, Modifier.fillMaxWidth().focusRequester(nameFocus).semantics { contentDescription = "发誓人" },
                textStyle = style(), singleLine = true, cursorBrush = SolidColor(palette.red),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() })) { inner ->
                Box(Modifier.fillMaxWidth().heightIn(min = 46.dp), contentAlignment = Alignment.CenterStart) {
                    if (vm.draft.by.isEmpty()) Label("姓名或昵称", color = palette.muted)
                    inner()
                }
            }
        }
        if (largeText) {
            Label("发誓人", weight = FontWeight.Medium)
            field()
        } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(17.dp)) {
            Label("发誓人", weight = FontWeight.Medium)
            Box(Modifier.weight(1f)) { field() }
        }
        Allowance(nameCount, 20, nameError, "请填写姓名或昵称。")
        Rule()
        val plan = runCatching { vm.directory.plan(vm.draft) }
        ActionRow("签名", plan.fold({ it?.name ?: "签署时自动创建" }, { "请重新选择" }),
            tone = if (plan.isFailure) palette.red else palette.muted, label = "选择签名密钥", height = 50) {
            focus.clearFocus()
            vm.push(Panel.PICK_KEY)
        }
    }
    Spacer(Modifier.height(pad))
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Glyph(Symbol.LOCK, 16, palette.muted)
        Label("仅提交数字指纹，原文由你决定是否分享。", size = 15, color = palette.muted, line = 21)
    }
    Spacer(Modifier.height(pad))
    Action("核对誓言", enabled = !vm.working) {
        focus.clearFocus()
        scope.launch {
            // Commit marked text and focus changes before freezing the review.
            withFrameNanos { }
            val copy = vm.draft
            when {
                copy.title.effectiveTitle.scalars > 32 -> titleFocus.requestFocus()
                copy.text.cleaned.scalars !in 1..240 -> { bodyError = true; bodyFocus.requestFocus() }
                copy.by.cleaned.scalars !in 1..20 -> { nameError = true; nameFocus.requestFocus() }
                else -> vm.reviewDraft()
            }
        }
    }
}

@Composable
private fun Allowance(value: Int, max: Int, error: Boolean = false, missing: String = "", visible: Boolean = true) {
    val over = value > max
    if (over || error && value == 0 || visible && value >= max - when (max) { 32 -> 4; 20 -> 2; else -> 24 }) {
        val text = when { value == 0 -> missing; over -> "超过 ${value - max} 个字，最多 $max 个字。"; else -> "$value / $max" }
        val bad = over || value == 0
        Label(text, Modifier.fillMaxWidth().padding(vertical = 5.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }, size = 13,
            color = if (bad) palette.red else palette.muted,
            align = if (bad) TextAlign.Start else TextAlign.End)
    }
}

@Composable
private fun TitleEditor(vm: ShiyinModel, focus: FocusRequester, body: FocusRequester) {
    var editing by remember { mutableStateOf(false) }
    fun initialSelection(value: String) = TextFieldValue(value,
        if (value == DEFAULT_TITLE) TextRange(0, value.length) else TextRange(value.length))
    var input by remember { mutableStateOf(initialSelection(vm.draft.title.effectiveTitle)) }
    val text = vm.draft.title
    val titleStyle = style(32, if (editing) palette.ink else androidx.compose.ui.graphics.Color.Transparent,
        FontWeight.Bold, 42, 1f, serif = true)
    Box(Modifier.fillMaxWidth().padding(top = 9.dp, bottom = 8.dp), contentAlignment = Alignment.CenterStart) {
        if (!editing) {
            Row(Modifier.fillMaxWidth().clearAndSetSemantics { }, verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Label(text.effectiveTitle, Modifier.weight(1f, fill = false), 32,
                    weight = FontWeight.Bold, line = 42, tracking = 1f, serif = true, maxLines = if (text.scalars > 32) 3 else Int.MAX_VALUE)
                Glyph(Symbol.PENCIL, 18, palette.muted, 2f)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(input, { value ->
                if (value.text.length <= 4096) {
                    input = value
                    vm.edit(vm.draft.copy(title = value.text))
                } else vm.problem("标题过长", "请将标题缩短至 32 个字以内，详细内容可以写在正文里。")
            }, Modifier.weight(1f).drawWithContent { if (editing) drawContent() }
                .focusRequester(focus).onFocusChanged { state ->
                if (state.isFocused && !editing) {
                    editing = true
                    if (input.text == DEFAULT_TITLE && input.composition == null) input = initialSelection(DEFAULT_TITLE)
                } else if (!state.isFocused && editing) {
                    editing = false
                    val stillEditing = vm.draft.title == input.text
                    input = initialSelection(input.text.effectiveTitle)
                    if (stillEditing) vm.edit(vm.draft.copy(title = input.text))
                }
            }.semantics { contentDescription = "誓言标题" }, textStyle = titleStyle,
                singleLine = true, cursorBrush = SolidColor(palette.red),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onNext = { body.requestFocus() })) { inner ->
                Box(Modifier.heightIn(min = 45.dp).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    if (editing && input.text.isEmpty()) Label(DEFAULT_TITLE, size = 32, weight = FontWeight.Bold, color = palette.muted, serif = true)
                    inner()
                }
            }
            if (editing && text.isNotEmpty()) ClearButton("清空标题") {
                input = TextFieldValue("")
                vm.edit(vm.draft.copy(title = ""))
                focus.requestFocus()
            }
        }
        if (!editing && (text.effectiveTitle == DEFAULT_TITLE || text.effectiveTitle.scalars > 8)) {
            // Consume only the initial tap for the default. A second tap
            // reaches the real, focused editor and moves the cursor normally.
            Box(Modifier.matchParentSize().clearAndSetSemantics { }.tap {
                input = initialSelection(text.effectiveTitle)
                focus.requestFocus()
            })
        }
    }
    Allowance(text.effectiveTitle.scalars, 32, visible = editing)
}

// Use the full window like ComposeView on iOS. Android devices with a tall
// navigation bar need extra space for the review button above the tab strip.
internal fun paperLines(height: Float, bars: Float, line: Float, narrow: Boolean, large: Boolean): Int {
    if (large) return 3
    val minimum = if (narrow) 4 else 5
    val reserved = maxOf(if (narrow) 480f else 577f, bars + 513f)
    return ((height - reserved) / line.coerceAtLeast(1f)).toInt().coerceIn(minimum, 11)
}

@Composable
private fun RuledEditor(vm: ShiyinModel, focus: FocusRequester, narrow: Boolean, onWriting: (Boolean) -> Unit) {
    val density = LocalDensity.current
    val systemBars = WindowInsets.systemBars
    val height = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
    val bars = with(density) { (systemBars.getTop(this) + systemBars.getBottom(this)).toDp() }
    val line = with(density) { 40.sp.toDp() }
    val count = paperLines(height.value, bars.value, line.value, narrow, largeText)
    val p = palette
    var editing by remember { mutableStateOf(false) }
    BasicTextField(vm.draft.text, { if (it.length <= 8000) vm.edit(vm.draft.copy(text = it)) },
        Modifier.fillMaxWidth().height(line * count).focusRequester(focus).onFocusChanged {
            editing = it.isFocused
            onWriting(editing)
        }
            .semantics { contentDescription = "誓言正文" }.drawBehind {
                for (i in 1..count) {
                    val y = line.toPx() * i - .4.dp.toPx()
                    drawLine(p.rule.copy(.72f), Offset(0f,y), Offset(size.width,y), strokeWidth = .75.dp.toPx())
                }
            }, textStyle = style(18, line = 40, serif = true), cursorBrush = SolidColor(p.red),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Default)) { inner ->
        Box(Modifier.fillMaxSize()) {
            if (vm.draft.text.isEmpty() && !editing)
                Label(if (largeText) "我愿…" else "写下你的誓言…", size = 18, color = p.muted, line = 40, serif = true)
            inner()
        }
    }
}

@Composable
fun ConfirmSheet(vm: ShiyinModel) {
    val confirmation = vm.confirmation ?: return
    val draft = confirmation.draft.prepared()
    val profile = confirmation.profile
    SoftBox(20, 16) {
        Title(draft.title, 25)
        Label(draft.text, size = 20, line = 29, serif = true)
        Label("发誓人　${draft.by}", Modifier.fillMaxWidth(), align = TextAlign.End, serif = true)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Glyph(Symbol.KEY, 21)
            Label(if (profile != null) "使用「${profile.name}」签署" else "将创建「我的签名」")
        }
        if (profile == null) Note("密钥留在本机。以后认领这份誓言，需要保留签署时的设备和 App。")
        Label("签署后，标题、正文和署名不能修改。", Modifier.padding(top = 4.dp), weight = FontWeight.Medium)
    }
    Disclosure("签署后会发生什么？", small = true) {
        if (profile != null) Note("签名密钥指纹　${profile.shortId}")
        Note("原件会存入本机的誓言簿。App 只把数字指纹交给时间戳服务，收到回执后由你决定是否分享。")
        Note("比特币记录满 6 次确认并核验通过后，就能保存完整凭证。可能需要几小时，期间可以离开。")
    }
    Action(if (vm.working) "正在签署…" else "签署誓言", enabled = !vm.working, action = vm::seal)
}

