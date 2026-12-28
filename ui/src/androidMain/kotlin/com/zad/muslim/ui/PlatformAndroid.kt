package com.zad.muslim.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.zad.muslim.uikit.R
import com.zad.muslim.util.tr
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** مشاركة النص ونسخه (تستخدمها أيضاً شاشات أندرويد التي لم تُنقل بعد). */
object Share {
    fun text(ctx: Context, body: String) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "${com.zad.muslim.util.Arabic.quranForExport(body)}\n\n— من تطبيق منهل المسلم")
        ctx.startActivity(Intent.createChooser(i, "مشاركة").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun copy(ctx: Context, body: String) {
        val cm = ctx.getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("منهل المسلم", com.zad.muslim.util.Arabic.quranForExport(body)))
        Toast.makeText(ctx, "تم النسخ مع المصدر", Toast.LENGTH_SHORT).show()
    }
}

private class AndroidPlatform(private val ctx: Context) : ZadPlatform {
    override fun shareText(body: String) = Share.text(ctx, body)
    override fun copyText(body: String) = Share.copy(ctx, body)
    override fun vibrate(ms: Long) {
        val v = ctx.getSystemService(Vibrator::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }
    override val canShareImage = true
    override suspend fun renderShareCard(card: ShareCard): ImageBitmap? =
        withContext(Dispatchers.Default) { ShareImage.render(ctx, card).asImageBitmap() }
    override fun shareImage(image: ImageBitmap) = ShareImage.shareBitmap(ctx, image.asAndroidBitmap(), "— من تطبيق منهل المسلم")

    override fun shareRaw(text: String) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        ctx.startActivity(Intent.createChooser(i, "مشاركة").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun openEmail(address: String, subject: String) {
        val i = Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:$address")).putExtra(Intent.EXTRA_SUBJECT, subject)
        runCatching { ctx.startActivity(Intent.createChooser(i, tr("تواصل معنا", "Contact us")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { Toast.makeText(ctx, address, Toast.LENGTH_LONG).show() }
    }

    override fun shareTable(title: String, subtitle: String, heads: List<String>, rows: List<List<String>>, emphasized: Set<Int>) =
        TableImage.share(ctx, title, subtitle, heads, rows, emphasized)

    override fun toast(message: String, long: Boolean) = Toast.makeText(ctx, message, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
}

@Composable
actual fun rememberZadPlatform(): ZadPlatform {
    val ctx = LocalContext.current
    return remember(ctx) { AndroidPlatform(ctx) }
}

@Composable
actual fun logoPainter(): Painter = painterResource(R.drawable.ic_logo)

@Composable
actual fun isLandscapeScreen(): Boolean {
    // بعض الأجهزة (مثل vivo) قد تعطي قيوداً غير متوقعة للصفحة؛ نعتمد اتجاه الشاشة نفسه أيضاً
    val cfg = LocalConfiguration.current
    return cfg.orientation == Configuration.ORIENTATION_LANDSCAPE || cfg.screenWidthDp > cfg.screenHeightDp
}

actual val IoDispatcher: CoroutineDispatcher = Dispatchers.IO
