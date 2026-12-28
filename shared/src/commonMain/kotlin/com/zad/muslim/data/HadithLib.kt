package com.zad.muslim.data

import com.zad.muslim.util.Arabic

data class LibCollection(val id: String, val name: String, val author: String, val numbering: String, val records: Int, val maxNumber: Int,
                         val books: Int, val chapters: Int, val emptyTexts: Int, val sharhTitle: String, val sharhAuthor: String)
data class LibBook(val id: Int, val collection: String, val num: Int, val title: String, val first: String, val last: String, val records: Int)
data class LibChapter(val id: Int, val bookId: Int, val title: String, val records: Int)
data class LibHadith(
    val id: Int, val uid: String, val collection: String, val number: String, val numInt: Int, val seq: Int, val bookId: Int, val chapterId: Int?,
    val text: String?, val narrator: String?, val albani: String?, val gradeSummary: String, val textSource: String, val hasSharh: Boolean,
)
data class LibGrade(val grader: String, val graderAr: String, val raw: String, val ar: String?, val category: String)
data class LibRef(val hadith: LibHadith, val score: Double, val kind: String)

enum class LibSearchMode { TEXT, NARRATOR, NUMBER, TITLE }

data class LibQuery(
    val text: String = "",
    val mode: LibSearchMode = LibSearchMode.TEXT,
    val collections: Set<String> = emptySet(),
    val grade: String? = null,          // sahih | hasan | daif | daif_jiddan | mawdu | unknown | sahihain
    val graderScope: String = "summary", // summary = الحكم الملخص (الألباني إن وُجد) | any = أي محقق
    val multiBook: Boolean = false,
)

data class LibTitleHit(val kind: String, val id: Int, val collection: String, val title: String)

/**
 * المكتبة الحديثية (الكتب الستة كاملة): استعلامات القراءة والبحث (FTS4)، مشتركة بين أندرويد و iOS.
 * [db] قاعدة المكتبة، و [sharhDb] قاعدة الشروح إن كانت مفعّلة.
 */
class HadithLib(private val dbOpen: () -> SqlDb, private val sharhDb: () -> SqlDb? = { null }) {
    private val db get() = dbOpen()

    private fun <T> list(sql: String, args: Array<String>? = null, map: (SqlRow) -> T): List<T> = db.query(sql, args, map)

    private fun SqlRow.sn(i: Int): String? = if (isNull(i)) null else getString(i)
    private fun SqlRow.s(i: Int): String = getString(i).orEmpty()

    companion object {
        val NAMES = mapOf("bukhari" to "صحيح البخاري", "muslim" to "صحيح مسلم", "abudawud" to "سنن أبي داود",
            "tirmidhi" to "جامع الترمذي", "nasai" to "سنن النسائي", "ibnmajah" to "سنن ابن ماجه")
        val SHORT = mapOf("bukhari" to "البخاري", "muslim" to "مسلم", "abudawud" to "أبو داود",
            "tirmidhi" to "الترمذي", "nasai" to "النسائي", "ibnmajah" to "ابن ماجه")
        fun gradeLabel(cat: String) = when (cat) {
            "sahihain" -> "في الصحيحين"; "sahih" -> "صحيح"; "hasan" -> "حسن"; "daif" -> "ضعيف"; "daif_jiddan" -> "ضعيف جداً"
            "mawdu" -> "موضوع"; "other" -> "حكم آخر"; else -> "لم تُحدَّد درجته"
        }
    }

    val collections: List<LibCollection> by lazy {
        list("SELECT id,name_ar,author,numbering,records,max_number,books,chapters,empty_texts,sharh_title,sharh_author FROM collection ORDER BY sort") {
            LibCollection(it.s(0), it.s(1), it.s(2), it.s(3), it.getInt(4), it.getInt(5), it.getInt(6), it.getInt(7), it.getInt(8), it.s(9), it.s(10))
        }
    }

