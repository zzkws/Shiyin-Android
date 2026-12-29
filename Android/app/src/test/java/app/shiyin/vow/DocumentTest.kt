package app.shiyin.vow

import app.shiyin.vow.core.*
import java.io.File
import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

val root = File(requireNotNull(System.getProperty("rootDirectory")))
fun sample() = Letter.read(root.resolve("iOS/Shiyin/Resources/sample.json").readBytes())
fun template() = root.resolve("iOS/Shiyin/Resources/LetterKit.html").readText()
fun titledHtml() = root.resolve("示例凭证/2.1实测").listFiles()!!.single { it.extension == "html" }
fun rejects(block: () -> Unit) { assertThrows(Exception::class.java) { block() } }

// Ephemeral keys exist only inside the test process.
class TestSigner : Signer {
    private val seed = randomBytes(32)
    override val key = Signatures.publicKey(seed)
    override fun sign(message: ByteArray) = Signatures.sign(seed, message)
}
fun sign(signer: Signer = TestSigner()) = Vow.sign(
    Draft("  春日之约  ", "  我愿每年春天种一棵树。\r\n<春天>&🌱  ", " 印章测试 "), signer
)

class DocumentTest {
    @Test fun limitsAreByUnicodeScalarAndAppliedBeforeSigning() {
        val draft = Draft(" \u200b", "🌱".repeat(240), "甲".repeat(20))
        assertEquals("我的誓言", draft.prepared().title)
        assertEquals(32, draft.copy(title = "春".repeat(32)).prepared().title.scalars)
        rejects { draft.copy(title = "a".repeat(33)).prepared() }
        rejects { draft.copy(text = draft.text + "树").prepared() }
        rejects { draft.copy(by = draft.by + "甲").prepared() }
        rejects { draft.copy(text = "\u200b").prepared() }
        rejects { draft.copy(by = " \n").prepared() }
        rejects { draft.copy(title = "两\n行").prepared() }
        rejects { draft.copy(text = "abc\u202e").prepared() }
        rejects { draft.copy(by = "\ud800").prepared() }
        rejects { profileName("ａｂＣ", listOf(Profile("test", "ABC"))) }
    }

    @Test fun signAndDetectEdits() {
        val signer = TestSigner()
        val v = sign(signer)
        assertEquals("春日之约", v.title)
        assertEquals("我愿每年春天种一棵树。\n<春天>&🌱", v.text)
        assertEquals("印章测试", v.by)
        assertTrue(v.matches(signer.key))
        assertTrue(v.matches(v.fingerprint.uppercase()))
        assertFalse(v.matches(v.fingerprint.take(8)))
        val doc = v.doc.decode64().decodeStrict()
        for (value in listOf("春日之约", v.text, v.by, v.nonce, v.key, "Mode: link", v.signature)) {
            rejects { Vow.parse(doc.replace(value, "改动").utf8.base64) }
        }
        rejects { Vow.parse(v.doc + "=") }
        rejects { Vow.sign(Draft("x", "x", "x", TestSigner().key), signer) }
        assertNotEquals(v.id, sign(signer).id)
        assertEquals(v.doc, Letter.read(v.doc.decode64()).backup.doc)
    }

    @Test fun receiptTimeIsSeparateAndBoundToDocument() {
        val signer = TestSigner()
        val vow = sign(signer)
        val stamp = sample().backup.stamps.first()
        val signed = Backup(vow).copy(stamps = listOf(stamp)).markReceived(vow, signer, Instant.ofEpochSecond(1800000000))
        val entry = Entry.read(signed)
        assertFalse(entry.complete)
        assertEquals(1800000000, entry.received!!.epochSecond)
        rejects { Entry.read(signed.copy(receiptNote = signed.receiptNote!!.replace("1800", "1801"))) }
        rejects { Entry.read(signed.copy(doc = sign(signer).doc)) }
        rejects { Entry.read(signed.copy(stamps = emptyList())) }
        rejects { Letter.render(template(), entry) }
        rejects { Entry.read(signed.copy(stamps = listOf("ab"))) }
    }

    @Test fun answersAreSingleUseBoundToAnOriginalAndExpire() {
        val signer = TestSigner()
        val v = sign(signer)
        var now = 1000L
        var uptime = 1000L
        val a = SignerCheck(v, { now }, { uptime })
        val reply = SignerCheck.answer(v, a.request, signer)
        rejects { SignerCheck.answer(sign(signer), a.request, signer) }
        rejects { SignerCheck.answer(v, a.request, TestSigner()) }
        rejects { SignerCheck(v).check(reply) }
        a.check(reply)
        rejects { a.check(reply) }
        val b = SignerCheck(v, { now }, { uptime })
        uptime += 300000
        assertFalse(b.active)
        val c = SignerCheck(v, { now }, { uptime })
        now--
        assertFalse(c.active)
        SignerCheck.claim(v, signer)
    }

