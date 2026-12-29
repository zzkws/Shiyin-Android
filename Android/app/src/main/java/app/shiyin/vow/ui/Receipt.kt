package app.shiyin.vow.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.shiyin.vow.*
import app.shiyin.vow.core.day
import app.shiyin.vow.data.Record

enum class Tone { GOOD, WAIT, ERROR }
val Tone.color: Color @Composable get() = when (this) {
    Tone.GOOD -> palette.good
    Tone.WAIT -> palette.wait
    Tone.ERROR -> palette.red
}
enum class Next(val label: String) {
    SAVE("保存凭证"), SAVE_AGAIN("再存一份"), RETRY("重新提交"), QUERY("重新查询"), KEEP("收进誓言簿"),
    REVIEW("联网复核"), RESULTS("查看复核结果")
}
data class Status(
    val title: String, val note: String, val progress: String, val short: String,
    val tone: Tone, val next: Next? = null
)

fun receiptStatus(r: Record, task: Task?, origin: Origin, owner: Boolean): Status {
    val book = origin == Origin.BOOK
    val own = owner && book
    val keep = if (book) null else Next.KEEP
    val leave = if (book) "可以先离开，稍后到誓言簿查看。" else "稍后可以再次查看进度。"
    val h = r.history
    val observation = h.observation
    val n = observation?.confirmations ?: 0
    if (h.conflict) return if (r.entry.complete)
        Status("主网记录不一致", "已暂停导出和分享。离线证明仍可查看。", "离线证明", "记录不一致", Tone.ERROR, Next.RESULTS)
        else Status("证明未通过核验", "请核对原件后再试。已暂停导出和分享。", "查看依据", "核验未通过", Tone.ERROR, Next.QUERY)
    if (r.entry.complete) {
        if (!own) return Status("离线核验通过",
            if (origin == Origin.EXAMPLE) "这份示例的原文和署名与随附的证明一致。" else "原文和署名与随附的证明一致。",
            "已核对 6 个区块", "可离线核验", Tone.GOOD, keep)
        if (!r.ready) return Status("离线核验通过", "这份凭证还需在本机联网复核一次，之后就能保存。",
            "已核对 6 个区块", "可离线核验", Tone.GOOD, Next.REVIEW)
        val saved = h.savedAt != null
        return Status(if (saved) "凭证已存到「文件」" else "凭证已生成",
            when { task == Task.REVIEW -> "正在联网复核。完成后可保存凭证。"
                saved -> "保存的文件可以离线核对原文和署名。"
                else -> "保存到「文件」，以后离线也能核对原文和署名。" },
            "比特币已确认 6 次", "凭证已生成", Tone.GOOD, if (saved) Next.SAVE_AGAIN else Next.SAVE)
    }
    if (task == Task.SUBMIT) return Status("已签署", "原件已存入誓言簿。正在提交数字指纹。", "提交中", "已签署，正在提交", Tone.GOOD)
    if (!r.evidence) return if (own) Status("已签署，尚未收到回执", "原件已存入誓言簿。联网后重试，无需重新签署。",
        "未收到回执", "未收到回执", Tone.WAIT, Next.RETRY)
    else Status("仅有签名原件", "还没有时间证明。可向发誓人索取进度链接。", "尚无回执", "仅有签名原件", Tone.WAIT, keep)
    if (h.unavailable) return if (r.entry.proof != null)
        Status("已有证明，等待联网核验", "已保留这份原件。恢复网络后可继续核验。", "等待联网", "等待联网核验", Tone.WAIT, Next.QUERY)
        else Status("已签署，暂时查不到进度", "已收到回执，无需重新提交。$leave", "暂时无法更新", "等待比特币记录", Tone.WAIT, Next.QUERY)
    if (observation != null) {
        if (observation.batch) {
            if (observation.height == null) return Status("已签署，等待交易收录", leave, "交易已发出", "等待交易收录", Tone.WAIT, keep)
            if (n >= 6 || n >= (observation.target ?: 6)) {
                val note = if ((observation.target ?: 6) > n) "时间戳服务还需等到第 ${observation.target} 次确认。"
                    else "收到证明后，App 会核对原文和署名。"
                return Status("正在等完整证明", note, "比特币已确认 $n 次", "等待完整证明", Tone.WAIT, keep)
            }
        }
        if (!observation.batch && observation.sources.size < 2)
            return Status("等待更多来源核对", leave, "比特币已确认 ${minOf(6,n)} / 6 次", "核验中", Tone.WAIT, keep)
        if (n >= 6) return Status("正在准备离线凭证", "主网核验通过，正在补齐随附的区块记录。", "比特币已确认 6 次", "核验中", Tone.WAIT, keep)
        return Status(if (observation.batch) "已签署，正在确认" else "比特币正在确认", leave,
            "比特币已确认 $n / 6 次", "确认中 · $n / 6", Tone.WAIT, keep)
    }
    if (r.entry.proof != null)
        return Status("正在核对比特币记录", leave, "已取得时间证明", "核验中", Tone.WAIT, keep)
    return Status("已签署，等待比特币记录", leave, "已收到回执", "等待比特币记录", Tone.GOOD, keep)
}

