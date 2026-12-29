package app.shiyin.vow.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import app.shiyin.vow.core.*
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

// One encrypted value per SQLite row. Both the value and its logical name
// are authenticated. The Android Keystore key never enters SQLite or backups.
class DeviceStore(context: Context) : SQLiteOpenHelper(
    context.applicationContext, context.noBackupFilesDir.resolve("vault.db").absolutePath, null, 1
), Store {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE vault(name TEXT PRIMARY KEY NOT NULL, value BLOB NOT NULL)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        throw Issue("本机资料需要升级，请保留原 App。")
    }

    private val wrappingKey: SecretKey by lazy {
        val alias = "app.shiyin.vow.local.v1"
        val system = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (system.getKey(alias, null) as? SecretKey) ?: run {
            ensure(list("").isEmpty(), "无法读取原来的设备密钥。请勿卸载或清除应用数据。")
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            generator.init(KeyGenParameterSpec.Builder(alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true).build())
            generator.generateKey()
        }
    }

    override fun get(name: String): ByteArray? {
        val encrypted = readableDatabase.rawQuery("SELECT value FROM vault WHERE name=?", arrayOf(name)).use {
            if (!it.moveToFirst()) return null
            it.getBlob(0)
        }
        ensure(encrypted.size >= 28)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, wrappingKey, GCMParameterSpec(128, encrypted, 0, 12))
        cipher.updateAAD(name.utf8)
        return cipher.doFinal(encrypted, 12, encrypted.size - 12)
    }

    override fun put(name: String, bytes: ByteArray) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, wrappingKey)
        cipher.updateAAD(name.utf8)
        ensure(cipher.iv.size == 12)
        val sealed = cipher.iv + cipher.doFinal(bytes)
        val row = ContentValues().apply { put("name", name); put("value", sealed) }
        writableDatabase.replaceOrThrow("vault", null, row)
    }

    override fun delete(name: String) {
        writableDatabase.delete("vault", "name=?", arrayOf(name))
    }

    override fun list(prefix: String): List<String> =
        readableDatabase.rawQuery("SELECT name FROM vault WHERE name LIKE ? ORDER BY rowid DESC",
            arrayOf("$prefix%")).use { cursor -> buildList {
                while (cursor.moveToNext()) add(cursor.getString(0))
            } }

    override fun <T> transaction(action: () -> T): T {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val result = action()
            db.setTransactionSuccessful()
            return result
        } finally { db.endTransaction() }
    }
}

