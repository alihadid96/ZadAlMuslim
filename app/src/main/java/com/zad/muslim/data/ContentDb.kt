package com.zad.muslim.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * قاعدة المحتوى الشرعي للقراءة فقط. تُفك من assets عند أول تشغيل (أو عند تحديث التطبيق بنسخة محتوى أحدث)،
 * ويمكن استبدالها بحزمة محتوى أحدث مُنزّلة (ContentUpdater).
 */
object ContentDb {
    const val BUNDLED_VERSION = 6
    private const val ASSET = "zad.db.gz"
    private const val IK_ASSET = "ibnkathir.db.gz"

    @Volatile private var db: SQLiteDatabase? = null
    @Volatile private var ik: SQLiteDatabase? = null

    fun file(ctx: Context): File = File(ctx.noBackupFilesDir, "zad_content.db")
    fun ibnKathirFile(ctx: Context): File = File(ctx.noBackupFilesDir, "ibnkathir.db")

    @Synchronized
    fun get(ctx: Context): SQLiteDatabase {
        db?.let { if (it.isOpen) return it }
        val f = file(ctx)
        val prefs = Prefs(ctx)
        if (!f.exists() || prefs.contentVersion < BUNDLED_VERSION) {
            extract(ctx, ASSET, f)
            prefs.contentVersion = BUNDLED_VERSION
        }
        val opened = SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY)
        db = opened
        return opened
    }

    /** يُستدعى بعد استبدال الملف بحزمة محدثة. */
    @Synchronized
    fun reopen(ctx: Context) {
        db?.close(); db = null; get(ctx)
    }

    fun ibnKathirReady(ctx: Context) = ibnKathirFile(ctx).let { it.exists() && it.length() > 1_000_000 }

    /** فك حزمة تفسير ابن كثير المضمّنة (≈90MB بعد الفك) عند الطلب فقط. */
    fun installIbnKathir(ctx: Context, onProgress: (Float) -> Unit = {}) {
        val out = ibnKathirFile(ctx)
        extract(ctx, IK_ASSET, out, expected = 93_000_000L, onProgress = onProgress)
    }

    fun removeIbnKathir(ctx: Context) {
        ik?.close(); ik = null; ibnKathirFile(ctx).delete()
    }

    @Synchronized
    fun ibnKathir(ctx: Context): SQLiteDatabase? {
        ik?.let { if (it.isOpen) return it }
        if (!ibnKathirReady(ctx)) return null
        return SQLiteDatabase.openDatabase(ibnKathirFile(ctx).path, null, SQLiteDatabase.OPEN_READONLY).also { ik = it }
    }

    private fun extract(ctx: Context, asset: String, out: File, expected: Long = 16_000_000L, onProgress: (Float) -> Unit = {}) {
        val tmp = File(out.path + ".part")
        out.parentFile?.mkdirs()
        // ملاحظة: أداة بناء Android تفك أصول ‎.gz‎ وتحذف الامتداد داخل APK (مع إبقائها مضغوطة بـ deflate)،
        // لذا نجرب الاسم بدون ‎.gz‎ أولاً ثم النسخة المضغوطة.
        val raw = asset.removeSuffix(".gz")
        val stream = runCatching { ctx.assets.open(raw) }.getOrNull() ?: GZIPInputStream(ctx.assets.open(asset), 64 * 1024)
        stream.use { input ->
            tmp.outputStream().use { o ->
                val buf = ByteArray(128 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    o.write(buf, 0, n)
                    total += n
                    onProgress((total.toFloat() / expected).coerceAtMost(0.99f))
                }
            }
        }
        if (out.exists()) out.delete()
        tmp.renameTo(out)
        onProgress(1f)
    }
}