    fun books(coll: String) = list("SELECT id,collection,num,title_ar,first_number,last_number,records FROM book WHERE collection=? ORDER BY num", arrayOf(coll)) {
        LibBook(it.getInt(0), it.s(1), it.getInt(2), it.s(3), it.s(4), it.s(5), it.getInt(6))
    }
    fun book(id: Int) = list("SELECT id,collection,num,title_ar,first_number,last_number,records FROM book WHERE id=?", arrayOf("$id")) {
        LibBook(it.getInt(0), it.s(1), it.getInt(2), it.s(3), it.s(4), it.s(5), it.getInt(6))
    }.firstOrNull()
    fun chapters(bookId: Int) = list("SELECT id,book_id,title_ar,records FROM chapter WHERE book_id=? ORDER BY sort", arrayOf("$bookId")) {
        LibChapter(it.getInt(0), it.getInt(1), it.s(2), it.getInt(3))
    }
    fun chapter(id: Int) = list("SELECT id,book_id,title_ar,records FROM chapter WHERE id=?", arrayOf("$id")) { LibChapter(it.getInt(0), it.getInt(1), it.s(2), it.getInt(3)) }.firstOrNull()

    private val cols = "h.id,h.uid,h.collection,h.number,h.num_int,h.seq,h.book_id,h.chapter_id,h.text,h.narrator,h.albani,h.grade_summary,h.text_source,h.has_sharh"
    private fun map(c: SqlRow) = LibHadith(c.getInt(0), c.s(1), c.s(2), c.s(3), c.getInt(4), c.getInt(5), c.getInt(6),
        if (c.isNull(7)) null else c.getInt(7), c.sn(8), c.sn(9), c.sn(10), c.s(11), c.s(12), c.getInt(13) == 1)

    fun byBook(bookId: Int, offset: Int, limit: Int) = list("SELECT $cols FROM hadith h WHERE h.book_id=? ORDER BY h.seq LIMIT $limit OFFSET $offset", arrayOf("$bookId"), ::map)
    fun byChapter(chapterId: Int) = list("SELECT $cols FROM hadith h WHERE h.chapter_id=? ORDER BY h.seq", arrayOf("$chapterId"), ::map)
    fun hadith(id: Int) = list("SELECT $cols FROM hadith h WHERE h.id=?", arrayOf("$id"), ::map).firstOrNull()
    fun byUid(uid: String) = list("SELECT $cols FROM hadith h WHERE h.uid=?", arrayOf(uid), ::map).firstOrNull()
    fun neighbour(h: LibHadith, step: Int) = list(
        "SELECT $cols FROM hadith h WHERE h.collection=? AND h.seq ${if (step > 0) ">" else "<"} ? ORDER BY h.seq ${if (step > 0) "ASC" else "DESC"} LIMIT 1",
        arrayOf(h.collection, "${h.seq}"), ::map).firstOrNull()

    fun grades(id: Int) = list("SELECT grader,grader_ar,grade_raw,grade_ar,category FROM grade WHERE hadith_id=?", arrayOf("$id")) {
        LibGrade(it.s(0), it.s(1), it.s(2), it.sn(3), it.s(4))
    }

    fun refs(id: Int) = list("SELECT $cols, x.score, x.kind FROM xref x JOIN hadith h ON h.id=x.other_id WHERE x.hadith_id=? ORDER BY x.kind='same', x.score DESC", arrayOf("$id")) {
        LibRef(map(it), it.getDouble(14), it.s(15))
    }

    fun sharh(id: Int): Pair<String, String>? =
        sharhDb()?.query("SELECT title,text FROM sharh WHERE hadith_id=?", arrayOf("$id")) { it.s(0) to it.s(1) }?.firstOrNull()

    fun titles(q: String, limit: Int = 60): List<LibTitleHit> {
        val m = ftsQuery(q) ?: return emptyList()
        return list("SELECT docid, kind, ref FROM title_fts WHERE title_fts MATCH ? LIMIT $limit", arrayOf(m)) { it.getInt(0) to (it.s(1) to it.s(2)) }
            .mapNotNull { (docid, kr) ->
                if (kr.first == "book") book(docid)?.let { LibTitleHit("book", it.id, it.collection, it.title) }
                else chapter(docid - 1_000_000)?.let { LibTitleHit("chapter", it.id, kr.second, it.title) }
            }
    }

