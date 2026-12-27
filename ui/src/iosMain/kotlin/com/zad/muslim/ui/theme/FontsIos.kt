@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.zad.muslim.ui.theme

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.dataWithContentsOfFile
import platform.posix.memcpy

/** ملفات الخطوط نفسها التي في تطبيق أندرويد، منسوخة داخل حزمة تطبيق iOS. */
private fun fontBytes(name: String): ByteArray {
    val path = NSBundle.mainBundle.pathForResource(name, ofType = "ttf") ?: error("font $name.ttf not in bundle")
    val data = NSData.dataWithContentsOfFile(path) ?: error("cannot read $name.ttf")
    val out = ByteArray(data.length.toInt())
    if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
    return out
}

private fun font(name: String, weight: FontWeight = FontWeight.Normal) = Font(name, fontBytes(name), weight)

actual val Cairo: FontFamily = FontFamily(
    font("cairo_regular", FontWeight.Normal),
    font("cairo_semibold", FontWeight.SemiBold),
    font("cairo_bold", FontWeight.Bold),
)
actual val Naskh: FontFamily = FontFamily(font("naskh_regular", FontWeight.Normal), font("naskh_bold", FontWeight.Bold))
actual val QuranFont: FontFamily = FontFamily(font("hafs", FontWeight.Normal))
