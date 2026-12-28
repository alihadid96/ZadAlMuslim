package com.zad.muslim.data

import com.zad.muslim.util.Arabic

data class Surah(val id: Int, val name: String, val nameEn: String, val revelation: String, val ayahCount: Int, val firstPage: Int, val firstJuz: Int)
data class MushafSeg(val surah: Int, val ayah: Int, val text: String, val ends: Boolean)
data class MushafLine(val line: Int, val type: String, val surah: Int, val segs: List<MushafSeg>)
data class Ayah(val id: Int, val surah: Int, val ayah: Int, val text: String, val juz: Int, val hizb: Int, val rub: Int, val page: Int, val sajda: Boolean)
data class Source(val id: String, val title: String, val author: String, val origin: String, val url: String, val notes: String)
data class ZikrGroup(val id: Int, val title: String, val icon: String, val note: String?, val count: Int)
data class Zikr(val id: Int, val groupId: Int, val subtitle: String, val text: String, val count: Int, val reference: String, val sourceId: String, val kind: String)
data class Hadith(
    val id: Int, val collection: String, val number: String, val text: String, val matn: String?, val narrator: String?,
    val topic: String?, val bookName: String?, val alsoIn: String?, val grade: String?, val sharh: String?, val sourceId: String
) {
    val sourceLabel: String
        get() = when (sourceId) {
            "bukhari" -> "صحيح البخاري، رقم $number (ترقيم فتح الباري)"
            "muslim" -> "صحيح مسلم، رقم $number (ترقيم محمد فؤاد عبد الباقي)"
            else -> "الأربعون النووية، الحديث $number"
        }
}
data class AsmaRef(val surah: Int, val ayah: Int, val exact: Boolean)
data class Asma(val id: Int, val name: String, val translit: String?, val refs: List<AsmaRef>)
data class Topic(val id: Int, val section: String, val parent: String?, val title: String, val note: String?)
data class TopicItem(val id: Int, val kind: String, val ref: String, val text: String, val sourceId: String)
data class SearchHit(val kind: String, val id: String, val title: String, val snippet: String)

/**
 * استعلامات قاعدة المحتوى (القرآن والأذكار والأحاديث المختارة والأسماء والموضوعات والبحث)، مشتركة بين أندرويد و iOS.
 * [contentDb]: قاعدة zad_content؛ [ibnKathirDb]: حزمة تفسير ابن كثير إن كانت مثبّتة.
 */
