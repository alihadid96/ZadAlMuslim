package com.zad.muslim.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import kotlinx.coroutines.CoroutineDispatcher

/**
 * ما تحتاجه الشاشات المشتركة من النظام: المشاركة والنسخ والاهتزاز وصورة المشاركة.
 * أندرويد: الكود نفسه الذي كان في الشاشات (Intent و ClipboardManager و Vibrator). iOS: ما يقابلها.
 */
interface ZadPlatform {
    /** مشاركة نص (يُضاف إليه سطر «من تطبيق منهل المسلم» كما كان). */
    fun shareText(body: String)
    /** نسخ النص مع رسالة «تم النسخ مع المصدر». */
    fun copyText(body: String)
    fun vibrate(ms: Long)
    /** هل يمكن مشاركة البطاقة كصورة على هذا النظام. */
    val canShareImage: Boolean
    suspend fun renderShareCard(card: ShareCard): ImageBitmap?
    fun shareImage(image: ImageBitmap)
}

val LocalPlatform = staticCompositionLocalOf<ZadPlatform> { error("no platform") }

@Composable
expect fun rememberZadPlatform(): ZadPlatform

/** شعار التطبيق (القوس والقطرة فوق الكتاب). */
@Composable
expect fun logoPainter(): Painter

/** هل الشاشة بالعرض (يُستخدم في صفحة المصحف). */
@Composable
expect fun isLandscapeScreen(): Boolean

/** خيط القراءة من قواعد البيانات (Dispatchers.IO). */
expect val IoDispatcher: CoroutineDispatcher

/**
 * أجزاء لم تُنقل بعد إلى الكود المشترك: يملؤها تطبيق أندرويد بالشاشات الحالية،
 * وتبقى على iOS بقيمها الافتراضية حتى تُنقل.
 */
object AppHooks {
    /** تبويب «الكتب الستة» في شاشة الحديث (مكتبة الحديث). */
    var libraryHome: @Composable (Nav) -> Unit = { ComingSoon() }

    /** تفسير ابن كثير: هل فُعّل، وتفعيله (يُستدعى على خيط القراءة ويُبلغ بالتقدم). */
    var ibnKathirReady: () -> Boolean = { false }
    var installIbnKathir: ((Float) -> Unit) -> Unit = { }
}

/** مكان شاشة لم تُنقل بعد إلى هذا النظام. */
@Composable
fun ComingSoon(title: String = "قريباً") {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        EmptyState("$title\nهذا القسم قيد النقل إلى نسخة iOS")
    }
}
