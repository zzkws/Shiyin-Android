package app.shiyin.vow.data

import app.shiyin.vow.core.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

/** Calls are confined to the application's serial storage dispatcher. */
interface Store {
    fun get(name: String): ByteArray?
    fun put(name: String, bytes: ByteArray)
    fun delete(name: String)
    fun list(prefix: String): List<String>
    fun <T> transaction(action: () -> T): T
}

@Serializable
data class Directory(val profiles: List<Profile> = emptyList(), val preferred: String? = null) {
    fun profile(key: String?) = profiles.find { it.key == key }
    fun plan(draft: Draft): Profile? {
        val key = draft.selected ?: preferred
        if (key == null && profiles.isEmpty()) return null
        return profile(key) ?: throw Issue("找不到选中的签名密钥，请重新选择。")
    }
    val suggestion: String get() {
        if (profiles.isEmpty()) return FIRST_KEY
        var n = profiles.size + 1
        while (profiles.any { it.name == "密钥 $n" }) n++
        return "密钥 $n"
    }
}

@Serializable
data class History(
    val attempts: Int = 0, val checkedAt: Long? = null, val lastQuery: Long? = null,
    val savedAt: Long? = null, val conflict: Boolean = false, val unavailable: Boolean = false,
    val review: Report? = null, val grant: Grant? = null, val observation: Observation? = null
) {
    fun reviewed(entry: Entry, result: Report): History {
        ensure(entry.complete && result.height == entry.chain.last().height && result.expected == entry.chain.last().id)
        return copy(review = result, lastQuery = result.at,
            conflict = result.conflicts > 0 || (conflict && !result.passed),
            checkedAt = checkedAt ?: result.at.takeIf { result.passed })
    }
}

data class Record(val entry: Entry, val history: History = History()) {
    val id get() = entry.id
    val vow get() = entry.vow
    val evidence get() = entry.backup.hasEvidence
    val publishable get() = evidence && !history.conflict && vow.by.isNotEmpty() && vow.mode == "link"
    val ready get() = entry.complete && !history.conflict && history.checkedAt != null
    fun updated(result: Update, at: Long = System.currentTimeMillis()): Record {
        ensure(entry.backup.doc == result.entry.backup.doc)
        return Record(result.entry, history.copy(lastQuery = at,
            observation = result.observation, unavailable = result.unavailable,
            conflict = history.conflict && !result.verified,
            checkedAt = history.checkedAt ?: at.takeIf { result.verified }))
    }
}

data class Library(val draft: Draft, val directory: Directory, val records: List<Record>, val damaged: Int)
data class Confirmation(val draft: Draft, val profile: Profile?)

private const val DIRECTORY = "directory"
private const val DRAFT = "draft"
private const val RECORD = "record:"
private const val SECRET = "secret:"

@Serializable
private data class Stored(val backup: Backup, val history: History) {
    fun record(id: String): Record {
        val e = Entry.read(backup)
        ensure(e.id == id)
        history.grant?.verify(e.vow)
        return Record(e, history)
    }
}

class Vault(private val store: Store) {
    private inline fun <reified T> read(name: String): T? =
        store.get(name)?.let { json.decodeFromString<T>(it.decodeStrict()) }
    private inline fun <reified T> write(name: String, value: T) =
        store.put(name, json.encodeToString(value).utf8)

    fun directory() = read<Directory>(DIRECTORY) ?: Directory().also {
        ensure(store.list(SECRET).isEmpty(), "签名密钥目录无法读取。原来的密钥仍在本机，请勿卸载。")
    }

    fun load(): Library {
        var damaged = 0
        val records = store.list(RECORD).mapNotNull { name ->
            try { record(name.removePrefix(RECORD)) }
            catch (_: Exception) { damaged++; null }
        }.sortedByDescending { it.vow.created }
        return Library(read<Draft>(DRAFT) ?: Draft(), directory(), records, damaged)
    }

    fun draft(value: Draft) {
        ensure(value.text.length <= 8000 && value.by.length <= 4096 && value.title.length <= 4096)
        write(DRAFT, value)
    }

