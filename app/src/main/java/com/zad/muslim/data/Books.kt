package com.zad.muslim.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.util.zip.GZIPInputStream

/** حزمة الكتب: كتاب التوحيد مع «القول المفيد»، وكتب السيرة. قاعدة مستقلة للقراءة فقط. */
object BooksDb {
    const val BUNDLED_VERSION = 1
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
            val input = runCatching { ctx.assets.open(ASSET) }.getOrNull() ?: GZIPInputStream(ctx.assets.open("$ASSET.gz"), 64 * 1024)
            input.use { i -> tmp.outputStream().use { o -> i.copyTo(o, 256 * 1024) } }
            if (f.exists()) f.delete()
            tmp.renameTo(f)
            prefs.sp.edit().putInt("books_version", BUNDLED_VERSION).apply()
        }
        return SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY).also { db = it }
    }
}

data class Book(val id: String, val category: String, val title: String, val author: String, val edition: String, val url: String,
                val sharhTitle: String?, val sharhAuthor: String?, val sharhEdition: String?, val sections: Int)
data class BookSection(val id: Int, val bookId: String, val idx: Int, val title: String, val text: String, val page: String?,
                       val sharh: String?, val sharhPage: String?)

class BooksRepo(private val ctx: Context) {
    private val db get() = BooksDb.get(ctx)

    private fun s(c: android.database.Cursor, i: Int): String? = if (c.isNull(i)) null else c.getString(i)

    fun books(category: String? = null): List<Book> {
        val q = "SELECT id,category,title,author,edition,source_url,sharh_title,sharh_author,sharh_edition,sections FROM book" +
            (if (category != null) " WHERE category=?" else "") + " ORDER BY sort"
        return db.rawQuery(q, category?.let { arrayOf(it) }).use { c ->
            buildList { while (c.moveToNext()) add(Book(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4), c.getString(5), s(c, 6), s(c, 7), s(c, 8), c.getInt(9))) }
        }
    }

    fun book(id: String): Book? = books().firstOrNull { it.id == id }

    /** فهرس الكتاب: (رقم القسم، العنوان، هل له نص) */
    fun toc(bookId: String): List<Triple<Int, String, Boolean>> =
        db.rawQuery("SELECT idx,title,length(text)>0 FROM section WHERE book_id=? ORDER BY idx", arrayOf(bookId)).use { c ->
            buildList { while (c.moveToNext()) add(Triple(c.getInt(0), c.getString(1), c.getInt(2) == 1)) }
        }

    fun section(bookId: String, idx: Int): BookSection? =
        db.rawQuery("SELECT id,book_id,idx,title,text,page,sharh,sharh_page FROM section WHERE book_id=? AND idx=?", arrayOf(bookId, "$idx")).use { c ->
            if (c.moveToFirst()) BookSection(c.getInt(0), c.getString(1), c.getInt(2), c.getString(3), c.getString(4), s(c, 5), s(c, 6), s(c, 7)) else null
        }

    /** بحث بسيط في عناوين الأقسام ونصوصها داخل كتاب واحد. */
    fun search(bookId: String, query: String, limit: Int = 60): List<Pair<Int, String>> {
        val like = "%${query.trim()}%"
        return db.rawQuery("SELECT idx,title FROM section WHERE book_id=? AND (title LIKE ? OR text LIKE ?) ORDER BY idx LIMIT $limit", arrayOf(bookId, like, like)).use { c ->
            buildList { while (c.moveToNext()) add(c.getInt(0) to c.getString(1)) }
        }
    }
}
