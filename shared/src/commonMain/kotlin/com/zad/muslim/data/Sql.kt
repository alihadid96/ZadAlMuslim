package com.zad.muslim.data

/**
 * واجهة صغيرة لقراءة SQLite من الكود المشترك.
 * أندرويد: SQLiteDatabase نفسه كما كان (AndroidSqlDb). iOS: مشغّل SQLite المضمّن (IosSqlDb).
 */
interface SqlRow {
    fun getInt(i: Int): Int
    fun getLong(i: Int): Long
    fun getString(i: Int): String?
    fun isNull(i: Int): Boolean
}

interface SqlDb {
    /** ينفّذ استعلام قراءة ويحوّل كل صف عبر [map]؛ المعاملات نصية كما في rawQuery. */
    fun <T> query(sql: String, args: Array<String>? = null, map: (SqlRow) -> T): List<T>
}
