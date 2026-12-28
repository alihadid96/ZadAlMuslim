package com.zad.muslim.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File

/**
 * المكتبة الحديثية (الكتب الستة كاملة) — قاعدة مستقلة للقراءة فقط مع فهرس بحث FTS4.
 * تُفك من أصول التطبيق عند أول فتح، ويمكن استبدالها بإصدار أحدث دون المساس ببيانات المستخدم
 * (المفضلة تُحفظ بمعرّف الرواية الثابت uid).
 */
object HadithLibDb {
    const val BUNDLED_VERSION = 2
    private const val ASSET = "hadith_library.db"
    private const val SHARH_ASSET = "hadith_sharh.db"
    @Volatile private var db: SQLiteDatabase? = null
    @Volatile private var sharh: SQLiteDatabase? = null

    private fun file(ctx: Context) = File(ctx.noBackupFilesDir, "hadith_library.db")
    private fun sharhFile(ctx: Context) = File(ctx.noBackupFilesDir, "hadith_sharh.db")

    fun ready(ctx: Context): Boolean = file(ctx).exists() && Prefs(ctx).sp.getInt("hadith_lib_version", 0) >= BUNDLED_VERSION
    fun sharhReady(ctx: Context): Boolean = sharhFile(ctx).let { it.exists() && it.length() > 1_000_000 }

    fun install(ctx: Context, onProgress: (Float) -> Unit) {
        extract(ctx, ASSET, file(ctx), 69_000_000L, onProgress)
        Prefs(ctx).sp.edit().putInt("hadith_lib_version", BUNDLED_VERSION).apply()
        synchronized(this) { db?.close(); db = null }
    }

    fun installSharh(ctx: Context, onProgress: (Float) -> Unit) = extract(ctx, SHARH_ASSET, sharhFile(ctx), 105_000_000L, onProgress)
    fun removeSharh(ctx: Context) { synchronized(this) { sharh?.close(); sharh = null }; sharhFile(ctx).delete() }

    @Synchronized
    fun get(ctx: Context): SQLiteDatabase {
        db?.let { if (it.isOpen) return it }
        if (!ready(ctx)) install(ctx) {}
        return SQLiteDatabase.openDatabase(file(ctx).path, null, SQLiteDatabase.OPEN_READONLY).also { db = it }
    }

    @Synchronized
    fun sharhDb(ctx: Context): SQLiteDatabase? {
        sharh?.let { if (it.isOpen) return it }
        if (!sharhReady(ctx)) return null
        return SQLiteDatabase.openDatabase(sharhFile(ctx).path, null, SQLiteDatabase.OPEN_READONLY).also { sharh = it }
    }

    private fun extract(ctx: Context, asset: String, out: File, expected: Long, onProgress: (Float) -> Unit) {
        val tmp = File(out.path + ".part")
        out.parentFile?.mkdirs()
        val stream = AssetPack.open(ctx, asset)
        stream.use { input ->
            tmp.outputStream().use { o ->
                val buf = ByteArray(256 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    o.write(buf, 0, n); total += n
                    onProgress((total.toFloat() / expected).coerceAtMost(0.99f))
                }
            }
        }
        if (out.exists()) out.delete()
        tmp.renameTo(out)
        onProgress(1f)
    }
}

/** المكتبة من قاعدة أندرويد المفكوكة (تُفك عند أول استخدام). */
fun HadithLib(ctx: Context) = HadithLib({ AndroidSqlDb(HadithLibDb.get(ctx)) }, { HadithLibDb.sharhDb(ctx)?.let { AndroidSqlDb(it) } })
