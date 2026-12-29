package app.shiyin.vow.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.shiyin.vow.*
import app.shiyin.vow.core.*
import app.shiyin.vow.data.Record

@Composable
fun ProofPanel(vm: ShiyinModel, r: Record) {
    val e = r.entry
    val h = r.history
    val obs = h.observation
    val submit = vm.tasks[r.id] == Task.SUBMIT
    val complete = e.complete
    val count = if (complete) 6 else obs?.confirmations
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Label("设备签署时间（北京时间）", size = 15, weight = FontWeight.Medium)
        Label(time(e.vow.created), size = 15, color = palette.muted)
    }
    Rule()
    Column {
        StepRow(if (largeText) "时间戳服务" else "OpenTimestamps", when {
            e.pending.isNotEmpty() -> "已收回执"
            e.proof != null -> "已有证明"
            submit -> "提交中"
            else -> "未收到回执"
        }, done = r.evidence, active = true) {
            if (largeText) Note("OpenTimestamps", size = 14)
            val whenReceived = e.received
            if (whenReceived != null) FlexLine(spread = false, left = { Note("设备接收时间") },
                right = { Note(time(whenReceived)) })
            else if (r.evidence) Note(if (e.pending.isEmpty()) "已取得时间证明。" else "这份原件没有设备接收时间记录。")
            else if (submit) Note("原件已保存，正在提交数字指纹。")
            else Note(if (vm.owns) "请联网后重新提交，不用再签一次。" else "尚无时间戳回执。")
        }
        StepRow("比特币记录", when {
            h.conflict -> "有差异"
            complete -> "已核对"
            h.unavailable -> "待查询"
            count != null && count >= 6 && e.proof == null -> "等待证明"
            count != null && count > 0 -> "确认中"
            count == 0 -> "待收录"
            e.proof != null -> "核验中"
            else -> "等待中"
        }, done = complete && !h.conflict, active = r.evidence, warn = h.conflict) {
            val first = e.chain.firstOrNull() ?: obs?.headers?.firstOrNull()
            if (first != null) Note("区块 #${first.height}　·　${time(first.date)}", size = 13)
            Note(when {
                h.conflict -> "区块记录不一致，请重新核对。"
                complete -> "已从签名原件核对到区块。区块时间为近似值。"
                h.unavailable -> "暂时查不到最新进度，稍后会自动再查。"
                count != null && count >= 6 && e.proof == null -> "合并交易已确认，还需等到这份誓言的完整证明。"
                count != null && count >= 6 -> "已取得证明，正在核对连续的六个区块。"
                count != null && count > 0 -> "合并交易已被区块收录，只写入一次。再接 ${6 - count} 个区块就满 6 次确认。"
                count == 0 -> "合并交易已发出，等待区块收录。"
                e.proof != null -> "已经取得证明，等待联网核验。"
                r.evidence -> "还没收到交易进度，暂时无法显示确认次数。"
                else -> "收到回执后，可在这里查看进度。"
            })
        }
        if (count != null) Trail(r, count)
        StepRow("离线凭证", when {
            h.conflict -> "暂停导出"
            vm.owns && r.ready -> "可导出"
            complete -> "离线通过"
            else -> "待生成"
        }, done = complete && !h.conflict, active = false, warn = h.conflict, last = true) {
            Note(if (complete) "已在本机核对原件、署名和文件随附的区块证明。"
                else "完成六次确认并核对原件后，将生成 HTML。")
        }
    }
    h.checkedAt?.let { Note("本机首次核验通过　${time(it)}", size = 14) }
    if (r.evidence && !complete) {
        Action(if (vm.busy) "正在更新…" else "更新进度", ButtonStyle.LINE, enabled = !vm.busy) { vm.poll() }
    }
    Column {
        Rule()
        ActionRow("从原文到区块", icon = Symbol.TRACE) { vm.push(Panel.TRACE) }
        Rule()
        ActionRow("凭证详情", icon = Symbol.DETAILS) { vm.push(Panel.DETAILS) }
        Rule()
    }
    Disclosure("如何核验这份誓言？") {
        Note("合并交易所在的区块算第 1 次确认。此后每接上一个新区块就多 1 次确认，原区块被替换的可能性随之降低。")
        Note("还需用完整时间证明从这份签名原件算到区块头中的默克尔根，才能确认合并交易包含这份誓言的指纹。最后核对前后相连的六个区块。")
        Note("签署时间与回执接收时间来自设备。区块时间由矿工填写，可能与手机时钟有偏差。收到回执不代表比特币已经收录。")
    }
}

