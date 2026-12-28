package com.zad.muslim.data

/**
 * واجهة صغيرة لـ SQLite من الكود المشترك.
 * أندرويد: SQLiteDatabase نفسه كما كان (AndroidSqlDb). iOS: مشغّل SQLite المضمّن (IosSqlDb).
 */
interface SqlRow {
    fun getInt(i: Int): Int
    fun getLong(i: Int): Long
    fun getDouble(i: Int): Double
    fun getString(i: Int): String?
    fun isNull(i: Int): Boolean
}

interface SqlDb {
    /** ينفّذ استعلام قراءة ويحوّل كل صف عبر [map]؛ المعاملات نصية كما في rawQuery. */
    fun <T> query(sql: String, args: Array<String>? = null, map: (SqlRow) -> T): List<T>

    /** أمر كتابة (INSERT/UPDATE/DELETE/CREATE)؛ المعاملات: String أو Int أو Long أو Double أو null. */
    fun exec(sql: String, args: Array<Any?> = emptyArray()) {
        throw UnsupportedOperationException("read-only database")
    }

    /** كل صفوف جدول بأسماء أعمدتها (للنسخ الاحتياطي): القيم Long أو Double أو String أو null. */
    fun dump(table: String): List<Map<String, Any?>> = throw UnsupportedOperationException("dump")

    /** ينفّذ [block] داخل معاملة واحدة (تُلغى كلها عند أي استثناء). */
    fun <T> transaction(block: () -> T): T = block()
}

/** أول عمود من أول صف كعدد صحيح (للاستعلامات من نوع count و EXISTS)، أو null إن لم توجد صفوف. */
fun SqlDb.firstInt(sql: String, args: Array<String>? = null): Int? = query(sql, args) { it.getInt(0) }.firstOrNull()
