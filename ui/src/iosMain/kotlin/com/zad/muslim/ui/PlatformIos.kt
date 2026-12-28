@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.zad.muslim.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.UIKit.UIPasteboard
import platform.UIKit.UIViewController

private fun topController(): UIViewController? {
    var c = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (c?.presentedViewController != null) c = c.presentedViewController
    return c
}

private class IosPlatform : ZadPlatform {
    override fun shareText(body: String) {
        val text = "${com.zad.muslim.util.Arabic.quranForExport(body)}\n\n— من تطبيق منهل المسلم"
        val vc = UIActivityViewController(activityItems = listOf(text), applicationActivities = null)
        topController()?.presentViewController(vc, animated = true, completion = null)
    }

    override fun copyText(body: String) {
        UIPasteboard.generalPasteboard.string = com.zad.muslim.util.Arabic.quranForExport(body)
    }

    override fun vibrate(ms: Long) {
        val style = if (ms >= 40) UIImpactFeedbackStyle.UIImpactFeedbackStyleMedium else UIImpactFeedbackStyle.UIImpactFeedbackStyleLight
        UIImpactFeedbackGenerator(style).impactOccurred()
    }

    // صورة المشاركة على iOS تأتي في مرحلة لاحقة؛ المشاركة والنسخ كنص متاحان الآن
    override val canShareImage = false
    override suspend fun renderShareCard(card: ShareCard): ImageBitmap? = null
    override fun shareImage(image: ImageBitmap) {}

    private fun present(items: List<Any>) {
        val vc = UIActivityViewController(activityItems = items, applicationActivities = null)
        topController()?.presentViewController(vc, animated = true, completion = null)
    }

    override fun shareRaw(text: String) = present(listOf(text))

    override fun openEmail(address: String, subject: String) {
        val q = com.zad.muslim.util.urlEncode(subject)
        val url = platform.Foundation.NSURL.URLWithString("mailto:$address?subject=$q") ?: return
        UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any>(), completionHandler = null)
    }

    override fun toast(message: String, long: Boolean) {
        val alert = platform.UIKit.UIAlertController.alertControllerWithTitle(null, message = message, preferredStyle = platform.UIKit.UIAlertControllerStyleAlert)
        topController()?.presentViewController(alert, animated = true, completion = null)
        platform.darwin.dispatch_after(
            platform.darwin.dispatch_time(platform.darwin.DISPATCH_TIME_NOW, (if (long) 3_000_000_000L else 1_500_000_000L)),
            platform.darwin.dispatch_get_main_queue(),
        ) { alert.dismissViewControllerAnimated(true, completion = null) }
    }

    // الجدول نصاً حتى تُضاف مشاركة الصور على iOS
    override fun shareTable(title: String, subtitle: String, heads: List<String>, rows: List<List<String>>, emphasized: Set<Int>) =
        present(listOf(buildString {
            append(title).append('\n').append(subtitle).append("\n\n")
            append(heads.joinToString(" | ")).append('\n')
            rows.forEach { append(it.joinToString(" | ")).append('\n') }
            append("\n— من تطبيق منهل المسلم")
        }))
}

@Composable
actual fun rememberZadPlatform(): ZadPlatform = remember { IosPlatform() }

/** الشعار نفسه (ic_logo.xml في أندرويد) مرسوماً من مسارات الملف ذاتها. */
private val LogoVector: ImageVector by lazy {
    val gold = SolidColor(Color(0xFFD4B062))
    fun nodes(d: String) = PathParser().parsePathString(d).toNodes()
    ImageVector.Builder("logo", 96.dp, 96.dp, 108f, 108f).apply {
        addGroup(pivotX = 54f, pivotY = 54f, scaleX = 1.5f, scaleY = 1.5f)
        addPath(nodes("M36,63 L36,46 C36,35 44,28.5 54,23 C64,28.5 72,35 72,46 L72,63"), fill = null, stroke = gold,
            strokeLineWidth = 3.6f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        addPath(nodes("M54,33 C58.5,39.5 62.5,44.5 62.5,50 A8.5,8.5 0 0 1 45.5,50 C45.5,44.5 49.5,39.5 54,33 Z"), fill = gold)
        addPath(nodes("M52.6,71 C46,66.6 38.5,65.4 29,67.2 L29,81.5 C38.5,79.8 46,80.8 52.6,85.2 Z"), fill = gold)
        addPath(nodes("M55.4,71 C62,66.6 69.5,65.4 79,67.2 L79,81.5 C69.5,79.8 62,80.8 55.4,85.2 Z"), fill = gold)
        clearGroup()
    }.build()
}

@Composable
actual fun logoPainter(): Painter = rememberVectorPainter(LogoVector)

@Composable
actual fun isLandscapeScreen(): Boolean {
    val size = LocalWindowInfo.current.containerSize
    return size.width > size.height
}

actual val IoDispatcher: CoroutineDispatcher = Dispatchers.IO
