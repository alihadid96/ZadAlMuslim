package com.zad.muslim.data

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase

/** SQLiteDatabase نفسه الذي يستخدمه التطبيق، خلف واجهة SqlDb المشتركة. */
class AndroidSqlDb(private val db: SQLiteDatabase) : SqlDb {
    override fun <T> query(sql: String, args: Array<String>?, map: (SqlRow) -> T): List<T> =
        db.rawQuery(sql, args).use { c ->
            val row = CursorRow(c)
            buildList { while (c.moveToNext()) add(map(row)) }
        }

    override fun exec(sql: String, args: Array<Any?>) = db.execSQL(sql, args)

    override fun <T> transaction(block: () -> T): T {
        db.beginTransaction()
        try {
            val r = block()
            db.setTransactionSuccessful()
            return r
        } finally {
            db.endTransaction()
        }
    }

    private class CursorRow(private val c: Cursor) : SqlRow {
        override fun getInt(i: Int) = c.getInt(i)
        override fun getLong(i: Int) = c.getLong(i)
        override fun getDouble(i: Int) = c.getDouble(i)
        override fun getString(i: Int): String? = c.getString(i)
        override fun isNull(i: Int) = c.isNull(i)
    }
}
