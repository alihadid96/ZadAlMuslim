package com.zad.muslim.data

/**
 * بيانات المستخدم الشخصية — منفصلة تماماً عن قاعدة النصوص الشرعية — مشتركة بين أندرويد و iOS.
 * أندرويد: UserDb فوق zad_user.db نفسه. iOS: ملف SQLite في مجلد المستندات بالبنية نفسها.
 */
open class ZadUserData(private val dbOpen: () -> SqlDb) {
    protected val w: SqlDb get() = dbOpen()

    companion object {
        val SCHEMA = listOf(
            "CREATE TABLE favorite(kind TEXT, item_id TEXT, title TEXT, created INTEGER, PRIMARY KEY(kind, item_id))",
            "CREATE TABLE bookmark(ayah_id INTEGER PRIMARY KEY, label TEXT, created INTEGER)",
            "CREATE TABLE note(ayah_id INTEGER PRIMARY KEY, text TEXT, updated INTEGER)",
            "CREATE TABLE zikr_progress(day TEXT, zikr_id INTEGER, count INTEGER, PRIMARY KEY(day, zikr_id))",
            "CREATE TABLE zikr_group_done(day TEXT, group_id INTEGER, PRIMARY KEY(day, group_id))",
            "CREATE TABLE page_read(day TEXT, page INTEGER, PRIMARY KEY(day, page))",
            "CREATE TABLE task_def(id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT, active INTEGER DEFAULT 1, sort INTEGER)",
            "CREATE TABLE task_done(day TEXT, task_id INTEGER, PRIMARY KEY(day, task_id))",
            "CREATE TABLE history(kind TEXT, item_id TEXT, title TEXT, at INTEGER, PRIMARY KEY(kind, item_id))",
        )
        val DEFAULT_TASKS = listOf("صلاة الفجر في وقتها", "صلاة الظهر في وقتها", "صلاة العصر في وقتها", "صلاة المغرب في وقتها",
            "صلاة العشاء في وقتها", "أذكار الصباح", "أذكار المساء", "الورد القرآني", "السنن الرواتب", "صلاة الوتر")

        /** إنشاء الجداول والمهام الافتراضية في قاعدة جديدة. */
        fun create(db: SqlDb) {
            SCHEMA.forEach { db.exec(it) }
            DEFAULT_TASKS.forEachIndexed { i, t -> db.exec("INSERT INTO task_def(title, sort) VALUES(?, ?)", arrayOf(t, i)) }
        }

        fun today(): String = DeviceClock.today()
    }

    private fun now() = DeviceClock.nowMillis()
    private fun exists(sql: String, args: Array<String>) = w.query(sql, args) { 1 }.isNotEmpty()

    /** النسخة الاحتياطية بصيغة أندرويد (يستخدمها iOS؛ أندرويد يبقى على UserDb.exportJson). */
    fun exportBackup(prefs: ZadPrefs): String = BackupCodec.export(w, prefs)
    fun importBackup(text: String, prefs: ZadPrefs) = BackupCodec.import(text, w, prefs)

    // ---- favorites
    fun isFav(kind: String, id: String) = exists("SELECT 1 FROM favorite WHERE kind=? AND item_id=?", arrayOf(kind, id))
    fun toggleFav(kind: String, id: String, title: String): Boolean {
        return if (isFav(kind, id)) { w.exec("DELETE FROM favorite WHERE kind=? AND item_id=?", arrayOf(kind, id)); false }
        else { w.exec("INSERT INTO favorite(kind, item_id, title, created) VALUES(?, ?, ?, ?)", arrayOf(kind, id, title, now())); true }
    }
    data class Fav(val kind: String, val id: String, val title: String)
    fun favorites(): List<Fav> = w.query("SELECT kind,item_id,title FROM favorite ORDER BY created DESC") {
        Fav(it.getString(0).orEmpty(), it.getString(1).orEmpty(), it.getString(2).orEmpty())
    }

    // ---- bookmarks & notes
    fun isBookmarked(ayahId: Int) = exists("SELECT 1 FROM bookmark WHERE ayah_id=?", arrayOf("$ayahId"))
    fun toggleBookmark(ayahId: Int, label: String): Boolean {
        return if (isBookmarked(ayahId)) { w.exec("DELETE FROM bookmark WHERE ayah_id=?", arrayOf(ayahId)); false }
        else { w.exec("INSERT OR REPLACE INTO bookmark(ayah_id, label, created) VALUES(?, ?, ?)", arrayOf(ayahId, label, now())); true }
    }
    fun bookmarks(): List<Pair<Int, String>> = w.query("SELECT ayah_id,label FROM bookmark ORDER BY created DESC") { it.getInt(0) to it.getString(1).orEmpty() }
    fun note(ayahId: Int): String? = w.query("SELECT text FROM note WHERE ayah_id=?", arrayOf("$ayahId")) { it.getString(0) }.firstOrNull()
    fun setNote(ayahId: Int, text: String) {
        if (text.isBlank()) w.exec("DELETE FROM note WHERE ayah_id=?", arrayOf(ayahId))
        else w.exec("INSERT OR REPLACE INTO note(ayah_id, text, updated) VALUES(?, ?, ?)", arrayOf(ayahId, text, now()))
    }
    fun notes(): List<Pair<Int, String>> = w.query("SELECT ayah_id,text FROM note ORDER BY updated DESC") { it.getInt(0) to it.getString(1).orEmpty() }

