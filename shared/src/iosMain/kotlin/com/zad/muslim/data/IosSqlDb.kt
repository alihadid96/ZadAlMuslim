package com.zad.muslim.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver

/** قراءة SQLite على iOS عبر المشغّل المضمّن، خلف واجهة SqlDb نفسها. الاتصال يُستخدم من خيط واحد. */
class IosSqlDb(path: String) : SqlDb {
    private val conn: SQLiteConnection = BundledSQLiteDriver().open(path)

    override fun <T> query(sql: String, args: Array<String>?, map: (SqlRow) -> T): List<T> {
        val st = conn.prepare(sql)
        try {
            args?.forEachIndexed { i, a -> st.bindText(i + 1, a) }
            val row = StatementRow(st)
            val out = ArrayList<T>()
            while (st.step()) out.add(map(row))
            return out
        } finally {
            st.close()
        }
    }

    fun close() = conn.close()

    private class StatementRow(private val st: SQLiteStatement) : SqlRow {
        override fun getInt(i: Int) = st.getLong(i).toInt()
        override fun getLong(i: Int) = st.getLong(i)
        override fun getString(i: Int): String? = if (st.isNull(i)) null else st.getText(i)
        override fun isNull(i: Int) = st.isNull(i)
    }
}