@Composable
private fun StepRow(
    name: String, status: String, done: Boolean, active: Boolean, warn: Boolean = false,
    last: Boolean = false, content: @Composable ColumnScope.() -> Unit
) {
    val p = palette
    val color = when { warn -> p.red; done -> p.good; active -> p.wait; else -> p.muted }
    Row(Modifier.fillMaxWidth().drawBehind {
        if (!last) drawLine(p.rule, Offset(10.5.dp.toPx(), 26.dp.toPx()), Offset(10.5.dp.toPx(), size.height), 1.dp.toPx())
    }, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.padding(top = 2.dp).size(21.dp), contentAlignment = Alignment.Center) {
            when {
                warn -> Glyph(Symbol.WARN, 20, color)
                done -> SuccessMark()
                active -> Glyph(Symbol.CLOCK, 21, color)
                else -> Box(Modifier.size(20.dp).border(1.dp, p.rule, CircleShape),
                    contentAlignment = Alignment.Center) { Box(Modifier.size(4.dp).background(p.muted, CircleShape)) }
            }
        }
        Column(Modifier.weight(1f).padding(bottom = if (last) 0.dp else 13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FlexLine(left = { Label(name, weight = FontWeight.SemiBold) },
                right = { Label(status, size = 15, color = color, weight = FontWeight.Medium) })
            content()
        }
    }
}

@Composable
private fun Trail(r: Record, count: Int) {
    val done = r.entry.complete
    val obs = r.history.observation
    val headers = if (done) r.entry.chain else obs?.headers.orEmpty()
    val start = headers.firstOrNull()?.height ?: obs?.height
    val n = count.coerceIn(0, 6)
    val tone = if (done) palette.good else palette.wait
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(bottom = 15.dp)
        .background(tone.copy(.08f), RoundedCornerShape(10.dp)).padding(horizontal = 11.dp)) {
        Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            stateDescription = if (expanded) "已展开" else "已收起"
        }.tap { expanded = !expanded }.padding(vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            FlexLine(left = {
                Label(if (done) "已核对 6 / 6 个区块" else "已确认 $n / 6", size = 15, color = tone, weight = FontWeight.SemiBold)
            }, right = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Label(if (expanded) "收起确认详情" else "查看每次确认", size = 13, color = tone, weight = FontWeight.Medium)
                    Glyph(if (expanded) Symbol.UP else Symbol.DOWN, 15, tone)
                }
            })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                for (i in 1..6) {
                    val shape = RoundedCornerShape(6.dp)
                    Label(i.toString(), Modifier.weight(1f).background(if (i <= n) tone else palette.paper, shape)
                        .border(1.dp, if (i <= n + 1) tone else palette.rule, shape).padding(vertical = 5.dp),
                        15, if (i <= n) palette.onStatus else if (i == n+1) tone else palette.muted,
                        FontWeight.SemiBold, align = TextAlign.Center)
                }
            }
        }
        if (expanded) {
            Rule()
            Note(when {
                done -> "文件内的 6 个区块依次相连，已逐个核对。"
                n >= 6 && obs?.batch == true -> "累计 $count 次确认，等待完整证明。"
                n >= 6 -> "累计 $count 次确认，等待区块核验。"
                start != null -> "还需 ${6-n} 个新区块 · 下一块 #${start+n}"
                else -> "交易被收录时算第 1 次。"
            }, Modifier.padding(top = 10.dp), tone, 14)
            Note("这笔交易只写入一次。收录它的区块算第 1 次，之后每接一个区块再加 1 次。", Modifier.padding(vertical = 9.dp))
            for (i in 1..6) {
                Rule()
                Column(Modifier.padding(vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val status = when { done -> "已核对"; i <= n -> "已确认"; i == n + 1 -> "等待中"; else -> "待确认" }
                    FlexLine(left = { Label("第 $i 次　" + if (i == 1) "交易被区块收录" else "接上第 ${i-1} 个新区块", size = 15, weight = FontWeight.Medium) },
                        right = { Label(status, size = 13, color = if (i <= n) tone else palette.muted) })
                    val header = headers.getOrNull(i-1)
                    if (header != null) Note("区块 #${header.height}　·　${time(header.date).drop(5)}", color = tone, size = 13)
                    else if (start != null) Note("区块 #${start+i-1}", size = 13)
                }
            }
            Rule()
            Note("按区块顺序计数。时间由矿工填写，可能与手机时钟有偏差。", Modifier.padding(vertical = 8.dp), size = 13)
            if (done) Note("以上核对使用文件随附的区块头。当前主网的复核结果单独显示。")
            Action("收起确认详情", ButtonStyle.QUIET, color = tone) { expanded = false }
        }
    }
}

