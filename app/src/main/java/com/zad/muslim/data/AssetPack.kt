package com.zad.muslim.data

import android.content.Context
import org.tukaani.xz.XZInputStream
import java.io.BufferedInputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream

/** يفتح قاعدة بيانات مضمّنة: نسخة ‎.xz‎ (الأصغر) أولاً، ثم الاسم الخام أو ‎.gz‎ للتوافق. */
object AssetPack {
    fun open(ctx: Context, name: String): InputStream {
        val base = name.removeSuffix(".gz").removeSuffix(".xz")
        runCatching { ctx.assets.open("$base.xz") }.getOrNull()?.let { return XZInputStream(BufferedInputStream(it, 256 * 1024)) }
        runCatching { ctx.assets.open(base) }.getOrNull()?.let { return it }
        return GZIPInputStream(ctx.assets.open("$base.gz"), 64 * 1024)
    }
}