@Composable
fun Receipt(vm: ShiyinModel, r: Record, scroll: ScrollState) {
    val state = receiptStatus(r, vm.tasks[r.id], vm.origin, vm.owns)
    val share = vm.owns && (r.publishable || r.ready || r.history.grant != null)
    val refresh = !r.entry.complete && r.evidence && state.next != Next.QUERY
    val keep = vm.origin != Origin.BOOK && state.next != Next.KEEP && !r.history.conflict
    val more = vm.origin == Origin.BOOK || refresh || keep
    val haptics = LocalHapticFeedback.current
    val stamp = remember(r.id) { vm.justSigned && !vm.playedSeal }
    LaunchedEffect(stamp) {
        if (stamp) {
            vm.playedSeal = true
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        TopBar(vm.origin.label, onBack = vm::back) {
            if (share || more) {
                var menu by remember { mutableStateOf(false) }
                Row(Modifier.shadow(3.dp, CircleShape, spotColor = Color.Black.copy(.3f))
                    .background(palette.glass, CircleShape).border(.6.dp, palette.rule.copy(.66f), CircleShape)) {
                    if (share) CircleButton(Symbol.SHARE, "分享", false) { vm.push(Panel.SHARE) }
                    if (share && more) Spacer(Modifier.width(19.dp))
                    if (more) Box {
                        CircleButton(Symbol.MORE, "更多操作", false) { menu = true }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = palette.paper) {
                            if (refresh) DropdownMenuItem(
                                text = { Label("更新进度") }, trailingIcon = { Glyph(Symbol.REFRESH) },
                                enabled = !vm.busy, onClick = { menu = false; vm.poll() })
                            if (keep) DropdownMenuItem(
                                text = { Label("收进誓言簿") }, trailingIcon = { Glyph(Symbol.BOOK) },
                                enabled = !vm.busy, onClick = { menu = false; vm.keep() })
                            if (vm.owns && r.ready) DropdownMenuItem(
                                text = { Label("导出备份") }, trailingIcon = { Glyph(Symbol.ARCHIVE) },
                                enabled = !vm.busy, onClick = { menu = false; vm.push(Panel.BACKUP) })
                            if (vm.origin == Origin.BOOK) DropdownMenuItem(
                                text = { Label("从本机移除", color = palette.red) },
                                trailingIcon = { Glyph(Symbol.REMOVE, color = palette.red) },
                                enabled = !vm.busy, onClick = { menu = false; vm.confirmRemove() })
                        }
                    }
                }
            }
        }
        Column(Modifier.widthIn(max = 680.dp).fillMaxWidth().clipViewport().verticalScroll(scroll)
            .padding(start = 17.dp, end = 17.dp, top = 12.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)) {
            val v = r.vow
            Paper(framed = true, padding = PaddingValues(start = 27.dp, end = 27.dp, top = 28.dp, bottom = 24.dp), gap = 20) {
                Label(day(v.created), size = 15, color = palette.muted)
                v.title?.let { SelectionContainer { Title(it, 28) } }
                SelectionContainer { Label(v.text, Modifier.fillMaxWidth(), if (v.title == null) 23 else 21,
                    weight = if (v.title == null) FontWeight.Bold else FontWeight.Normal, line = 31, serif = true) }
                Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "签名详情" }
                    .tap { vm.push(Panel.SIGNATURE) }.heightIn(min = 50.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Label(v.displayBy, size = 20, align = TextAlign.End, serif = true)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Label(if (vm.claimed) "已认领" else "已签署", size = 15, color = palette.muted)
                            Glyph(Symbol.NEXT, 15, palette.muted, 2.4f)
                        }
                    }
                    if (!largeText) Wax(68, stamp = stamp)
                }
            }
            Paper(padding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 7.dp)) {
                Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    when (state.tone) {
                        Tone.GOOD -> SuccessMark()
                        Tone.ERROR -> Glyph(Symbol.WARN, 21, palette.red)
                        Tone.WAIT -> Glyph(if (state.next == Next.RETRY) Symbol.WARN else Symbol.CLOCK, 21, palette.wait)
                    }
                    Label(state.title, Modifier.semantics { heading() }, 20,
                        if (state.tone == Tone.ERROR) palette.red else palette.ink, FontWeight.SemiBold)
                }
                Note(state.note, Modifier.padding(top = 9.dp, bottom = 16.dp))
                if (vm.notice.isNotEmpty()) { Notice(vm.notice); Spacer(Modifier.height(12.dp)) }
                state.next?.let { next ->
                    val query = next == Next.QUERY
                    val available = !vm.busy && !vm.working
                    Action(if (query && vm.busy) "正在更新…" else next.label,
                        if (query || next == Next.SAVE_AGAIN) ButtonStyle.LINE else ButtonStyle.RED, enabled = available) {
                        when (next) {
                            Next.SAVE, Next.SAVE_AGAIN -> vm.export(Format.HTML)
                            Next.KEEP -> vm.keep()
                            Next.QUERY -> vm.poll()
                            Next.RETRY -> vm.submit()
                            Next.REVIEW, Next.RESULTS -> vm.push(Panel.REVIEW)
                        }
                    }
                    Spacer(Modifier.height(if (r.entry.complete) 6.dp else 15.dp))
                }
                if (r.entry.complete) ActionRow("预览凭证", icon = Symbol.PREVIEW) { vm.preview = true }
                Rule()
                ActionRow("证明过程", state.progress, Symbol.PROOF) { vm.push(Panel.PROOF) }
                if (r.entry.complete && state.next != Next.RESULTS && state.next != Next.REVIEW) {
                    val report = vm.reports[r.id] ?: r.history.review
                    val status = when {
                        report == null -> "可选"
                        report.pending > 0 -> "复核中…"
                        report.passed -> "已通过 · ${report.matches} 家一致"
                        report.matches == 1 -> "复核失败 · 仅 1 家一致"
                        else -> "复核失败"
                    }
                    Rule()
                    val tone = when {
                        report == null || report.pending > 0 -> palette.muted
                        report.passed -> palette.good
                        else -> palette.wait
                    }
                    ActionRow("联网复核", status, Symbol.GLOBE, tone) { vm.push(Panel.REVIEW) }
                }
            }
        }
    }
}

@Composable
fun ReceiptPanel(vm: ShiyinModel, item: Record, panel: Panel) {
    when (panel) {
        Panel.SIGNATURE -> SignaturePanel(vm, item)
        Panel.PROOF -> ProofPanel(vm, item)
        Panel.DETAILS -> DetailsPanel(vm, item)
        Panel.REVIEW -> ReviewPanel(vm, item)
        Panel.SHARE -> SharePanel(vm, item)
        Panel.QR -> ShareLink(vm)
        Panel.BACKUP -> {
            Note("可在另一台设备导入完整备份。签名原件和时间证明可交给 OpenTimestamps 独立核验。备份不含私钥。")
            Action("完整备份 (.json)", ButtonStyle.LINE) { vm.export(Format.JSON) }
            Action("签名原件 (.txt)", ButtonStyle.LINE) { vm.export(Format.TXT) }
            Action("时间证明 (.ots)", ButtonStyle.LINE) { vm.export(Format.OTS) }
        }
        else -> Unit
    }
}

