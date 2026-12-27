package com.zad.muslim.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * بيانات المستخدم الشخصية — منفصلة تماماً عن قاعدة النصوص الشرعية.
 * الاستعلامات في ZadUserData المشترك؛ هنا ما يخص أندرويد: ملف zad_user.db والنسخ الاحتياطي.
 */
class UserDb private constructor(private val helper: Helper) : ZadUserData({ AndroidSqlDb(helper.writableDatabase) }) {

    class Helper(ctx: Context) : SQLiteOpenHelper(ctx, "zad_user.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) = create(AndroidSqlDb(db))
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
    }

    companion object {
        @Volatile private var inst: UserDb? = null
        fun get(ctx: Context): UserDb = inst ?: synchronized(this) { inst ?: UserDb(Helper(ctx.applicationContext)).also { inst = it } }
        fun today(): String = LocalDate.now().toString()
    }

    private val raw: SQLiteDatabase get() = helper.writableDatabase

    /** آخر n يوماً: عدد الأقسام المكتملة في كل يوم. */
    fun azkarHistory(days: Int = 7): List<Pair<LocalDate, Int>> {
        val now = LocalDate.now()
        return (days - 1 downTo 0).map { i -> val d = now.minusDays(i.toLong()); d to groupsDoneCount(d.toString()) }
    }

    fun pagesHistory(days: Int = 7): List<Pair<LocalDate, Int>> {
        val now = LocalDate.now()
        return (days - 1 downTo 0).map { i -> val d = now.minusDays(i.toLong()); d to pagesRead(d.toString()) }
    }

    // ---- backup
    private val tables = listOf("favorite", "bookmark", "note", "zikr_progress", "zikr_group_done", "page_read", "task_def", "task_done", "history")

    fun exportJson(prefs: ZadPrefs): String {
        val root = JSONObject().put("app", "zad-al-muslim").put("format", 1).put("exported", System.currentTimeMillis())
        val data = JSONObject()
        for (t in tables) {
            val arr = JSONArray()
            raw.rawQuery("SELECT * FROM $t", null).use { c ->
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
        root.put("tables", data).put("prefs", (prefs as Prefs).exportJson())
        return root.toString(2)
    }

    fun importJson(json: String, prefs: ZadPrefs) {
        val root = JSONObject(json)
        require(root.optString("app") == "zad-al-muslim") { "ملف غير صالح" }
        val data = root.getJSONObject("tables")
        raw.beginTransaction()
        try {
            for (t in tables) {
                if (!data.has(t)) continue
                // أسماء الأعمدة تُقبل من بنية الجدول الفعلية فقط (الملف قد يكون مصنوعاً)
                val cols = raw.rawQuery("PRAGMA table_info($t)", null).use { c -> buildSet { while (c.moveToNext()) add(c.getString(1)) } }
                val arr = data.getJSONArray(t)
                require(arr.length() <= 200_000) { "ملف غير صالح" }
                raw.delete(t, null, null)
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
                    if (cv.size() > 0) raw.insertWithOnConflict(t, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                }
            }
            raw.setTransactionSuccessful()
        } finally { raw.endTransaction() }
        root.optJSONObject("prefs")?.let { (prefs as Prefs).importJson(it) }
    }
}