    private fun insertKey(dir: Directory, name: String): Profile {
        val validName = profileName(name, dir.profiles)
        val seed = randomBytes(32)
        try {
            val profile = Profile(Signatures.publicKey(seed), validName)
            ensure(dir.profile(profile.key) == null)
            store.put(SECRET + profile.key, seed)
            write(DIRECTORY, Directory(dir.profiles + profile, dir.preferred ?: profile.key))
            Signatures.test(signer(profile.key), profile.key)
            return profile
        } finally { seed.fill(0) }
    }

    fun createKey(name: String) = store.transaction { insertKey(directory(), name) }

    fun rename(key: String, name: String) = store.transaction {
        val dir = directory()
        ensure(dir.profile(key) != null, NO_KEY)
        val valid = profileName(name, dir.profiles, key)
        write(DIRECTORY, dir.copy(profiles = dir.profiles.map { if (it.key == key) it.copy(name = valid) else it }))
    }

    fun setDefault(key: String) = store.transaction {
        val dir = directory()
        Signatures.test(signer(key), key)
        write(DIRECTORY, dir.copy(preferred = key))
    }

    // There is no private-key export or UI-accessible private-key field.
    fun signer(id: String): Signer {
        ensure(directory().profile(id) != null, NO_KEY)
        return object : Signer {
            override val key = id
            override fun sign(message: ByteArray): String {
                val seed = store.get(SECRET + key) ?: throw Issue(NO_KEY)
                try {
                    ensure(Signatures.publicKey(seed) == key, NO_KEY)
                    return Signatures.sign(seed, message)
                } finally { seed.fill(0) }
            }
        }
    }

    fun record(id: String): Record? = read<Stored>(RECORD + id)?.record(id)

    private fun persist(r: Record) {
        write(RECORD + r.id, Stored(r.entry.backup, r.history))
    }

    // The first key, immutable original and draft removal commit together.
    // Nothing is submitted until this transaction returns successfully.
    fun seal(input: Confirmation): Record = store.transaction {
        input.draft.prepared()
        val dir = directory()
        ensure((read<Draft>(DRAFT) ?: Draft()) == input.draft && dir.plan(input.draft) == input.profile,
            "草稿或密钥有变化，请返回确认。")
        val key = input.profile ?: insertKey(dir, FIRST_KEY)
        val vow = Vow.sign(input.draft, signer(key.key))
        ensure(record(vow.id) == null)
        val result = Record(Entry.read(Backup(vow)))
        persist(result)
        store.delete(DRAFT)
        result
    }

    // A delayed job cannot replace a later review, re-create an erased record
    // or accidentally overwrite an outstanding revocation grant.
    fun replace(old: Record, next: Record): Record = store.transaction {
        val current = record(old.id)
        ensure(current?.entry?.backup == old.entry.backup && current.history == old.history &&
            old.vow.doc == next.vow.doc, "这份记录已更新，请在誓言簿中重新打开。")
        persist(next)
        next
    }

    fun keep(incoming: Record): Record = store.transaction {
        val previous = record(incoming.id)
        val merged = previous?.entry?.merged(incoming.entry) ?: incoming.entry
        var history = previous?.history ?: History()
        if (previous != null && previous.entry !== merged) {
            history = history.copy(observation = null, checkedAt = null, review = null, lastQuery = null, unavailable = false)
        }
        val report = incoming.history.review
        if (report != null && merged.complete && report.expected == merged.chain.last().id) {
            history = history.reviewed(merged, report)
        }
        val result = Record(merged, history)
        persist(result)
        result
    }

    fun remove(r: Record) = store.transaction {
        val current = record(r.id)
        ensure(current?.history == r.history && current.entry.backup == r.entry.backup, "记录已更新，请重新确认移除。")
        store.delete(RECORD + r.id)
    }

    fun forExport(id: String): Entry {
        val r = record(id) ?: throw Issue("本机没有这份原件。")
        ensure(r.ready, "请先完成主网核验和六次确认。")
        SignerCheck.claim(r.vow, signer(r.vow.key))
        return r.entry
    }
}

