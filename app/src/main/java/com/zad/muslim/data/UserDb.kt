package com.zad.muslim.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** بيانات المستخدم الشخصية — منفصلة تماماً عن قاعدة النصوص الشرعية. */
class UserDb private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "zad_user.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE favorite(kind TEXT, item_id TEXT, title TEXT, created INTEGER, PRIMARY KEY(kind, item_id))")
        db.execSQL("CREATE TABLE bookmark(ayah_id INTEGER PRIMARY KEY, label TEXT, created INTEGER)")
        db.execSQL("CREATE TABLE note(ayah_id INTEGER PRIMARY KEY, text TEXT, updated INTEGER)")
        db.execSQL("CREATE TABLE zikr_progress(day TEXT, zikr_id INTEGER, count INTEGER, PRIMARY KEY(day, zikr_id))")
        db.execSQL("CREATE TABLE zikr_group_done(day TEXT, group_id INTEGER, PRIMARY KEY(day, group_id))")
        db.execSQL("CREATE TABLE page_read(day TEXT, page INTEGER, PRIMARY KEY(day, page))")
        db.execSQL("CREATE TABLE task_def(id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT, active INTEGER DEFAULT 1, sort INTEGER)")
        db.execSQL("CREATE TABLE task_done(day TEXT, task_id INTEGER, PRIMARY KEY(day, task_id))")
        db.execSQL("CREATE TABLE history(kind TEXT, item_id TEXT, title TEXT, at INTEGER, PRIMARY KEY(kind, item_id))")
        val defaults = listOf("صلاة الفجر في وقتها", "صلاة الظهر في وقتها", "صلاة العصر في وقتها", "صلاة المغرب في وقتها",
            "صلاة العشاء في وقتها", "أذكار الصباح", "أذكار المساء", "الورد القرآني", "السنن الرواتب", "صلاة الوتر")
        defaults.forEachIndexed { i, t -> db.insert("task_def", null, ContentValues().apply { put("title", t); put("sort", i) }) }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    companion object {
        @Volatile private var inst: UserDb? = null
        fun get(ctx: Context): UserDb = inst ?: synchronized(this) { inst ?: UserDb(ctx.applicationContext).also { inst = it } }
        fun today(): String = LocalDate.now().toString()
    }

    private val w get() = writableDatabase

    // ---- favorites
    fun isFav(kind: String, id: String) = w.rawQuery("SELECT 1 FROM favorite WHERE kind=? AND item_id=?", arrayOf(kind, id)).use { it.moveToFirst() }
    fun toggleFav(kind: String, id: String, title: String): Boolean {
        return if (isFav(kind, id)) { w.delete("favorite", "kind=? AND item_id=?", arrayOf(kind, id)); false }
        else { w.insert("favorite", null, ContentValues().apply { put("kind", kind); put("item_id", id); put("title", title); put("created", System.currentTimeMillis()) }); true }
    }
    data class Fav(val kind: String, val id: String, val title: String)
    fun favorites(): List<Fav> = w.rawQuery("SELECT kind,item_id,title FROM favorite ORDER BY created DESC", null).use { c ->
        buildList { while (c.moveToNext()) add(Fav(c.getString(0), c.getString(1), c.getString(2))) }
    }

    // ---- bookmarks & notes
    fun isBookmarked(ayahId: Int) = w.rawQuery("SELECT 1 FROM bookmark WHERE ayah_id=?", arrayOf("$ayahId")).use { it.moveToFirst() }
    fun toggleBookmark(ayahId: Int, label: String): Boolean {
        return if (isBookmarked(ayahId)) { w.delete("bookmark", "ayah_id=?", arrayOf("$ayahId")); false }
        else { w.insertWithOnConflict("bookmark", null, ContentValues().apply { put("ayah_id", ayahId); put("label", label); put("created", System.currentTimeMillis()) }, SQLiteDatabase.CONFLICT_REPLACE); true }
    }
    fun bookmarks(): List<Pair<Int, String>> = w.rawQuery("SELECT ayah_id,label FROM bookmark ORDER BY created DESC", null).use { c ->
        buildList { while (c.moveToNext()) add(c.getInt(0) to c.getString(1)) }
    }
    fun note(ayahId: Int): String? = w.rawQuery("SELECT text FROM note WHERE ayah_id=?", arrayOf("$ayahId")).use { if (it.moveToFirst()) it.getString(0) else null }
    fun setNote(ayahId: Int, text: String) {
        if (text.isBlank()) w.delete("note", "ayah_id=?", arrayOf("$ayahId"))
        else w.insertWithOnConflict("note", null, ContentValues().apply { put("ayah_id", ayahId); put("text", text); put("updated", System.currentTimeMillis()) }, SQLiteDatabase.CONFLICT_REPLACE)
    }
    fun notes(): List<Pair<Int, String>> = w.rawQuery("SELECT ayah_id,text FROM note ORDER BY updated DESC", null).use { c ->
        buildList { while (c.moveToNext()) add(c.getInt(0) to c.getString(1)) }
    }

    // ---- azkar progress (يُعاد الضبط يومياً لأن المفتاح هو تاريخ اليوم)
    fun zikrCounts(day: String = today()): Map<Int, Int> = w.rawQuery("SELECT zikr_id,count FROM zikr_progress WHERE day=?", arrayOf(day)).use { c ->
        buildMap { while (c.moveToNext()) put(c.getInt(0), c.getInt(1)) }
    }
    fun setZikrCount(zikrId: Int, count: Int, day: String = today()) {
        w.insertWithOnConflict("zikr_progress", null, ContentValues().apply { put("day", day); put("zikr_id", zikrId); put("count", count) }, SQLiteDatabase.CONFLICT_REPLACE)
    }
    fun resetGroup(ids: List<Int>, day: String = today()) {
        if (ids.isEmpty()) return
        w.delete("zikr_progress", "day=? AND zikr_id IN (${ids.joinToString(",")})", arrayOf(day))
    }
    fun setGroupDone(groupId: Int, done: Boolean, day: String = today()) {
        if (done) w.insertWithOnConflict("zikr_group_done", null, ContentValues().apply { put("day", day); put("group_id", groupId) }, SQLiteDatabase.CONFLICT_IGNORE)
        else w.delete("zikr_group_done", "day=? AND group_id=?", arrayOf(day, "$groupId"))
    }
    fun groupsDone(day: String = today()): Set<Int> = w.rawQuery("SELECT group_id FROM zikr_group_done WHERE day=?", arrayOf(day)).use { c ->
        buildSet { while (c.moveToNext()) add(c.getInt(0)) }
    }
    /** آخر n يوماً: عدد الأقسام المكتملة في كل يوم. */
    fun azkarHistory(days: Int = 7): List<Pair<LocalDate, Int>> {
        val now = LocalDate.now()
        return (days - 1 downTo 0).map { i ->
            val d = now.minusDays(i.toLong())
            d to w.rawQuery("SELECT count(*) FROM zikr_group_done WHERE day=?", arrayOf(d.toString())).use { it.moveToFirst(); it.getInt(0) }
        }
    }

    // ---- reading
    fun markPage(page: Int, day: String = today()) {
        w.insertWithOnConflict("page_read", null, ContentValues().apply { put("day", day); put("page", page) }, SQLiteDatabase.CONFLICT_IGNORE)
    }
    fun pagesRead(day: String = today()): Int = w.rawQuery("SELECT count(*) FROM page_read WHERE day=?", arrayOf(day)).use { it.moveToFirst(); it.getInt(0) }
    fun pagesHistory(days: Int = 7): List<Pair<LocalDate, Int>> {
        val now = LocalDate.now()
        return (days - 1 downTo 0).map { i -> val d = now.minusDays(i.toLong()); d to pagesRead(d.toString()) }
    }

    fun addHistory(kind: String, id: String, title: String) {
        w.insertWithOnConflict("history", null, ContentValues().apply { put("kind", kind); put("item_id", id); put("title", title); put("at", System.currentTimeMillis()) }, SQLiteDatabase.CONFLICT_REPLACE)
    }
    fun history(limit: Int = 30): List<Fav> = w.rawQuery("SELECT kind,item_id,title FROM history ORDER BY at DESC LIMIT $limit", null).use { c ->
        buildList { while (c.moveToNext()) add(Fav(c.getString(0), c.getString(1), c.getString(2))) }
    }

    // ---- daily tasks
    data class Task(val id: Int, val title: String, val done: Boolean)
    fun tasks(day: String = today()): List<Task> = w.rawQuery(
        "SELECT d.id, d.title, EXISTS(SELECT 1 FROM task_done t WHERE t.day=? AND t.task_id=d.id) FROM task_def d WHERE d.active=1 ORDER BY d.sort, d.id", arrayOf(day)
    ).use { c -> buildList { while (c.moveToNext()) add(Task(c.getInt(0), c.getString(1), c.getInt(2) == 1)) } }
    fun toggleTask(id: Int, day: String = today()) {
        val done = w.rawQuery("SELECT 1 FROM task_done WHERE day=? AND task_id=?", arrayOf(day, "$id")).use { it.moveToFirst() }
        if (done) w.delete("task_done", "day=? AND task_id=?", arrayOf(day, "$id"))
        else w.insert("task_done", null, ContentValues().apply { put("day", day); put("task_id", id) })
    }
    fun addTask(title: String) { w.insert("task_def", null, ContentValues().apply { put("title", title); put("sort", 1000) }) }
    fun removeTask(id: Int) { w.update("task_def", ContentValues().apply { put("active", 0) }, "id=?", arrayOf("$id")) }

    // ---- backup
    private val tables = listOf("favorite", "bookmark", "note", "zikr_progress", "zikr_group_done", "page_read", "task_def", "task_done", "history")

    fun exportJson(prefs: Prefs): String {
        val root = JSONObject().put("app", "zad-al-muslim").put("format", 1).put("exported", System.currentTimeMillis())
        val data = JSONObject()
        for (t in tables) {
            val arr = JSONArray()
            w.rawQuery("SELECT * FROM $t", null).use { c ->
                while (c.moveToNext()) {
                    val o = JSONObject()
                    for (i in 0 until c.columnCount) when (c.getType(i)) {
                        android.database.Cursor.FIELD_TYPE_INTEGER -> o.put(c.getColumnName(i), c.getLong(i))
                        android.database.Cursor.FIELD_TYPE_NULL -> o.put(c.getColumnName(i), JSONObject.NULL)
                        else -> o.put(c.getColumnName(i), c.getString(i))
                    }
                    arr.put(o)
                }
            }
            data.put(t, arr)
        }
        root.put("tables", data).put("prefs", prefs.exportJson())
        return root.toString(2)
    }

    fun importJson(json: String, prefs: Prefs) {
        val root = JSONObject(json)
        require(root.optString("app") == "zad-al-muslim") { "ملف غير صالح" }
        val data = root.getJSONObject("tables")
        w.beginTransaction()
        try {
            for (t in tables) {
                if (!data.has(t)) continue
                // أسماء الأعمدة تُقبل من بنية الجدول الفعلية فقط (الملف قد يكون مصنوعاً)
                val cols = w.rawQuery("PRAGMA table_info($t)", null).use { c -> buildSet { while (c.moveToNext()) add(c.getString(1)) } }
                val arr = data.getJSONArray(t)
                require(arr.length() <= 200_000) { "ملف غير صالح" }
                w.delete(t, null, null)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val cv = ContentValues()
                    for (k in o.keys()) {
                        if (k !in cols) continue
                        when (val v = o.get(k)) {
                            is Number -> cv.put(k, v.toLong())
                            JSONObject.NULL -> cv.putNull(k)
                            is String -> cv.put(k, v.take(100_000))
                            else -> Unit
                        }
                    }
                    if (cv.size() > 0) w.insertWithOnConflict(t, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                }
            }
            w.setTransactionSuccessful()
        } finally { w.endTransaction() }
        root.optJSONObject("prefs")?.let { prefs.importJson(it) }
    }
}
