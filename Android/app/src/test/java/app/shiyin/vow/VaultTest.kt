package app.shiyin.vow

import app.shiyin.vow.core.*
import app.shiyin.vow.data.*
import app.shiyin.vow.data.Record
import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

private class Memory : Store {
    val rows = mutableMapOf<String, ByteArray>()
    var failAt: String? = null
    override fun get(name: String) = rows[name]?.copyOf()
    override fun put(name: String, bytes: ByteArray) {
        if (failAt?.let(name::startsWith) == true) throw IOException("Simulated full disk")
        rows[name] = bytes.copyOf()
    }
    override fun delete(name: String) { rows.remove(name) }
    override fun list(prefix: String) = rows.keys.filter { it.startsWith(prefix) }
    override fun <T> transaction(action: () -> T): T {
        val snap = rows.toMap()
        return try { action() } catch (e: Exception) {
            rows.clear()
            rows.putAll(snap)
            throw e
        }
    }
}

class VaultTest {
    private val memory = Memory()
    private val vault = Vault(memory)
    private val draft = Draft("春日之约", "我愿每年春天种一棵树。", "印章测试")

    private fun sealed(): Record {
        vault.draft(draft)
        return vault.seal(Confirmation(draft, vault.directory().plan(draft)))
    }
    private fun report(e: Entry, disagree: Boolean): Report {
        val h = e.chain.last()
        return Report(h.height, h.id, Source.entries.mapIndexed { i, source ->
            if (disagree && i == 4) Reply(source.host, "mismatch", "0".repeat(64))
            else Reply(source.host, "match", h.id)
        }, 18_000L)
    }

    @Test fun firstKeyAndRecordAreAtomic() {
        for (point in listOf("secret:", "directory", "record:")) {
            memory.failAt = point
            rejects { sealed() }
            assertEquals(draft, vault.load().draft)
            assertEquals(listOf("draft"), memory.rows.keys.toList())
            assertTrue(vault.load().records.isEmpty())
        }
        memory.failAt = null
        val signed = sealed()
        assertEquals(draft.title, signed.vow.title)
        val reopened = Vault(memory).load()
        assertEquals(Draft(), reopened.draft)
        assertEquals(signed.vow.key, reopened.directory.preferred)
        assertEquals(signed.vow.doc, reopened.records.single().vow.doc)
        assertEquals(FIRST_KEY, reopened.directory.profiles.single().name)
        SignerCheck.claim(signed.vow, Vault(memory).signer(signed.vow.key))
        rejects { vault.seal(Confirmation(draft, null)) }
        assertEquals(1, vault.load().records.size)
    }

    @Test fun refuseStaleDraftChangedSelectionOrMissingPrivateKey() {
        vault.draft(draft)
        val plan = Confirmation(draft, null)
        val key = vault.createKey("生活")
        rejects { vault.seal(plan) }
        val current = Confirmation(draft, key)
        vault.draft(draft.copy(title = DEFAULT_TITLE))
        rejects { vault.seal(current) }
        vault.draft(draft)
        val second = vault.createKey("备用")
        vault.setDefault(second.key)
        rejects { vault.seal(current) }
        val fixed = draft.copy(selected = key.key)
        vault.draft(fixed)
        val signed = vault.seal(Confirmation(fixed, key))
        vault.rename(key.key, "日常")
        assertEquals(key.key, signed.vow.key)
        assertEquals(second.key, vault.directory().preferred)
        rejects { vault.rename(key.key, " 备用 ") }
        assertFalse(signed.vow.doc.decode64().decodeStrict().contains("日常"))
        val secret = "secret:" + key.key
        memory.put(secret, randomBytes(32))
        rejects { SignerCheck.claim(signed.vow, vault.signer(key.key)) }
        memory.delete(secret)
        rejects { vault.setDefault(key.key) }
        assertEquals(second.key, vault.directory().preferred)
        assertEquals(signed.id, vault.load().records.single().id)
    }

    @Test fun incomingRecordsCannotImportOwnerStateOrOverrideConflict() {
        val e = Letter.read(titledHtml().readBytes())
        val imported = vault.keep(Record(e, History(checkedAt = 8, savedAt = 50, grant = Grant("invalid"))))
        assertFalse(imported.ready)
        assertEquals(History(), imported.history)
        assertTrue(vault.directory().profiles.isEmpty())
        val checked = imported.copy(history = imported.history.reviewed(e, report(e, false)))
        vault.replace(imported, checked)
        assertTrue(checked.ready)
        rejects { vault.forExport(e.id) }
        val conflict = checked.copy(history = checked.history.reviewed(e, report(e, true)))
        vault.replace(checked, conflict)
        assertFalse(conflict.publishable)
        assertFalse(conflict.ready)
        val again = vault.keep(Record(Entry.read(Backup(e.vow))))
        assertEquals(e.backup, again.entry.backup)
        assertEquals(conflict.history, again.history)
        assertFalse(again.ready)
        assertFalse(again.publishable)
        assertEquals(1, vault.load().records.size)
    }

    @Test fun stalePollCannotEraseGrantOrRestoreRemovedRecord() {
        val initial = sealed()
        val withStamp = initial.copy(entry = Entry.read(initial.entry.backup.copy(stamps = sample().backup.stamps)))
        vault.replace(initial, withStamp)
        val grant = Grant.create(withStamp.entry, vault.signer(withStamp.vow.key))
        val reserved = withStamp.copy(history = withStamp.history.copy(grant = grant))
        vault.replace(withStamp, reserved)
        rejects { vault.replace(withStamp, initial) }
        rejects { vault.remove(withStamp) }
        val merged = vault.keep(initial)
        assertEquals(grant, merged.history.grant)
        val file = Letter.backup(merged.entry).decodeStrict()
        assertFalse(file.contains(grant.token))
        assertFalse(file.contains(grant.code))
        assertFalse(file.contains(FIRST_KEY))
        assertFalse(file.contains(memory.get("secret:" + initial.vow.key)!!.base64))
        vault.remove(reserved)
        rejects { vault.replace(reserved, withStamp) }
        assertTrue(vault.load().records.isEmpty())
        assertNotNull(vault.directory().profile(initial.vow.key))
    }

    @Test fun corruptRecordIsQuarantinedAndMissingDirectoryIsNeverReplaced() {
        val first = sealed()
        val second = sealed()
        val name = "record:" + first.id
        memory.put(name, "invalid".utf8)
        val library = vault.load()
        assertEquals(1, library.damaged)
        assertEquals(second.id, library.records.single().id)
        assertEquals("invalid", memory.get(name)?.decodeStrict())
        memory.delete("directory")
        rejects { vault.directory() }
        rejects { vault.createKey(FIRST_KEY) }
        assertEquals(1, memory.list("secret:").size)
    }
}
