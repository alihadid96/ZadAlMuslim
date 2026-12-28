package com.zad.muslim.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File

/** حزمة الكتب: كتاب التوحيد مع «القول المفيد»، وكتب السيرة. قاعدة مستقلة للقراءة فقط. */
object BooksDb {
    const val BUNDLED_VERSION = 2
    private const val ASSET = "books.db"
    @Volatile private var db: SQLiteDatabase? = null

    private fun file(ctx: Context) = File(ctx.noBackupFilesDir, "books.db")

    @Synchronized
    fun get(ctx: Context): SQLiteDatabase {
        db?.let { if (it.isOpen) return it }
        val f = file(ctx)
        val prefs = Prefs(ctx)
        if (!f.exists() || prefs.sp.getInt("books_version", 0) < BUNDLED_VERSION) {
            val tmp = File(f.path + ".part")
            f.parentFile?.mkdirs()
            val input = AssetPack.open(ctx, ASSET)
            input.use { i -> tmp.outputStream().use { o -> i.copyTo(o, 256 * 1024) } }
            if (f.exists()) f.delete()
            tmp.renameTo(f)
            prefs.sp.edit().putInt("books_version", BUNDLED_VERSION).apply()
        }
        return SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY).also { db = it }
    }
}

/** الكتب من قاعدة أندرويد المفكوكة. */
fun BooksRepo(ctx: Context) = BooksRepo { AndroidSqlDb(BooksDb.get(ctx)) }