    // ---- azkar progress (يُعاد الضبط يومياً لأن المفتاح هو تاريخ اليوم)
    fun zikrCounts(day: String = today()): Map<Int, Int> =
        w.query("SELECT zikr_id,count FROM zikr_progress WHERE day=?", arrayOf(day)) { it.getInt(0) to it.getInt(1) }.toMap()
    fun setZikrCount(zikrId: Int, count: Int, day: String = today()) {
        w.exec("INSERT OR REPLACE INTO zikr_progress(day, zikr_id, count) VALUES(?, ?, ?)", arrayOf(day, zikrId, count))
    }
    fun resetGroup(ids: List<Int>, day: String = today()) {
        if (ids.isEmpty()) return
        w.exec("DELETE FROM zikr_progress WHERE day=? AND zikr_id IN (${ids.joinToString(",")})", arrayOf(day))
    }
    fun setGroupDone(groupId: Int, done: Boolean, day: String = today()) {
        if (done) w.exec("INSERT OR IGNORE INTO zikr_group_done(day, group_id) VALUES(?, ?)", arrayOf(day, groupId))
        else w.exec("DELETE FROM zikr_group_done WHERE day=? AND group_id=?", arrayOf(day, "$groupId"))
    }
    fun groupsDone(day: String = today()): Set<Int> = w.query("SELECT group_id FROM zikr_group_done WHERE day=?", arrayOf(day)) { it.getInt(0) }.toSet()
    fun groupsDoneCount(day: String): Int = w.firstInt("SELECT count(*) FROM zikr_group_done WHERE day=?", arrayOf(day)) ?: 0

    // ---- reading
    fun markPage(page: Int, day: String = today()) {
        w.exec("INSERT OR IGNORE INTO page_read(day, page) VALUES(?, ?)", arrayOf(day, page))
    }
    /** آخر n يوماً: عدد أقسام الأذكار المكتملة في كل يوم. */
    fun azkarHistory(days: Int = 7): List<Pair<com.zad.muslim.time.LocalDate, Int>> {
        val now = com.zad.muslim.time.LocalDate.now()
        return (days - 1 downTo 0).map { i -> val d = now.minusDays(i.toLong()); d to groupsDoneCount(d.toString()) }
    }

    fun pagesHistory(days: Int = 7): List<Pair<com.zad.muslim.time.LocalDate, Int>> {
        val now = com.zad.muslim.time.LocalDate.now()
        return (days - 1 downTo 0).map { i -> val d = now.minusDays(i.toLong()); d to pagesRead(d.toString()) }
    }

    fun pagesRead(day: String = today()): Int = w.firstInt("SELECT count(*) FROM page_read WHERE day=?", arrayOf(day)) ?: 0

    fun addHistory(kind: String, id: String, title: String) {
        w.exec("INSERT OR REPLACE INTO history(kind, item_id, title, at) VALUES(?, ?, ?, ?)", arrayOf(kind, id, title, now()))
    }
    fun history(limit: Int = 30): List<Fav> = w.query("SELECT kind,item_id,title FROM history ORDER BY at DESC LIMIT $limit") {
        Fav(it.getString(0).orEmpty(), it.getString(1).orEmpty(), it.getString(2).orEmpty())
    }

    // ---- daily tasks
    data class Task(val id: Int, val title: String, val done: Boolean)
    fun tasks(day: String = today()): List<Task> = w.query(
        "SELECT d.id, d.title, EXISTS(SELECT 1 FROM task_done t WHERE t.day=? AND t.task_id=d.id) FROM task_def d WHERE d.active=1 ORDER BY d.sort, d.id", arrayOf(day),
    ) { Task(it.getInt(0), it.getString(1).orEmpty(), it.getInt(2) == 1) }
    fun toggleTask(id: Int, day: String = today()) {
        val done = exists("SELECT 1 FROM task_done WHERE day=? AND task_id=?", arrayOf(day, "$id"))
        if (done) w.exec("DELETE FROM task_done WHERE day=? AND task_id=?", arrayOf(day, "$id"))
        else w.exec("INSERT INTO task_done(day, task_id) VALUES(?, ?)", arrayOf(day, id))
    }
    fun addTask(title: String) { w.exec("INSERT INTO task_def(title, sort) VALUES(?, ?)", arrayOf(title, 1000)) }
    fun removeTask(id: Int) { w.exec("UPDATE task_def SET active=0 WHERE id=?", arrayOf("$id")) }
}