    /** يبني استعلام FTS: عبارة بين علامتي تنصيص = بحث بالعبارة، وإلا كل الكلمات (مع البادئة). */
    private fun ftsQuery(raw: String): String? {
        val phrase = Arabic.isPhraseQuery(raw) || raw.trim().let { it.length > 2 && (it.startsWith("\"") || it.startsWith("«")) }
        val n = Arabic.normalize(raw)
        val words = if (phrase) n.split(" ").filter { it.isNotEmpty() } else n.split(" ").filter { it.length >= 2 }
        if (words.isEmpty()) return null
        // الجملة متصلة، والكلمة الأخيرة تُقبل ناقصة (مثل «امنو» ← «امنوا»)
        return if (phrase) "\"" + words.joinToString(" ") + "*\"" else words.joinToString(" ") { "$it*" }
    }

    fun search(q: LibQuery, offset: Int = 0, limit: Int = 60): List<LibHadith> {
        val where = mutableListOf<String>()
        val args = mutableListOf<String>()
        when (q.mode) {
            LibSearchMode.TEXT -> {
                val m = ftsQuery(q.text) ?: return emptyList()
                where += "h.id IN (SELECT docid FROM hadith_fts WHERE hadith_fts MATCH ?)"; args += m
            }
            LibSearchMode.NARRATOR -> {
                val n = Arabic.normalize(q.text); if (n.length < 2) return emptyList()
                where += "h.narrator_norm LIKE ?"; args += "%$n%"
            }
            LibSearchMode.NUMBER -> {
                val num = q.text.filter { it.isDigit() || it in '٠'..'٩' }.map { if (it in '٠'..'٩') '0' + (it - '٠') else it }.joinToString("").toIntOrNull() ?: return emptyList()
                where += "h.num_int=?"; args += "$num"
            }
            LibSearchMode.TITLE -> return emptyList()
        }
        if (q.collections.isNotEmpty()) { where += "h.collection IN (${q.collections.joinToString(",") { "?" }})"; args += q.collections }
        q.grade?.let { g ->
            if (g == "sahihain" || q.graderScope == "summary") { where += "h.grade_summary=?"; args += g }
            else { where += "EXISTS(SELECT 1 FROM grade gr WHERE gr.hadith_id=h.id AND gr.category=?)"; args += g }
        }
        if (q.multiBook) where += "EXISTS(SELECT 1 FROM xref x WHERE x.hadith_id=h.id AND x.kind IN ('cross','zubair'))"
        return list("SELECT $cols FROM hadith h WHERE ${where.joinToString(" AND ")} ORDER BY h.collection='bukhari' DESC, h.collection='muslim' DESC, h.seq LIMIT $limit OFFSET $offset",
            args.toTypedArray(), ::map)
    }

    fun buildLog(): String = list("SELECT value FROM meta WHERE key='build_log'") { it.s(0) }.firstOrNull() ?: ""
    fun sources() = list("SELECT title, origin, url, notes FROM sources") { listOf(it.s(0), it.s(1), it.s(2), it.s(3)) }
}

/** مقارنة لفظية بين روايتين على مستوى الكلمات (LCS) — تعيد لكل كلمة هل هي مشتركة. */
object WordDiff {
    fun diff(a: String, b: String): Pair<List<Pair<String, Boolean>>, List<Pair<String, Boolean>>> {
        val ta = a.split(Regex("\\s+")).filter { it.isNotBlank() }.take(700)
        val tb = b.split(Regex("\\s+")).filter { it.isNotBlank() }.take(700)
        val na = ta.map { Arabic.normalize(it) }
        val nb = tb.map { Arabic.normalize(it) }
        val dp = Array(na.size + 1) { IntArray(nb.size + 1) }
        for (i in na.indices.reversed()) for (j in nb.indices.reversed())
            dp[i][j] = if (na[i] == nb[j] && na[i].isNotEmpty()) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
        val sa = BooleanArray(na.size); val sb = BooleanArray(nb.size)
        var i = 0; var j = 0
        while (i < na.size && j < nb.size) {
            if (na[i] == nb[j] && na[i].isNotEmpty()) { sa[i] = true; sb[j] = true; i++; j++ }
            else if (dp[i + 1][j] >= dp[i][j + 1]) i++ else j++
        }
        return ta.mapIndexed { k, w -> w to sa[k] } to tb.mapIndexed { k, w -> w to sb[k] }
    }
}
