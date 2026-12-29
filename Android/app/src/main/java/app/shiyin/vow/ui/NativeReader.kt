package app.shiyin.vow.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.shiyin.vow.Panel
import app.shiyin.vow.ShiyinModel
import app.shiyin.vow.core.*
import app.shiyin.vow.data.Record

// Devices without a working Android System WebView still read the exact
// same verified Entry. No external browser or network is needed.
@Composable
fun NativeReader(vm: ShiyinModel, r: Record, trace: Boolean) {
    Column(Modifier.widthIn(max = 680.dp).fillMaxSize().clipViewport().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (trace) NativeTrace(r) else {
            val v = r.vow
            Paper(framed = true, padding = PaddingValues(25.dp), gap = 18) {
                FlexLine(left = { Label("誓言印章", size = 22, color = palette.red, weight = FontWeight.Bold) },
                    right = { Note(v.number, size = 13) })
                v.title?.let { Title(it, 24) }
                SelectionContainer { Label(v.text, size = 22, weight = FontWeight.SemiBold, line = 34) }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        Note("发誓人")
                        Label(v.displayBy, size = 18)
                    }
                    Wax(75)
                }
                Rule()
                FlexLine(left = { Note("设备签署时间", size = 14) }, right = { Note(time(v.created), size = 14) })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                SuccessMark()
                Title("离线核验通过", 20)
            }
            Note("原文、署名和随附的区块证明一致。")
            if (r.history.conflict) Notice("主网记录不一致，已暂停导出和分享。", true)
            Note("联网复核将查询 5 家来源。只发送公开的区块高度，不发送誓言和署名。")
            Action(if (r.history.review == null) "联网复核" else "查看复核结果") { vm.push(Panel.REVIEW) }
            Column {
                ActionRow("证明过程", "已核对 6 个区块") { vm.push(Panel.PROOF) }
                Rule()
                ActionRow("从原文到区块") { vm.push(Panel.TRACE) }
                Rule()
                ActionRow("核对签署人") { vm.push(Panel.SIGNATURE) }
                Rule()
                ActionRow("凭证详情") { vm.push(Panel.DETAILS) }
            }
        }
    }
}

@Composable
private fun NativeTrace(r: Record) {
    val e = r.entry
    val v = e.vow
    val proof = e.proof
    val observation = r.history.observation
    if (r.history.conflict) Notice("此前查到不一致的记录。以下为本机原件和随附材料。", true)
    Title("1　签署誓言", 20)
    Note("签名已核对。署名由发誓人自行填写。")
    v.title?.let { Code("标题", it) }
    Code("正文", v.text)
    Code("发誓人", v.displayBy)
    Code("设备签署时间 · 北京时间", time(v.created))
    Code("随机数 · 十六进制", v.nonce.decode64().hex)
    Disclosure("签名原件里还有什么？") { Code("签名原件", v.doc.decode64().decodeStrict()) }
    Rule()
    Title("2　生成数字指纹", 20)
    Note("对签名原件的 ${v.doc.decode64().size} 字节计算 SHA-256，提交给时间戳服务的只有 32 字节指纹。")
    Code("原件指纹", e.id)
    Rule()
    Title("3　时间戳回执与合并", 20)
    if (!r.evidence) Note("等待时间戳服务返回回执。")
    e.received?.let { Note("设备接收时间　${time(it)}") }
    e.pending.forEach { Code("${it.name} 回执查询值", it.message) }
    val steps = proof?.steps ?: e.pending.firstOrNull()?.steps.orEmpty()
    if (steps.isNotEmpty()) Disclosure("查看 ${steps.size} 步合并运算") {
        steps.forEachIndexed { index, step ->
            val op = when (step.tag) {
                8 -> "SHA-256"
                0xf0 -> "向后拼接"
                0xf1 -> "向前拼接"
                0xf2 -> "反转字节顺序"
                0xf3 -> "编码为十六进制"
                else -> "处理数据"
            }
            val label = "${index + 1}　$op　${step.size} 字节"
            if (step.hash != null) Code(label, step.hash) else Note(label)
        }
    }
    Rule()
    Title("4　交易与区块", 20)
    observation?.txid?.let { Code(if (observation.batch) "合并交易 · 待核对" else "交易", it) }
    if (proof == null) Note("仍在等完整时间证明，交易确认次数不能单独证明这份原件。")
    else Code("从签名原件重算的默克尔根", proof.root)
    e.chain.firstOrNull()?.let { Code("区块 #${it.height} 的默克尔根", it.root) }
    Rule()
    Title("5　六次确认", 20)
    if (e.complete) Note("原件与随附的六个区块一致。区块时间为近似值。")
    else Note("尚未完成核验。完整证明和六个连续区块都核对通过后才能生成凭证。")
    for (header in e.chain) Code("区块 #${header.height}　${time(header.date)}", header.id)
}
