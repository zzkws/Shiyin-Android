package app.shiyin.vow.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import app.shiyin.vow.R

@Immutable
class Palette(val dark: Boolean) {
    private fun tone(day: Long, night: Long) = Color(if (dark) night else day)
    val ink = tone(0xff261f19, 0xfffff7ed)
    val muted = tone(0xff584e42, 0xffd8ccbe)
    val red = tone(0xff982018, 0xffffa595)
    val deep = tone(0xff911d19, 0xff8f231d)
    val lacquer = tone(0xffa8271d, 0xffb02922)
    val good = tone(0xff16593d, 0xffa0e5c0)
    val wait = tone(0xff764610, 0xfff6c584)
    val paper = tone(0xfffffcf7, 0xff2b2723)
    val edge = tone(0xfffcf9f2, 0xff27231f)
    val soft = tone(0xfff5efe6, 0xff39322b)
    val rule = tone(0xffd9ccb8, 0xff5a4e43)
    val desk = tone(0xffefeae0, 0xff171513)
    val onStatus = tone(0xffffffff, 0xff211d19)
    val glass = tone(0xf4f7f2e9, 0xf43a3530)
    val selection = tone(0xffe4ddd3, 0xff554c45)
}

private val LocalPalette = staticCompositionLocalOf { Palette(false) }
val palette: Palette @Composable get() = LocalPalette.current
val largeText: Boolean @Composable get() = LocalDensity.current.fontScale >= 1.28f

@Composable
fun Theme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val p = remember(dark) { Palette(dark) }
    val colors = if (dark) darkColorScheme() else lightColorScheme()
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = colors.copy(primary = p.red, background = p.desk,
            surface = p.paper, onSurface = p.ink, onBackground = p.ink, surfaceContainer = p.paper), content = content)
    }
}

@Composable
fun style(
    size: Int = 17, color: Color = palette.ink, weight: FontWeight = FontWeight.Normal,
    line: Int = size + 6, tracking: Float = 0f, serif: Boolean = false
) = TextStyle(
    fontFamily = if (serif) FontFamily.Serif else FontFamily.SansSerif,
    fontSize = size.sp, color = color, fontWeight = weight,
    lineHeight = line.sp, letterSpacing = tracking.sp, platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    localeList = androidx.compose.ui.text.intl.LocaleList("zh-CN")
)

@Composable
fun Label(
    text: String, modifier: Modifier = Modifier, size: Int = 17, color: Color = palette.ink,
    weight: FontWeight = FontWeight.Normal, line: Int = size + 6, align: TextAlign = TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE, tracking: Float = 0f, serif: Boolean = false
) {
    Text(text, modifier, style = style(size, color, weight, line, tracking, serif), textAlign = align,
        maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}
@Composable
fun Note(text: String, modifier: Modifier = Modifier, color: Color = palette.muted, size: Int = 15) =
    Label(text, modifier, size, color, line = size + 7)
@Composable
fun Title(text: String, size: Int, modifier: Modifier = Modifier) =
    Label(text, modifier.semantics { heading() }, size, weight = FontWeight.Bold, line = size + 9, serif = true)

// Nested sheets can draw text under the title and translucent navigation bar.
// Clip the canvas itself before drawing the scroll layer.
internal fun Modifier.clipViewport(): Modifier =
    drawWithContent { clipRect { this@drawWithContent.drawContent() } }

@Composable
fun Desk() {
    val p = palette
    BoxWithConstraints(Modifier.fillMaxSize().background(p.desk)) {
        val radius = with(LocalDensity.current) { maxOf(maxWidth, maxHeight).toPx() * .72f }
        Image(painterResource(R.drawable.desk), null, Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop, alignment = if (maxWidth < 600.dp) Alignment.TopStart else Alignment.Center,
            alpha = if (p.dark) .055f else .4f)
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(p.paper.copy(.38f), p.paper.copy(0f)), radius = radius)))
    }
}

@Composable
fun Wax(size: Int, stamp: Boolean = false) {
    var visible by remember { mutableStateOf(!stamp) }
    val scale by animateFloatAsState(if (visible) 1f else 1.44f, spring(.69f, 310f), label = "印章")
    val opacity by animateFloatAsState(if (visible) 1f else .12f, label = "落印")
    LaunchedEffect(Unit) { visible = true }
    Image(painterResource(R.drawable.wax), null, Modifier.size(size.dp).scale(scale).alpha(opacity)
        .rotate(-9f).shadow(4.dp, CircleShape, clip = false, spotColor = palette.deep.copy(.26f)))
}