open class ContentRepo(
    private val contentDb: () -> SqlDb,
    private val ibnKathirDb: () -> SqlDb? = { null },
) {
    private val db get() = contentDb()

    /** نصوص «تذكير اليوم» (الجمعة والأعياد والأيام الفاضلة). */
    val dayNotes by lazy { DayNotesRepo(contentDb) }

    private fun <T> list(sql: String, args: Array<String>? = null, map: (SqlRow) -> T): List<T> = db.query(sql, args, map)

    private fun SqlRow.s(i: Int): String = getString(i) ?: ""
    private fun SqlRow.sn(i: Int): String? = if (isNull(i)) null else getString(i)

    // ---------------- Quran
    val surahs: List<Surah> by lazy {
        list("SELECT id,name_ar,name_en,revelation,ayah_count,first_page,first_juz FROM surah ORDER BY id") {
            Surah(it.getInt(0), it.s(1), it.s(2), it.s(3), it.getInt(4), it.getInt(5), it.getInt(6))
        }
    }
    fun surah(id: Int) = surahs[(id - 1).coerceIn(0, 113)]

    private fun mapAyah(c: SqlRow) = Ayah(c.getInt(0), c.getInt(1), c.getInt(2), c.s(3), c.getInt(4), c.getInt(5), c.getInt(6), c.getInt(7), c.getInt(8) == 1)
    private val ayahCols = "id,surah,ayah,text,juz,hizb,rub,page,sajda"

    fun ayat(surah: Int): List<Ayah> = list("SELECT $ayahCols FROM ayah WHERE surah=? ORDER BY ayah", arrayOf("$surah"), ::mapAyah)
    fun ayah(id: Int): Ayah? = list("SELECT $ayahCols FROM ayah WHERE id=?", arrayOf("$id"), ::mapAyah).firstOrNull()
    /** ترجمة معاني القرآن إلى الإنكليزية (Saheeh International) لسورة كاملة. */
    fun translation(surah: Int): Map<Int, String> = runCatching {
        db.query("SELECT ayah,text FROM ayah_en WHERE surah=?", arrayOf("$surah")) { it.getInt(0) to it.s(1) }.toMap()
    }.getOrDefault(emptyMap())

    // ---- صفحات المصحف (تخطيط مصحف المدينة: ٦٠٤ صفحات × ١٥ سطراً)
    fun mushafPage(page: Int): List<MushafLine> {
        val segs = HashMap<Int, MutableList<MushafSeg>>()
        db.query("SELECT line,surah,ayah,text,ends FROM mushaf_seg WHERE page=? ORDER BY line,seq", arrayOf("$page")) { c ->
            c.getInt(0) to MushafSeg(c.getInt(1), c.getInt(2), c.s(3), c.getInt(4) == 1)
        }.forEach { (line, seg) -> segs.getOrPut(line) { mutableListOf() }.add(seg) }
        return db.query("SELECT line,type,surah FROM mushaf_line WHERE page=? ORDER BY line", arrayOf("$page")) { c ->
            MushafLine(c.getInt(0), c.s(1), if (c.isNull(2)) 0 else c.getInt(2), segs[c.getInt(0)] ?: emptyList())
        }
    }

    fun pageOf(surah: Int, ayah: Int): Int =
        db.query("SELECT page FROM ayah WHERE surah=? AND ayah=?", arrayOf("$surah", "$ayah")) { it.getInt(0) }.firstOrNull() ?: 1

    fun ayahRange(surah: Int, from: Int, to: Int) = list("SELECT $ayahCols FROM ayah WHERE surah=? AND ayah BETWEEN ? AND ? ORDER BY ayah", arrayOf("$surah", "$from", "$to"), ::mapAyah)
    /** أول آية في كل جزء. */
    fun juzStarts(): List<Ayah> = list("SELECT $ayahCols FROM ayah WHERE id IN (SELECT min(id) FROM ayah GROUP BY juz) ORDER BY id", null, ::mapAyah)
    fun hizbStarts(): List<Ayah> = list("SELECT $ayahCols FROM ayah WHERE id IN (SELECT min(id) FROM ayah GROUP BY rub) ORDER BY id", null, ::mapAyah)
    fun firstAyahOfPage(page: Int): Ayah? = list("SELECT $ayahCols FROM ayah WHERE page=? ORDER BY id LIMIT 1", arrayOf("$page"), ::mapAyah).firstOrNull()

    fun tafsir(source: String, surah: Int, ayah: Int): String? {
        if (source == "ibnkathir") {
            val ik = ibnKathirDb() ?: return null
            val args = arrayOf("$surah", "$ayah")
            // الحزمة الجديدة تخزّن المقطع مرة واحدة (passage)؛ والحزمة القديمة المفكوكة سابقاً تخزّن النص مباشرة
            return runCatching {
                ik.query("SELECT p.text FROM tafsir t JOIN passage p ON p.id=t.pid WHERE t.surah=? AND t.ayah=?", args) { it.getString(0) }.firstOrNull()
            }.getOrElse {
                ik.query("SELECT text FROM tafsir WHERE surah=? AND ayah=?", args) { it.getString(0) }.firstOrNull()
            }
        }
        return db.query("SELECT text FROM tafsir WHERE source_id=? AND surah=? AND ayah=?", arrayOf(source, "$surah", "$ayah")) { it.getString(0) }.firstOrNull()
    }

    val sources: List<Source> by lazy {
        list("SELECT id,title,author,origin,url,notes FROM sources") { Source(it.s(0), it.s(1), it.s(2), it.s(3), it.s(4), it.s(5)) }
    }
    fun source(id: String) = sources.firstOrNull { it.id == id }

    // ---------------- Azkar
    fun zikrGroups(): List<ZikrGroup> = list(
        "SELECT g.id,g.title,g.icon,g.note,(SELECT count(*) FROM zikr z WHERE z.group_id=g.id) FROM zikr_group g ORDER BY g.sort"
    ) { ZikrGroup(it.getInt(0), it.s(1), it.s(2), it.sn(3), it.getInt(4)) }

    private val zikrCols = "id,group_id,subtitle,text,count,reference,source_id,kind"
    private fun mapZikr(c: SqlRow) = Zikr(c.getInt(0), c.getInt(1), c.s(2), c.s(3), c.getInt(4), c.s(5), c.s(6), c.s(7))
    fun azkar(groupId: Int): List<Zikr> = list("SELECT $zikrCols FROM zikr WHERE group_id=? ORDER BY sort", arrayOf("$groupId"), ::mapZikr)
    fun allAzkar(): List<Zikr> = list("SELECT $zikrCols FROM zikr ORDER BY group_id, sort", null, ::mapZikr)
    fun zikr(id: Int): Zikr? = list("SELECT $zikrCols FROM zikr WHERE id=?", arrayOf("$id"), ::mapZikr).firstOrNull()
    fun zikrGroup(id: Int): ZikrGroup? = zikrGroups().firstOrNull { it.id == id }

    /** ذكر اليوم: يتغير يومياً بشكل ثابت من أذكار الصباح/المساء والتسبيح القصيرة. */
    fun dailyZikr(dayOfYear: Int): Zikr? {
        val pool = list("SELECT $zikrCols FROM zikr WHERE kind='hisn' AND length(text) < 260 AND group_id IN (SELECT id FROM zikr_group WHERE title LIKE 'أذكار الصباح%' OR title LIKE 'التسبيح%' OR title LIKE 'الاستغفار%' OR title LIKE 'أذكار الكرب%') ORDER BY id", null, ::mapZikr)
        return if (pool.isEmpty()) null else pool[dayOfYear % pool.size]
    }

    /** آية اليوم: من «الأدعية القرآنية» (آيات كاملة بمراجعها)، تتغير يومياً بالترتيب. */
    fun dailyAyah(dayOfYear: Int): Zikr? {
        val pool = list("SELECT $zikrCols FROM zikr WHERE group_id=(SELECT id FROM zikr_group WHERE title='الأدعية القرآنية') ORDER BY sort", null, ::mapZikr)
        return if (pool.isEmpty()) null else pool[dayOfYear % pool.size]
    }

    /** حديث اليوم: من الأربعين النووية (ما يتسع منها لبطاقة واحدة)، يتغير يومياً بالترتيب. */
    fun dailyHadith(dayOfYear: Int): Hadith? {
        val pool = list("SELECT $hadithCols FROM hadith WHERE collection='nawawi' AND length(text) <= 800 ORDER BY sort", null, ::mapHadith)
        return if (pool.isEmpty()) null else pool[dayOfYear % pool.size]
    }

    // ---------------- Hadith
    private val hadithCols = "id,collection,number,text,matn,narrator,topic,book_name,also_in,grade,sharh,source_id"
    private fun mapHadith(c: SqlRow) = Hadith(c.getInt(0), c.s(1), c.s(2), c.s(3), c.sn(4), c.sn(5), c.sn(6), c.sn(7), c.sn(8), c.sn(9), c.sn(10), c.s(11))
    fun hadiths(collection: String, topic: String? = null): List<Hadith> =
        if (topic == null) list("SELECT $hadithCols FROM hadith WHERE collection=? ORDER BY sort", arrayOf(collection), ::mapHadith)
        else list("SELECT $hadithCols FROM hadith WHERE collection=? AND topic=? ORDER BY sort", arrayOf(collection, topic), ::mapHadith)
    fun hadith(id: Int): Hadith? = list("SELECT $hadithCols FROM hadith WHERE id=?", arrayOf("$id"), ::mapHadith).firstOrNull()
    fun hadithTopics(): List<Pair<String, Int>> = list("SELECT topic, count(*) FROM hadith WHERE collection='sahihain' GROUP BY topic ORDER BY min(sort)") { it.s(0) to it.getInt(1) }

    // ---------------- Asma
    // refs_json مصفوفة من [سورة، آية، 0/1]؛ تُقرأ بتعبير بسيط بدل مكتبة JSON (مطابق لكل صفوف القاعدة)
    private val refPattern = Regex("""\[\s*(-?\d+)\s*,\s*(-?\d+)\s*,\s*(-?\d+)\s*]""")

    fun asma(): List<Asma> = list("SELECT id,name,translit,refs_json FROM asma ORDER BY id") { c ->
        val refs = refPattern.findAll(c.s(3)).map { m ->
            val (s, a, e) = m.destructured
            AsmaRef(s.toInt(), a.toInt(), e.toInt() == 1)
        }.toList()
        Asma(c.getInt(0), c.s(1), c.sn(2), refs)
    }

    // ---------------- Topics (aqeedah / fiqh / new muslim)
    fun topics(section: String): List<Topic> = list("SELECT id,section,parent,title,note FROM topic WHERE section=? ORDER BY sort", arrayOf(section)) {
        Topic(it.getInt(0), it.s(1), it.sn(2), it.s(3), it.sn(4))
    }
    fun topic(id: Int): Topic? = list("SELECT id,section,parent,title,note FROM topic WHERE id=?", arrayOf("$id")) { Topic(it.getInt(0), it.s(1), it.sn(2), it.s(3), it.sn(4)) }.firstOrNull()
    fun topicsByTitle(titles: List<String>): List<Topic> = titles.mapNotNull { t ->
        list("SELECT id,section,parent,title,note FROM topic WHERE title=? ORDER BY sort LIMIT 1", arrayOf(t)) { Topic(it.getInt(0), it.s(1), it.sn(2), it.s(3), it.sn(4)) }.firstOrNull()
    }
    fun topicItems(id: Int): List<TopicItem> = list("SELECT id,kind,ref,text,source_id FROM topic_item WHERE topic_id=? ORDER BY sort", arrayOf("$id")) {
        TopicItem(it.getInt(0), it.s(1), it.s(2), it.s(3), it.s(4))
    }

    // ---------------- Search (offline, normalized)
    fun search(query: String, scopes: Set<String>, limit: Int = 60): List<SearchHit> {
        val q = Arabic.normalize(query)
        if (q.length < 2) return emptyList()
        val phrase = Arabic.isPhraseQuery(query)
        val words = q.split(' ').filter { it.isNotEmpty() }.map { it.replace("%", "").replace("_", "") }
        // بين أقواس: الجملة متصلة تبدأ من أول كلمة (والكلمة الأخيرة قد تكون ناقصة)؛ بلا أقواس: كل الكلمات في أي ترتيب
        fun cond(col: String): Pair<String, Array<String>> =
            if (phrase || words.size == 1) "(' ' || $col) LIKE ?" to arrayOf("% " + words.joinToString(" ") + "%")
            else words.joinToString(" AND ") { "$col LIKE ?" }.let { "($it)" } to words.map { "%$it%" }.toTypedArray()
        val hits = mutableListOf<SearchHit>()
        fun snippet(text: String): String = Arabic.snippetAround(text, q)
        if ("quran" in scopes) hits += list("SELECT a.id,a.surah,a.ayah,a.text,s.name_ar FROM ayah a JOIN surah s ON s.id=a.surah WHERE ${cond("a.norm").first} ORDER BY a.id LIMIT $limit", cond("a.norm").second) {
            SearchHit("ayah", "${it.getInt(0)}", "${it.s(4)} – ${Arabic.digits(it.getInt(2))}", Arabic.stripTashkeel(it.s(3)))
        }
        if ("tafsir" in scopes) hits += list("SELECT t.surah,t.ayah,t.source_id,t.text,s.name_ar FROM tafsir t JOIN surah s ON s.id=t.surah WHERE ${cond("t.norm").first} LIMIT $limit", cond("t.norm").second) {
            SearchHit("tafsir", "${it.getInt(0) * 1000 + it.getInt(1)}", "تفسير ${if (it.s(2) == "muyassar") "الميسر" else "المختصر"}: ${it.s(4)} – ${Arabic.digits(it.getInt(1))}", snippet(it.s(3)))
        }
        if ("azkar" in scopes) hits += list("SELECT z.id,g.title,z.text FROM zikr z JOIN zikr_group g ON g.id=z.group_id WHERE ${cond("z.norm").first} LIMIT $limit", cond("z.norm").second) {
            SearchHit("zikr", "${it.getInt(0)}", it.s(1), snippet(it.s(2)))
        }
        if ("hadith" in scopes) hits += list("SELECT id,collection,number,coalesce(matn,text),topic,source_id FROM hadith WHERE ${cond("norm").first} LIMIT $limit", cond("norm").second) {
            val t = if (it.s(1) == "nawawi") "الأربعون النووية – ${Arabic.digits(it.s(2))}" else "${if (it.s(5) == "bukhari") "البخاري" else "مسلم"} ${Arabic.digits(it.s(2))} – ${it.s(4)}"
            SearchHit("hadith", "${it.getInt(0)}", t, snippet(it.s(3)))
        }
        if ("topics" in scopes) hits += list("SELECT i.topic_id,t.title,i.text,t.section FROM topic_item i JOIN topic t ON t.id=i.topic_id WHERE ${cond("i.norm").first} OR t.title LIKE ? LIMIT $limit", cond("i.norm").second + "%${query.trim()}%") {
            val sec = when (it.s(3)) { "aqeedah" -> "العقيدة"; "fiqh" -> "الفقه"; else -> "المسلم الجديد" }
            SearchHit("topic", "${it.getInt(0)}", "$sec: ${it.s(1)}", snippet(it.s(2)))
        }
        return hits
    }
}
