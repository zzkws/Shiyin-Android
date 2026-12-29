package app.shiyin.vow

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.shiyin.vow.core.*
import app.shiyin.vow.data.*
import app.shiyin.vow.data.Record
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import java.io.File
import java.time.Instant

enum class Tab(val label: String) { WRITE("写誓言"), BOOK("誓言簿"), KEYS("我的密钥") }
enum class Origin(val label: String) { BOOK("誓言凭证"), EXAMPLE("示例凭证"), IMPORT("分享的誓言") }
enum class Panel {
    SETTINGS, HELP, PRIVACY, LICENSES, LICENSE, CONFIRM, PICK_KEY, KEY_DETAIL, NAME_KEY, SIGNATURE, PROOF, DETAILS, REVIEW, SHARE,
    QR, BACKUP, TRACE
}
enum class Task { SUBMIT, POLL, REVIEW, LINK }
enum class LinkUse { SEND, COPY, QR }
sealed interface Effect {
    data object AppSettings : Effect
    data object Import : Effect
    data class Save(val file: Attachment) : Effect
    data class ShareFile(val file: File) : Effect
    data class ShareText(val value: String) : Effect
    data class Copy(val value: String, val message: String) : Effect
}
data class Alert(
    val title: String, val message: String, val action: String = "好",
    val destructive: Boolean = false, val alternate: String? = null,
    val other: (() -> Unit)? = null, val accept: (() -> Unit)? = null
)

// Instrumentation can supply a completely local service for synthetic tests.
interface TransportProvider { val transport: Transport }

class ShiyinModel(app: Application) : AndroidViewModel(app) {
    private val io = Dispatchers.IO.limitedParallelism(1)
    private val storage = DeviceStore(app)
    private val vault = Vault(storage)
    private val transport = (app as? TransportProvider)?.transport ?: HttpsTransport()
    private val proofs = ProofClient(transport)
    private val reviewClient = ReviewClient(transport)
    private val publication = Publication(transport)
    val effects = Channel<Effect>(Channel.BUFFERED)
    var awaitingSave: Attachment? = null
        private set
    var ready by mutableStateOf(false)
        private set
    var loading by mutableStateOf(false)
        private set
    var directory by mutableStateOf(Directory())
        private set
    var draft by mutableStateOf(Draft())
        private set
    var records by mutableStateOf<List<Record>>(emptyList())
        private set
    var tab by mutableStateOf(Tab.WRITE)
        private set
    var search by mutableStateOf("")
    var panels by mutableStateOf<List<Panel>>(emptyList())
        private set
    val panel get() = panels.lastOrNull()
    var keyId by mutableStateOf<String?>(null)
        private set
    var confirmation by mutableStateOf<Confirmation?>(null)
        private set
    var alert by mutableStateOf<Alert?>(null)
    var notice by mutableStateOf("")
    var working by mutableStateOf(false)
        private set
    var origin by mutableStateOf(Origin.BOOK)
        private set
    var selected by mutableStateOf<String?>(null)
        private set
    private var external by mutableStateOf<Record?>(null)
    val current get() = external ?: records.firstOrNull { it.id == selected }
    val owns get() = current?.let { origin == Origin.BOOK && directory.profile(it.vow.key) != null } == true
    var preview by mutableStateOf(false)
    var justSigned by mutableStateOf(false)
        private set
    var playedSeal = false
    var claimed by mutableStateOf(false)
        private set
    var link by mutableStateOf("")
        private set
    val tasks = mutableStateMapOf<String, Task>()
    val reports = mutableStateMapOf<String, Report>()
    val busy get() = tasks.containsKey(selected)
    private var draftJob: Job? = null
    private var polling: Job? = null
    private var foreground = false
    private val checked = mutableMapOf<String, Long>()
    private var launchFile: Uri? = null

    init { load() }