@Composable
fun Paper(
    modifier: Modifier = Modifier, framed: Boolean = false, padding: PaddingValues = PaddingValues(23.dp),
    gap: Int = 0, content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Box(modifier.fillMaxWidth().shadow(8.dp, shape, clip = false, ambientColor = Color.Black.copy(.28f),
        spotColor = Color.Black.copy(.28f)).background(Brush.linearGradient(listOf(palette.paper, palette.edge)), shape)) {
        if (framed) Box(Modifier.matchParentSize().padding(9.dp).border(.8.dp, palette.rule.copy(.72f), RoundedCornerShape(11.dp)))
        Column(Modifier.fillMaxWidth().padding(padding), verticalArrangement = Arrangement.spacedBy(gap.dp), content = content)
    }
}

@Composable
fun SoftBox(padding: Int = 16, gap: Int = 9, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(palette.soft.copy(.68f), RoundedCornerShape(14.dp)).padding(padding.dp),
        verticalArrangement = Arrangement.spacedBy(gap.dp), content = content)
}

@Composable
fun Rule() = HorizontalDivider(thickness = .7.dp, color = palette.rule.copy(.66f))

fun Modifier.tap(label: String? = null, enabled: Boolean = true, action: () -> Unit) =
    clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = action)

@Composable
fun CircleButton(symbol: Symbol, label: String, glass: Boolean = true, color: Color = palette.ink,
                 enabled: Boolean = true, action: () -> Unit) {
    val shell = if (glass) Modifier.shadow(3.dp, CircleShape, spotColor = Color.Black.copy(.25f))
        .background(palette.glass).border(.7.dp, palette.rule.copy(.5f), CircleShape) else Modifier
    Box(Modifier.size(46.dp).then(shell).clip(CircleShape).alpha(if (enabled) 1f else .45f)
        .semantics { contentDescription = label }.tap(enabled = enabled, action = action), contentAlignment = Alignment.Center) {
        Glyph(symbol, 22, color, if (symbol == Symbol.BACK) 2.5f else 1.8f)
    }
}

@Composable
fun ClearButton(label: String, action: () -> Unit) {
    Box(Modifier.size(46.dp).clip(CircleShape).semantics { contentDescription = label }.tap(action = action),
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(18.dp).background(palette.muted, CircleShape), contentAlignment = Alignment.Center) {
            Glyph(Symbol.CLOSE, 13, palette.paper, 2.7f)
        }
    }
}

enum class ButtonStyle { RED, LINE, QUIET }
@Composable
fun Action(
    title: String, kind: ButtonStyle = ButtonStyle.RED, icon: Symbol? = null,
    enabled: Boolean = true, compact: Boolean = false, color: Color = palette.ink,
    action: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .974f else 1f, label = "按下")
    val shape = RoundedCornerShape(13.dp)
    val red = kind == ButtonStyle.RED
    val ink = if (red) Color.White else color
    val surface = when (kind) {
        ButtonStyle.RED -> Modifier.shadow(5.dp, shape, spotColor = palette.lacquer.copy(.4f))
            .background(Brush.linearGradient(listOf(palette.lacquer, palette.deep)), shape)
        ButtonStyle.LINE -> Modifier.background(palette.paper, shape).border(.9.dp, palette.rule, shape)
        ButtonStyle.QUIET -> Modifier
    }
    Row(Modifier.fillMaxWidth().scale(scale).alpha(if (enabled) 1f else .49f).then(surface).clip(shape)
        .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = action)
        .heightIn(min = if (!red) 49.dp else if (compact) 51.dp else 56.dp).padding(horizontal = 11.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (icon != null) { Glyph(icon, 21, ink); Spacer(Modifier.width(9.dp)) }
        Label(title, size = if (kind == ButtonStyle.LINE) 16 else 17, color = ink,
            weight = if (red) FontWeight.SemiBold else FontWeight.Medium, align = TextAlign.Center)
    }
}

