package com.zad.muslim.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

/**
 * تحديث حزمة المحتوى عند توفر الإنترنت وبطلب من المستخدم فقط.
 * يقرأ content.json من آخر إصدار في المستودع، ويتحقق من SHA-256 قبل الاستبدال.
 */
object ContentUpdater {
    const val MANIFEST = "https://github.com/alihadid96/zadalmuslim/releases/latest/download/content.json"

    data class Info(val version: Int, val url: String, val sha256: String, val notes: String)

    private fun open(url: String): HttpURLConnection {
        var u = URL(url)
        repeat(5) {
            val c = u.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 15000; c.readTimeout = 30000
            val code = c.responseCode
            if (code in 300..399) { u = URL(u, c.getHeaderField("Location")); c.disconnect() } else return c
        }
        error("too many redirects")
    }

    fun check(): Info? {
        val c = open(MANIFEST)
        if (c.responseCode != 200) return null
        val o = JSONObject(c.inputStream.bufferedReader().readText())
        return Info(o.getInt("version"), o.getString("url"), o.getString("sha256"), o.optString("notes"))
    }

    fun install(ctx: Context, info: Info, onProgress: (Float) -> Unit) {
        val gz = File(ctx.cacheDir, "content.db.gz")
        val c = open(info.url)
        val total = c.contentLengthLong.takeIf { it > 0 } ?: 3_000_000L
        val md = MessageDigest.getInstance("SHA-256")
        c.inputStream.use { input -> gz.outputStream().use { out ->
            val buf = ByteArray(64 * 1024); var n: Int; var got = 0L
            while (input.read(buf).also { n = it } > 0) { out.write(buf, 0, n); md.update(buf, 0, n); got += n; onProgress(got.toFloat() / total * 0.8f) }
        } }
        val hex = md.digest().joinToString("") { "%02x".format(it) }
        require(hex.equals(info.sha256, true)) { "فشل التحقق من سلامة الملف" }
        val tmp = File(ctx.noBackupFilesDir, "zad_content.new")
        GZIPInputStream(gz.inputStream()).use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
        gz.delete()
        // تحقق بنيوي سريع قبل الاستبدال
        android.database.sqlite.SQLiteDatabase.openDatabase(tmp.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use { d ->
            d.rawQuery("SELECT count(*) FROM ayah", null).use { cur -> cur.moveToFirst(); require(cur.getInt(0) == 6236) { "حزمة غير مكتملة" } }
        }
        val target = ContentDb.file(ctx)
        target.delete(); tmp.renameTo(target)
        Prefs(ctx).contentVersion = info.version
        ContentDb.reopen(ctx)
        onProgress(1f)
    }
}