    fun load() {
        if (loading) return
        loading = true
        viewModelScope.launch {
            try {
                val state = withContext(io) { vault.load() }
                draft = state.draft
                directory = state.directory
                records = state.records
                ready = true
                if (state.damaged > 0) problem("部分记录无法读取", "${state.damaged} 份记录未通过核对，已保留原文件。")
                launchFile?.let { launchFile = null; importFile(it) }
                schedule()
            } catch (e: Exception) {
                problem("暂时无法读取本机资料", e.userMessage("请解锁设备后重试。请勿清除应用数据或卸载。"))
            } finally { loading = false }
        }
    }

    fun problem(title: String, detail: String) { alert = Alert(title, detail) }
    fun select(tab: Tab) { this.tab = tab; notice = "" }
    fun push(p: Panel) { panels += p; notice = "" }
    private fun dismiss() { panels = emptyList(); notice = ""; confirmation = null }

    fun back() {
        if (working || tasks[selected] == Task.LINK) return
        when {
            alert != null -> alert = null
            panels.isNotEmpty() -> {
                if (panel == Panel.CONFIRM) confirmation = null
                panels = panels.dropLast(1)
                notice = ""
            }
            preview -> preview = false
            selected != null -> {
                if (justSigned) { tab = Tab.BOOK; search = "" }
                justSigned = false
                selected = null
                external = null
                claimed = false
                origin = Origin.BOOK
                notice = ""
            }
            tab != Tab.WRITE -> select(Tab.WRITE)
        }
    }

    fun edit(value: Draft) {
        // Some keyboards send a final edit while the old field loses focus.
        // Once the review is shown the draft is frozen until the user returns.
        if (!ready || working || selected != null || panel == Panel.CONFIRM || draft == value) return
        draft = value
        flush(delayMs = 250)
    }

    fun flush(delayMs: Long = 0) {
        if (!ready || working && panel == Panel.CONFIRM) return
        draftJob?.cancel()
        val snapshot = draft
        draftJob = viewModelScope.launch {
            delay(delayMs)
            try { withContext(io) { vault.draft(snapshot) } }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { problem("草稿暂未保存", STORAGE_ERROR) }
        }
    }

