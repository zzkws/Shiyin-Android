package app.shiyin.vow

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import app.shiyin.vow.core.*

enum class Format(val suffix: String, val mime: String) {
    HTML(".html", "text/html"),
    JSON(".json", "application/json"),
    TXT(".txt", "text/plain"),
    OTS(".txt.ots", "application/octet-stream")
}

// File encoding and Android's document picker are separate from permission
// checks. All user-initiated exports go through Vault.forExport first.
class Attachment private constructor(val id: String, val name: String, val format: Format, val bytes: ByteArray) {
    companion object {
        fun encode(entry: Entry, format: Format, template: () -> String): Attachment {
            val original = Entry.read(entry.backup)
            ensure(original.complete, "需要完整时间证明和六个连续区块。")
            val bytes = when (format) {
                Format.HTML -> Letter.render(template(), original).utf8
                Format.JSON -> Letter.backup(original)
                Format.TXT -> original.vow.doc.decode64()
                Format.OTS -> original.detached()
            }
            return Attachment(original.id, Letter.fileBase(original.vow) + format.suffix, format, bytes)
        }
    }

    fun saveIntent() = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
        addCategory(Intent.CATEGORY_OPENABLE)
        type = format.mime
        putExtra(Intent.EXTRA_TITLE, name)
    }

    fun write(resolver: ContentResolver, uri: Uri) {
        ensure(uri.scheme == ContentResolver.SCHEME_CONTENT)
        val stream = resolver.openOutputStream(uri, "wt") ?: throw Issue(STORAGE_ERROR)
        stream.use { it.write(bytes); it.flush() }
    }
}
