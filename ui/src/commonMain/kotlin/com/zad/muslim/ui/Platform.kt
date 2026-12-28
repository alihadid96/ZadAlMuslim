package com.zad.muslim.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
    /** مشاركة نص كما هو (دون سطر المصدر). */
    fun shareRaw(text: String)
    /** فتح تطبيق البريد برسالة جديدة. */
    fun openEmail(address: String, subject: String)
    /** مشاركة جدول (مثل الإمساكية) صورةً؛ [emphasized] أرقام الأعمدة المميزة. */
    fun shareTable(title: String, subtitle: String, heads: List<String>, rows: List<List<String>>, emphasized: Set<Int>)
    /** رسالة قصيرة عابرة. */
    fun toast(message: String, long: Boolean = false)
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
    /** تفسير ابن كثير: هل فُعّل، وتفعيله (يُستدعى على خيط القراءة ويُبلغ بالتقدم). */
    var ibnKathirReady: () -> Boolean = { false }
    var installIbnKathir: ((Float) -> Unit) -> Unit = { }

    /** بعد تغيير المواقيت أو التنبيهات: إعادة جدولة الأذان والتذكيرات، وتحديث الويدجت. */
    var scheduleAlarms: () -> Unit = { }
    var updateWidgets: () -> Unit = { }

    /** بطاقة «ليصل الأذان في وقته» (إذن المنبّهات الدقيقة والبطارية في أندرويد). */
    var adhanOnTimeCard: @Composable () -> Unit = { }

    /** معاينة صوت الأذان في الإعدادات (رقم الصوت، أو -2 لأذان الفجر)، وإيقافها. */
    var playAdhanPreview: (Int) -> Unit = { }
    var stopAdhanPreview: () -> Unit = { }

    /** تشغيل الأذان رغم الوضع الصامت (أندرويد فقط؛ iOS يحترم زر الصامت دائماً). */
    var adhanInSilentSupported = false

    /** قسم «الوضع الصامت وقت الصلاة» (أندرويد فقط: يحتاج إذن «عدم الإزعاج»). */
    var silentSection: (@Composable (com.zad.muslim.data.ZadPrefs, () -> Unit) -> Unit)? = null

    /** تفسير ابن كثير: هل يمكن إزالته لتوفير المساحة (أندرويد)، وإزالته. */
    var ibnKathirRemovable = false
    var removeIbnKathir: () -> Unit = { }

    /** تحديث المحتوى الموقّع من الإنترنت (أندرويد)، أو null إن لم يتوفر. */
    var contentUpdater: ContentUpdaterHook? = null

    /** النسخ الاحتياطي: النص الكامل للتصدير، والاستعادة منه. */
    var exportBackup: () -> String = { "" }
    var importBackup: (String) -> Unit = { }
}

/** تحديث المحتوى: التحقق من إصدار أحدث، ثم تنزيله وتثبيته. */
interface ContentUpdaterHook {
    class Info(val version: Int, val notes: String, val raw: Any)
    fun check(): Info?
    fun install(info: Info, onProgress: (Float) -> Unit)
}

/** حفظ ملف النسخة الاحتياطية في مكان يختاره المستخدم، ثم [onDone] بالنجاح أو برسالة الخطأ. */
@Composable
expect fun rememberBackupExporter(onDone: (error: String?) -> Unit): (fileName: String, content: String) -> Unit

/** اختيار ملف نسخة احتياطية وقراءة نصه. */
@Composable
expect fun rememberBackupImporter(onText: (String) -> Unit, onError: (String) -> Unit): () -> Unit

/** هل يلزم زر «منح إذن الإشعارات» في الإعدادات. */
expect val showNotificationPermissionButton: Boolean

/** طلب إذن الإشعارات إن لزم، ثم [onDone]. */
@Composable
expect fun rememberNotificationPermission(onDone: () -> Unit): () -> Unit

/** تحديد الموقع الحالي: يطلب الإذن، ثم [onSearching] أثناء البحث، ثم [onResult] (null إن تعذّر)، أو [onDenied]. */
@Composable
expect fun rememberLocationRequester(onSearching: () -> Unit, onDenied: () -> Unit, onResult: (Pair<Double, Double>?) -> Unit): () -> Unit

/** البوصلة: الاتجاه من الشمال الجغرافي (بعد تصحيح الانحراف المغناطيسي)، أو غير متاحة. */
class CompassState(val available: Boolean) {
    var azimuth by mutableFloatStateOf(0f)
    var lowAccuracy by mutableStateOf(false)
}

@Composable
expect fun rememberCompass(lat: Double, lng: Double): CompassState

/** عدد بخانات عشرية ثابتة، وعدد صحيح بفواصل الآلاف (بتنسيق النظام نفسه). */
expect fun formatFixed(x: Double, decimals: Int): String
expect fun formatGrouped(n: Int): String

/** مكان شاشة لم تُنقل بعد إلى هذا النظام. */
@Composable
fun ComingSoon(title: String = "قريباً") {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        EmptyState("$title\nهذا القسم قيد النقل إلى نسخة iOS")
    }
}
