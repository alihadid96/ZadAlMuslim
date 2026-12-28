package com.zad.muslim.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.FileProvider
import java.io.File

/** يرسم جدولاً (الإمساكية) صورةً ويشاركها، دون إنترنت. الأعمدة من اليمين إلى اليسار، والعمود الأول أعرض. */
object TableImage {
    fun share(ctx: Context, title: String, city: String, heads: List<String>, rows: List<List<String>>, emphasized: Set<Int>) {
        val w = 1080; val rowH = 58; val top = 230; val h = top + rowH * (rows.size + 1) + 90
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        c.drawColor(0xFFFBF7EE.toInt())
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT }
        p.color = 0xFF0E3B2E.toInt(); p.textSize = 54f; p.typeface = Typeface.DEFAULT_BOLD
        c.drawText(title, w / 2f, 90f, p)
        p.textSize = 34f; p.typeface = Typeface.DEFAULT; p.color = 0xFF8A6A22.toInt()
        c.drawText(city, w / 2f, 145f, p)
        val weights = heads.mapIndexed { i, _ -> if (i == 0) 1.6f else 1f }
        val total = weights.sum(); val margin = 30f; val usable = w - 2 * margin
        fun colX(i: Int): Float { var x = w - margin; for (k in 0 until i) x -= usable * weights[k] / total; return x - usable * weights[i] / total / 2 }
        p.color = 0xFF0E3B2E.toInt(); c.drawRect(margin, top.toFloat(), w - margin, (top + rowH).toFloat(), p)
        p.textSize = 30f; p.typeface = Typeface.DEFAULT_BOLD
        heads.forEachIndexed { i, s -> p.color = if (i in emphasized) 0xFFC9A24B.toInt() else 0xFFFBF7EE.toInt(); c.drawText(s, colX(i), top + rowH * 0.65f, p) }
        rows.forEachIndexed { r, vals ->
            val y = top + rowH * (r + 1)
            p.color = if (r % 2 == 0) 0xFFFFFCF6.toInt() else 0xFFF3ECDD.toInt(); c.drawRect(margin, y.toFloat(), w - margin, (y + rowH).toFloat(), p)
            p.textSize = if (vals.size > 6) 26f else 28f
            vals.forEachIndexed { i, s ->
                val em = i in emphasized
                p.typeface = if (em) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                p.color = if (em) 0xFF0E3B2E.toInt() else 0xFF1C2520.toInt()
                c.drawText(s, colX(i), y + rowH * 0.64f, p)
            }
        }
        p.textSize = 26f; p.typeface = Typeface.DEFAULT; p.color = 0xFF55605A.toInt()
        c.drawText("منهل المسلم", w / 2f, h - 40f, p)
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, "imsakiya.png"); f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val i = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(i, "مشاركة").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
