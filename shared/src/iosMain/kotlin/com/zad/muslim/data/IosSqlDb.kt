package com.zad.muslim.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import platform.Foundation.NSRecursiveLock

/** SQLite على iOS عبر المشغّل المضمّن، خلف واجهة SqlDb نفسها. القفل يمنع استخدام الاتصال من خيطين معاً. */
class IosSqlDb(path: String) : SqlDb {
    private val conn: SQLiteConnection = BundledSQLiteDriver().open(path)
    private val lock = NSRecursiveLock()

    private inline fun <T> locked(block: () -> T): T {
        lock.lock()
        try { return block() } finally { lock.unlock() }
    }

    override fun <T> query(sql: String, args: Array<String>?, map: (SqlRow) -> T): List<T> = locked {
        val st = conn.prepare(sql)
        try {
            args?.forEachIndexed { i, a -> st.bindText(i + 1, a) }
            val row = StatementRow(st)
            val out = ArrayList<T>()
            while (st.step()) out.add(map(row))
            out
        } finally {
            st.close()
        }
    }

    override fun exec(sql: String, args: Array<Any?>): Unit = locked {
        val st = conn.prepare(sql)
        try {
            args.forEachIndexed { i, a ->
                when (a) {
                    null -> st.bindNull(i + 1)
                    is Int -> st.bindLong(i + 1, a.toLong())
                    is Long -> st.bindLong(i + 1, a)
                    is Boolean -> st.bindLong(i + 1, if (a) 1 else 0)
                    is Double -> st.bindDouble(i + 1, a)
                    is Float -> st.bindDouble(i + 1, a.toDouble())
                    else -> st.bindText(i + 1, a.toString())
                }
            }
            st.step()
        } finally {
            st.close()
        }
    }

    private var depth = 0

    override fun <T> transaction(block: () -> T): T = locked {
        if (depth > 0) return@locked block()
        conn.execSQL("BEGIN IMMEDIATE")
        depth++
        try {
            val r = block()
            conn.execSQL("COMMIT")
            r
        } catch (e: Throwable) {
            runCatching { conn.execSQL("ROLLBACK") }
            throw e
        } finally {
            depth--
        }
    }

    fun close() = conn.close()

    private class StatementRow(private val st: SQLiteStatement) : SqlRow {
        override fun getInt(i: Int) = st.getLong(i).toInt()
        override fun getLong(i: Int) = st.getLong(i)
        override fun getDouble(i: Int) = st.getDouble(i)
        override fun getString(i: Int): String? = if (st.isNull(i)) null else st.getText(i)
        override fun isNull(i: Int) = st.isNull(i)
    }
}
