package com.zad.muslim.data

data class Book(val id: String, val category: String, val title: String, val author: String, val edition: String, val url: String,
                val sharhTitle: String?, val sharhAuthor: String?, val sharhEdition: String?, val sections: Int)
data class BookSection(val id: Int, val bookId: String, val idx: Int, val title: String, val text: String, val page: String?,
                       val sharh: String?, val sharhPage: String?)

/** حزمة الكتب: الفهرس والأقسام والبحث، مشتركة بين أندرويد و iOS. */
class BooksRepo(private val dbOpen: () -> SqlDb) {
    private val db get() = dbOpen()

    private fun s(c: SqlRow, i: Int): String? = if (c.isNull(i)) null else c.getString(i)
    private fun n(c: SqlRow, i: Int): String = c.getString(i).orEmpty()

    fun books(category: String? = null): List<Book> {
        val q = "SELECT id,category,title,author,edition,source_url,sharh_title,sharh_author,sharh_edition,sections FROM book" +
            (if (category != null) " WHERE category=?" else "") + " ORDER BY sort"
        return db.query(q, category?.let { arrayOf(it) }) { c -> Book(n(c, 0), n(c, 1), n(c, 2), n(c, 3), n(c, 4), n(c, 5), s(c, 6), s(c, 7), s(c, 8), c.getInt(9)) }
    }

    fun book(id: String): Book? = books().firstOrNull { it.id == id }

    /** فهرس الكتاب: (رقم القسم، العنوان، هل له نص) */
    fun toc(bookId: String): List<Triple<Int, String, Boolean>> =
        db.query("SELECT idx,title,length(text)>0 FROM section WHERE book_id=? ORDER BY idx", arrayOf(bookId)) { c -> Triple(c.getInt(0), n(c, 1), c.getInt(2) == 1) }

    fun section(bookId: String, idx: Int): BookSection? =
        db.query("SELECT id,book_id,idx,title,text,page,sharh,sharh_page FROM section WHERE book_id=? AND idx=?", arrayOf(bookId, "$idx")) { c ->
            BookSection(c.getInt(0), n(c, 1), c.getInt(2), n(c, 3), n(c, 4), s(c, 5), s(c, 6), s(c, 7))
        }.firstOrNull()

    /** بحث بسيط في عناوين الأقسام ونصوصها داخل كتاب واحد. */
    fun search(bookId: String, query: String, limit: Int = 60): List<Pair<Int, String>> {
        val like = "%${query.trim()}%"
        return db.query("SELECT idx,title FROM section WHERE book_id=? AND (title LIKE ? OR text LIKE ?) ORDER BY idx LIMIT $limit", arrayOf(bookId, like, like)) { c -> c.getInt(0) to n(c, 1) }
    }
}