@Composable
fun FlexLine(
    modifier: Modifier = Modifier, gap: Int = 12, spread: Boolean = true,
    left: @Composable () -> Unit, right: @Composable () -> Unit
) {
    androidx.compose.ui.layout.Layout(content = { Box { left() }; Box { right() } }, modifier = modifier.fillMaxWidth()) { measurables, limits ->
        val a = measurables[0].measure(limits.copy(minWidth = 0, minHeight = 0))
        val b = measurables[1].measure(limits.copy(minWidth = 0, minHeight = 0))
        val space = gap.dp.roundToPx()
        if (a.width + b.width + space <= limits.maxWidth) {
            val height = maxOf(a.height, b.height)
            layout(limits.maxWidth, height) {
                a.placeRelative(0, (height - a.height) / 2)
                b.placeRelative(if (spread) limits.maxWidth - b.width else a.width + space, (height - b.height) / 2)
            }
        } else {
            val dy = 4.dp.roundToPx()
            layout(limits.maxWidth, a.height + b.height + dy) { a.placeRelative(0, 0); b.placeRelative(0, a.height + dy) }
        }
    }
}

@Composable
fun ActionRow(
    title: String, value: String = "", icon: Symbol? = null, tone: Color = palette.muted,
    chevron: Symbol? = Symbol.NEXT, enabled: Boolean = true, label: String? = null, height: Int = 52,
    titleColor: Color = palette.ink, action: () -> Unit
) {
    Row(Modifier.fillMaxWidth().alpha(if (enabled) 1f else .55f).semantics(mergeDescendants = true) {
        if (label != null) contentDescription = label
    }.tap(enabled = enabled, action = action).heightIn(min = height.dp).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null && !largeText) Glyph(icon, 20, tone)
        if (value.isEmpty()) Label(title, Modifier.weight(1f), color = titleColor, weight = FontWeight.Medium)
        else FlexLine(Modifier.weight(1f), left = { Label(title, color = titleColor, weight = FontWeight.Medium) },
            right = { Label(value, size = 15, color = tone) })
        if (chevron != null) Glyph(chevron, 17, palette.muted, 2.4f)
    }
}

@Composable
fun Disclosure(
    title: String, icon: Symbol? = null, initial: Boolean = false, small: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    var open by remember(title) { mutableStateOf(initial) }
    Disclosure(title, open, { open = it }, icon, small, content)
}

@Composable
fun Disclosure(
    title: String, open: Boolean, onOpenChange: (Boolean) -> Unit,
    icon: Symbol? = null, small: Boolean = false, content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxWidth().animateContentSize()) {
        Row(Modifier.fillMaxWidth().semantics { stateDescription = if (open) "已展开" else "已收起" }
            .tap { onOpenChange(!open) }.heightIn(min = 48.dp).padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (icon != null && !largeText) Glyph(icon, 20, palette.muted)
            Label(title, Modifier.weight(1f), if (small) 15 else 17, if (small) palette.muted else palette.ink, FontWeight.Medium)
            Glyph(if (open) Symbol.DOWN else Symbol.NEXT, 17, palette.ink, 2.4f)
        }
        if (open) Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
fun SuccessMark(color: Color = palette.good, size: Int = 21) {
    Box(Modifier.size(size.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
        Glyph(Symbol.CHECK, (size * .76).toInt(), palette.onStatus, 2.8f)
    }
}
@Composable
fun Notice(message: String, error: Boolean = false) {
    if (message.isEmpty()) return
    val color = if (error) palette.red else palette.good
    Row(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (error) Glyph(Symbol.WARN, 19, color) else SuccessMark(size = 18)
        Label(message, size = 15, color = color, weight = FontWeight.Medium)
    }
}
@Composable
fun Field(
    value: String, label: String, placeholder: String = "", limit: Int = 512, multi: Boolean = false,
    onDone: () -> Unit = {}, onChange: (String) -> Unit
) {
    BasicTextField(value, { if (it.length <= limit) onChange(it) }, Modifier.fillMaxWidth()
        .semantics { contentDescription = label }.background(palette.soft.copy(.68f), RoundedCornerShape(11.dp))
        .border(.9.dp, palette.rule, RoundedCornerShape(11.dp)).padding(horizontal = 14.dp, vertical = 11.dp),
        textStyle = style(17), singleLine = !multi, minLines = if (multi) 3 else 1, maxLines = if (multi) 6 else 1,
        cursorBrush = SolidColor(palette.red),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = if (multi) ImeAction.Default else ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() })) { inner ->
        Box(Modifier.heightIn(min = 28.dp), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Label(placeholder, color = palette.muted)
            inner()
        }
    }
}
@Composable
fun Code(label: String, value: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Note(label, size = 14)
        SelectionContainer { Text(value, style = style(14).copy(fontFamily = FontFamily.Monospace)) }
    }
}