    @Test fun importsV1V2AndRoundTripsWithoutChangingSignedBytes() {
        val files = root.resolve("示例凭证").walkTopDown().filter {
            it.isFile && it.extension == "html" && it.name.startsWith("誓言印章-")
        }.toList()
        assertTrue(files.size >= 4)
        var legacy = false
        var titled = false
        for (file in files) {
            val e = Letter.read(file.readBytes())
            if (e.vow.title == null) legacy = true else titled = true
            val portable = Letter.backup(e)
            assertEquals(e.backup, Letter.read(portable).backup)
            if (e.complete) {
                val html = Letter.render(template(), e)
                assertEquals(e.backup, Letter.read(html.utf8).backup)
            }
        }
        assertTrue(legacy && titled)
        val sample = sample()
        assertNull(sample.vow.title)
        assertTrue(sample.complete)
        val e = Letter.read(titledHtml().readBytes())
        assertEquals("春日之约", e.vow.title)
        assertEquals((981536..981541).toList(), e.chain.map { it.height })
        assertArrayEquals(titledHtml().resolveSibling("sample.txt").readBytes(), e.backup.doc.decode64())
        assertArrayEquals(titledHtml().resolveSibling("sample.txt.ots").readBytes(), e.detached())
        assertEquals(titledHtml().name, Letter.fileBase(e.vow) + ".html")
        assertEquals(e.backup, e.merged(Entry.read(Backup(e.vow))).backup)
        val out = File("build/interop").apply { mkdirs() }
        val rebuilt = Attachment.encode(e, Format.HTML, ::template)
        assertArrayEquals(titledHtml().readBytes(), rebuilt.bytes)
        assertEquals(titledHtml().name, rebuilt.name)
        out.resolve("android.html").writeBytes(rebuilt.bytes)
        out.resolve("android.json").writeBytes(Letter.backup(Entry.read(Backup(sign()))))
    }

    @Test fun fourAttachmentsCarryOnlyTheOriginalAndItsProof() {
        val e = Letter.read(titledHtml().readBytes())
        val pending = Entry.read(e.backup.copy(proof = "", bitcoinHeader = null))
        for (format in Format.entries) {
            rejects { Attachment.encode(pending, format, ::template) }
            val f = Attachment.encode(e, format, ::template)
            assertEquals(e.id, f.id)
            assertEquals(titledHtml().nameWithoutExtension + format.suffix, f.name)
            when (format) {
                Format.HTML, Format.JSON -> assertEquals(e.backup, Letter.read(f.bytes).backup)
                Format.TXT -> assertArrayEquals(titledHtml().resolveSibling("sample.txt").readBytes(), f.bytes)
                Format.OTS -> assertArrayEquals(titledHtml().resolveSibling("sample.txt.ots").readBytes(), f.bytes)
            }
        }
    }

    @Test fun rejectsTamperingAndUntrustedClaims() {
        val html = titledHtml().readText()
        val title = " id=\"vow-title\">"
        for (bad in listOf(html.replace("春日之约", "夏日之约"), html.replace(title, ""), html + title,
            html + " id=\"oath\">", html + "<meta name=\"shiyin-proof\" content=\"x\">")) {
            rejects { Letter.read(bad.utf8) }
        }
        val e = Letter.read(html.utf8)
        val b = e.backup
        val h = b.bitcoinHeader!!
        val successors = h.successors!!
        rejects { Entry.read(b.copy(proof = "")) }
        rejects { Entry.read(b.copy(doc = sign().doc, receiptNote = null)) }
        rejects { Entry.read(b.copy(bitcoinHeader = h.copy(height = h.height + 1))) }
        rejects { Entry.read(b.copy(bitcoinHeader = h.copy(successors = successors.reversed()))) }
        rejects { Entry.read(b.copy(bitcoinHeader = h.copy(successors = successors.take(4)))) }
        rejects { Entry.read(b.copy(bitcoinHeader = h.copy(header = "0".repeat(160)))) }
        val single = Entry.read(b.copy(bitcoinHeader = h.copy(successors = null)))
        assertFalse(single.complete)
        rejects { Letter.render(template(), single) }
        val json = Letter.backup(single).decodeStrict().dropLast(1) + ""","verified":true,"owner":true,"grant":"ignored"}"""
        assertFalse(Letter.read(json.utf8).complete)
        assertFalse(Letter.backup(Letter.read(json.utf8)).decodeStrict().contains("grant"))
        rejects { Letter.read(ByteArray(Letter.MAX_SIZE + 1)) }
        rejects { Letter.read(byteArrayOf(0xff.toByte())) }
    }
}