    private fun action(title: String, block: suspend () -> Unit) {
        if (working) return
        working = true
        viewModelScope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { problem(title, e.userMessage(STORAGE_ERROR)) }
            finally { working = false }
        }
    }

    fun reviewDraft() {
        if (working || panel != null) return
        try {
            draft.prepared()
            confirmation = Confirmation(draft, directory.plan(draft))
            flush()
            push(Panel.CONFIRM)
        } catch (e: Exception) { problem("请检查誓言", e.userMessage()) }
    }

    fun seal() {
        val plan = confirmation ?: return
        if (panel != Panel.CONFIRM) return
        action("签署未完成") {
            ensure(plan.draft == draft && plan.profile == directory.plan(draft), "草稿或密钥有变化，请返回确认。")
            draftJob?.join()
            val (item, keys) = withContext(io) {
                vault.seal(plan) to vault.directory()
            }
            draft = Draft()
            directory = keys
            updateBook(item)
            dismiss()
            show(item, Origin.BOOK)
            justSigned = true
            submit()
        }
    }

    fun keyDetails(profile: Profile) { keyId = profile.key; push(Panel.KEY_DETAIL) }
    fun nameKey(profile: Profile? = null) { keyId = profile?.key; push(Panel.NAME_KEY) }
    fun choose(profile: Profile) { edit(draft.copy(selected = profile.key)); dismiss() }

    fun saveName(name: String) {
        val key = keyId
        val choose = Panel.PICK_KEY in panels
        action("未能保存密钥") {
            val value = if (key == null && name.cleaned.isEmpty()) directory.suggestion else name
            val (new, dir) = withContext(io) {
                val profile = if (key == null) vault.createKey(value) else {
                    vault.rename(key, value)
                    null
                }
                profile to vault.directory()
            }
            directory = dir
            if (new == null) {
                panels = panels.dropLast(1)
                notice = "名称已修改，原来的签名仍然有效。"
            } else {
                if (choose) {
                    draft = draft.copy(selected = new.key)
                    flush()
                }
                dismiss()
                if (!choose) notice = "已创建「${new.name}」。"
            }
        }
    }


    fun setDefault(profile: Profile) = action("未能更换默认密钥") {
        directory = withContext(io) { vault.setDefault(profile.key); vault.directory() }
        notice = if (draft.selected == null) "已设为默认，写誓言时仍可切换。" else "已设为默认。这份草稿仍用你选的密钥。"
    }
    fun testKey(profile: Profile) = action("密钥核对未通过") {
        withContext(io) { Signatures.test(vault.signer(profile.key), profile.key) }
        notice = "公钥与本机私钥配对成功。"
    }
    fun copy(value: String, message: String = "已复制") { effects.trySend(Effect.Copy(value, message)) }

    private fun updateBook(item: Record) {
        records = (listOf(item) + records.filterNot { it.id == item.id }).sortedByDescending { it.vow.created }
    }
    private fun show(record: Record, source: Origin) {
        dismiss()
        origin = source
        selected = record.id
        external = if (source == Origin.BOOK) null else record
        claimed = false
        justSigned = false
        playedSeal = false
        preview = false
        link = ""
    }

    fun open(record: Record) {
        show(record, Origin.BOOK)
        if (eligible(record)) poll(record)
    }
    fun example() = action("未能打开示例凭证") {
        val entry = withContext(io) { Letter.read(getApplication<Application>().assets.open("sample.json").use { it.readBytes() }) }
        show(Record(entry), Origin.EXAMPLE)
    }

    fun importFile(uri: Uri) {
        if (!ready) { launchFile = uri; return }
        if (working || panel == Panel.CONFIRM || busy) {
            problem("暂时无法打开文件", "请先完成当前操作，再从誓言簿导入凭证。")
            return
        }
        action("未能导入凭证") {
            val imported = withContext(io) {
                try {
                    ensure(uri.scheme == "content")
                    val resolver = getApplication<Application>().contentResolver
                    val data = resolver.openInputStream(uri)?.use { it.bounded(Letter.MAX_SIZE) } ?: throw Issue(INVALID)
                    Letter.inspect(data)
                } catch (e: Exception) { throw Issue(e.userMessage()) }
            }
            val entry = imported.entry
            tab = Tab.BOOK
            val local = records.find { it.id == entry.id }
            show(Record(entry, History(conflict = local?.history?.conflict == true)), Origin.IMPORT)
            preview = imported.html && entry.complete
        }
    }

    fun keep() {
        val item = external ?: return
        if (busy) return
        action("未能收进誓言簿") {
            val result = withContext(io) { vault.keep(item) }
            updateBook(result)
            show(result, Origin.BOOK)
            tab = Tab.BOOK
            search = ""
            notice = "已收进誓言簿。"
        }
    }

    fun claim() {
        val vow = current?.vow ?: return
        action("认领未通过") {
            withContext(io) { SignerCheck.claim(vow, vault.signer(vow.key)) }
            claimed = true
        }
    }
    fun answer(request: String, result: (String) -> Unit) {
        val v = current?.vow ?: return
        alert = Alert("用这台设备签名回应？", "只用于核对「${v.displayBy}」签署的这份誓言。不会修改原件或发起交易。",
            action = "确认签名", accept = {
                action("未能生成回应码") {
                    result(withContext(io) { SignerCheck.answer(v, request, vault.signer(v.key)) })
                }
            })
    }
    fun shareText(text: String) { effects.trySend(Effect.ShareText(text)) }

    fun onForeground(active: Boolean) {
        foreground = active
        if (!active) flush()
        schedule()
    }

    private fun eligible(item: Record): Boolean {
        val last = checked[item.id]
        return item.evidence && !item.entry.complete && !item.history.conflict && !tasks.containsKey(item.id) &&
            (last == null || SystemClock.elapsedRealtime() - last >= 90_000)
    }

    private fun schedule() {
        polling?.cancel()
        if (!foreground || !ready) return
        polling = viewModelScope.launch {
            while (isActive) {
                if (tasks.isEmpty() && !working && origin == Origin.BOOK && awaitingSave == null) {
                    val candidates = if (selected == null) records else listOfNotNull(current)
                    candidates.firstOrNull(::eligible)?.let { poll(it) }
                }
                delay(5000)
            }
        }
    }

    private fun job(record: Record, type: Task, work: suspend () -> Unit) {
        if (record.id in tasks) return
        tasks[record.id] = type
        viewModelScope.launch {
            try { work() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (selected == record.id) problem("操作未完成", e.userMessage(STORAGE_ERROR))
            } finally { tasks.remove(record.id); reports.remove(record.id) }
        }
    }
    private suspend fun replace(old: Record, updated: Record) {
        val persisted = withContext(io) { vault.replace(old, updated) }
        updateBook(persisted)
    }

    fun submit() {
        val item = current ?: return
        if (!owns || item.evidence) return
        job(item, Task.SUBMIT) {
            val key = withContext(io) { vault.signer(item.vow.key).also { Signatures.test(it, item.vow.key) } }
            val started = item.copy(history = item.history.copy(attempts = item.history.attempts + 1))
            replace(item, started)
            val stamp = try { proofs.submit(item.entry, item.history.attempts) }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { return@job }
            val at = Instant.now()
            val entry = withContext(io) {
                val data = item.entry.backup.copy(stamps = listOf(stamp))
                val signed = runCatching { data.markReceived(item.vow, key, at) }.getOrDefault(data)
                Entry.read(signed)
            }
            val stamped = started.copy(entry = entry)
            replace(started, stamped)
            if (foreground) {
                tasks[item.id] = Task.POLL
                updateProgress(stamped, persisted = true)
            }
        }
    }

    fun poll(item: Record? = current) {
        if (item == null || !item.evidence || item.entry.complete || working) return
        val saved = origin == Origin.BOOK
        job(item, Task.POLL) { updateProgress(item, saved) }
    }

    private suspend fun updateProgress(item: Record, persisted: Boolean) {
        checked[item.id] = SystemClock.elapsedRealtime()
        val updated = try {
            item.updated(withContext(Dispatchers.Default) { proofs.poll(item.entry) })
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            item.copy(history = item.history.copy(lastQuery = System.currentTimeMillis(),
                unavailable = true, conflict = item.history.conflict || (e as? Issue)?.conflict == true))
        }
        if (persisted) replace(item, updated)
        else if (external === item) external = updated
    }

    fun review() {
        val item = current ?: return
        if (!item.entry.complete || working || awaitingSave != null) return
        val saved = origin == Origin.BOOK
        job(item, Task.REVIEW) {
            val report = reviewClient.review(item.entry) { reports[item.id] = it }
            val updated = item.copy(history = item.history.reviewed(item.entry, report))
            if (saved) replace(item, updated) else {
                if (external === item) external = updated
                val local = records.find { it.id == item.id && it.entry.chain == item.entry.chain }
                if (local != null) replace(local, local.copy(history = local.history.reviewed(local.entry, report)))
            }
        }
    }


    fun publish(use: LinkUse) {
        val item = current ?: return
        if (!owns || !item.publishable || busy || working) return
        job(item, Task.LINK) {
            val (key, grant) = withContext(io) {
                val signer = vault.signer(item.vow.key)
                signer to (item.history.grant ?: Grant.create(item.entry, signer))
            }
            // Persist authorization before any POST. If acknowledgement is
            // lost, a retry reuses the same token and revocation still works.
            val reserved = item.copy(history = item.history.copy(grant = grant))
            if (item.history.grant == null) replace(item, reserved)
            try {
                publication.post(item.entry, grant, key, stop = false)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                problem("分享未完成", e.userMessage("暂时无法生成进度链接，请联网后重试。原件仍保存在本机。"))
                return@job
            }
            replace(reserved, reserved.copy(history = reserved.history.copy(grant = grant.copy(confirmed = true))))
            if (selected != item.id || panel != Panel.SHARE) return@job
            link = grant.url
            when (use) {
                LinkUse.COPY -> copy(link, "链接已复制。")
                LinkUse.SEND -> shareText(link)
                LinkUse.QR -> push(Panel.QR)
            }
        }
    }

    fun confirmRevoke() {
        val item = current ?: return
        alert = Alert("停用进度链接？", "原链接和二维码将失效。已保存的内容、凭证文件和比特币记录不受影响。再次分享会生成新链接。",
            "停用链接", destructive = true, accept = { revoke(item, false) })
    }
    private fun revoke(item: Record, remove: Boolean) {
        val grant = item.history.grant ?: return
        if (busy || !owns || working) return
        job(item, Task.LINK) {
            try {
                val signer = withContext(io) { vault.signer(item.vow.key) }
                publication.post(item.entry, grant, signer, stop = true)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                problem("还未确认链接已停用", e.userMessage("请联网后再次停用，再移除本机原件。"))
                return@job
            }
            val cleared = item.copy(history = item.history.copy(grant = null))
            replace(item, cleared)
            link = ""
            if (remove) erase(cleared) else notice = "已停用原链接和二维码。"
        }
    }

    fun confirmRemove() {
        val item = current ?: return
        if (origin != Origin.BOOK || busy || working) return
        val managed = item.history.grant != null && owns
        val information = if (managed) "移除后本机会失去管理进度链接的能力。建议同时停用链接，已保存的副本仍会保留。"
            else "移除后，无法从比特币找回原文。请先确认这份誓言已另行保存。"
        val removeOnly: () -> Unit = {
            if (!busy) action("未能移除誓言") { erase(item) }
        }
        alert = Alert("从本机移除这份誓言？", information,
            if (managed) "移除并停用链接" else "仅从本机移除", destructive = true,
            alternate = if (managed) "移除但保留链接" else null, other = removeOnly,
            accept = if (managed) ({ revoke(item, true) }) else removeOnly)
    }
    private suspend fun erase(item: Record) {
        withContext(io) { vault.remove(item) }
        records = records.filterNot { it.id == item.id }
        selected = null
        justSigned = false
        tab = Tab.BOOK
        search = ""
        dismiss()
    }

    fun export(format: Format, send: Boolean = false) {
        val item = current ?: return
        if (!owns || busy || !item.ready || awaitingSave != null || working) return
        action("未能准备文件") {
            val file = withContext(io) {
                Attachment.encode(vault.forExport(item.id), format) { asset("LetterKit.html") }
            }
            if (panel == Panel.BACKUP) dismiss()
            if (send) {
                ensure(format == Format.HTML)
                val shared = withContext(io) {
                    val root = getApplication<Application>().cacheDir.resolve("certificates")
                    val dir = root.resolve(randomBytes(16).hex)
                    ensure(dir.mkdirs(), STORAGE_ERROR)
                    dir.resolve(file.name).also { it.writeBytes(file.bytes) }
                }
                effects.send(Effect.ShareFile(shared))
            } else {
                awaitingSave = file
                effects.send(Effect.Save(file))
            }
        }
    }

    fun saveResult(uri: Uri?) {
        val file = awaitingSave ?: return
        awaitingSave = null
        if (uri == null) return
        action("保存未完成") {
            val item = records.firstOrNull { it.id == file.id }
            ensure(uri.scheme == "content" && item?.ready == true && file.id !in tasks, "状态已变化，请重新打开原件。")
            withContext(io) { file.write(getApplication<Application>().contentResolver, uri) }
            if (file.format == Format.HTML && item != null) {
                replace(item, item.copy(history = item.history.copy(savedAt = System.currentTimeMillis())))
            } else notice = "文件已保存。"
        }
    }
    fun asset(file: String): String = getApplication<Application>().assets.open(file).bufferedReader().use { it.readText() }

    fun traceFeed(item: Record): TraceFeed? {
        val obs = item.history.observation ?: return null
        return if (obs.batch && obs.confirmations > 0 && item.entry.proof == null && !item.history.conflict)
            TraceFeed(transport, obs) else null
    }

    override fun onCleared() {
        storage.close()
        effects.close()
    }
}