@Composable
fun ReviewPanel(vm: ShiyinModel, r: Record) {
    val report = vm.reports[r.id] ?: r.history.review
    val locked = r.history.conflict
    LaunchedEffect(r.id) { if (report == null && !locked && !vm.busy) vm.review() }
    Note("向公开来源查询区块记录。不会发送誓言和署名。")
    if (locked && report?.conflicts == 0) Notice("上次的差异仍未排除。在复核通过前，不能导出或分享。", true)
    Rule()
    if (report != null) {
        val pending = report.pending > 0
        val color = when { report.conflicts > 0 -> palette.red; report.passed -> palette.good; else -> palette.wait }
        val title = when {
            report.conflicts > 0 -> "主网记录不一致"
            pending -> "正在联网复核…"
            report.passed -> "联网复核成功"
            else -> "复核失败，结果不足"
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (report.passed) SuccessMark() else Glyph(if (pending) Symbol.CLOCK else Symbol.WARN, 20, color)
                Label(title, color = color, weight = FontWeight.SemiBold)
            }
            Note(when {
                report.passed -> "凭证中的 6 个区块与主网记录一致。"
                report.conflicts > 0 -> "已暂停导出和分享。请稍后重新复核。"
                pending -> "已收到 ${5-report.pending} 家来源的结果。"
                else -> "没有足够的有效结果，请检查网络后重试。"
            })
            Note("共查 5 家，${report.matches + report.conflicts} 家查到记录。", size = 14)
            Row(Modifier.fillMaxWidth().background(palette.soft, RoundedCornerShape(11.dp)).padding(vertical = 10.dp)) {
                for ((count, label, tint) in listOf(Triple(report.matches, "一致", palette.good),
                    Triple(report.conflicts, "不一致", if (report.conflicts > 0) palette.red else palette.muted),
                    Triple(report.unavailable, "未连上", palette.muted))) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Label("$count 家", size = 18, color = tint, weight = FontWeight.SemiBold)
                        Label(label, size = 13, color = tint, align = TextAlign.Center)
                    }
                }
            }
            Note("北京时间　${time(report.at)}", size = 13)
        }
        Disclosure("查看各家结果", initial = report.conflicts > 0) {
            report.rows.forEach { row ->
                val source = Source.entries.first { it.host == row.id }
                Rule()
                FlexLine(left = {
                    Column {
                        Label(source.label, size = 16, weight = FontWeight.Medium)
                        if (source.label != row.id) Note(row.id, size = 13)
                    }
                }, right = {
                    Label(row.status, size = 14, color = if (row.conflict) palette.red else if (row.state == "match") palette.good else palette.muted)
                })
                if (row.conflict) row.hash?.let { Code("返回的区块哈希", it) }
            }
            Rule()
            Note("本次查询第 6 个区块 #${report.height}。它与前 5 个区块逐一相连，这些连接已在本机核对。")
            Code("凭证中的区块哈希", report.expected)
        }
    }
    Note("至少 2 家一致，且没有来源报告冲突，才算复核成功。网络超时或服务不可用不算不一致。")
    Action(if (vm.busy) "正在复核…" else "再次联网复核", enabled = !vm.busy, action = vm::review)
}

@Composable
fun DetailsPanel(vm: ShiyinModel, r: Record) {
    val v = r.vow
    val open = LocalUriHandler.current
    fun external(url: String) {
        try { open.openUri(url) } catch (_: Exception) { vm.problem("无法打开链接", "请检查系统浏览器。") }
    }
    v.title?.let { Code("标题", it) }
    Code("署名（自填）", v.displayBy)
    Code("设备签署时间 · UTC", v.created.toString())
    Code("文件指纹 · SHA-256", v.id)
    Action("复制文件指纹", ButtonStyle.LINE, Symbol.COPY) { vm.copy(v.id) }
    val first = r.entry.chain.firstOrNull()
    r.entry.proof?.let { Code("从誓言重算的默克尔根", it.root) }
    first?.let { Code("从比特币区块头读取的默克尔根", it.root) }
    Code("签名公钥 · Ed25519", v.key)
    Code("签名", v.signature)
    val obs = r.history.observation
    if (obs != null) {
        Code("核对来源", obs.sources.joinToString(" · "))
        obs.txid?.let { tx ->
            Code(if (obs.batch) "合并交易 · 待核对这份誓言" else "比特币交易", tx)
            Action("查看主网交易", ButtonStyle.LINE) { external("https://mempool.space/zh/tx/$tx") }
        }
    }
    if (first != null) {
        Code("所附区块 #${first.height}", first.id)
        Note(first.date.toString())
        if (r.entry.complete) Code("第 6 次确认的区块 #${first.height+5}", r.entry.chain.last().id)
        Action("查看比特币区块", ButtonStyle.LINE) { external("https://mempool.space/zh/block/${first.id}") }
    }
    Note("本机从签名原件计算到区块默克尔根，并向公开服务核对区块头。要独立验证时间，请一并保存 .txt 原件和 .ots 时间证明。")
    Action("使用 OpenTimestamps 核验", ButtonStyle.LINE) { external("https://opentimestamps.org/") }
}

