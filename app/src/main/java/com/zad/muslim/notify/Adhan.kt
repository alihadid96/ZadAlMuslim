package com.zad.muslim.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.zad.muslim.R
import com.zad.muslim.data.Prefs
import com.zad.muslim.ui.MainActivity

/** أصوات الأذان المضمّنة (المصدر مسجّل في «المصادر والتراخيص»). */
data class AdhanVoice(val res: Int, val ar: String, val en: String)

object Adhan {
    val voices = listOf(
        AdhanVoice(R.raw.adhan_makkah, "الحرم المكي – الشيخ علي أحمد ملا", "Makkah – Sheikh Ali Ahmad Mulla"),
        AdhanVoice(R.raw.adhan_madinah, "الحرم المدني – المدينة المنورة", "Al-Masjid an-Nabawi – Madinah"),
        AdhanVoice(R.raw.adhan_aqsa, "المسجد الأقصى – الشيخ ناجي قزاز", "Al-Aqsa – Sheikh Naji Qazzaz"),
        AdhanVoice(R.raw.adhan_alafasy, "الشيخ مشاري راشد العفاسي", "Sheikh Mishary Alafasy"),
        AdhanVoice(R.raw.adhan_abdulbasit, "الشيخ عبد الباسط عبد الصمد", "Sheikh Abdul Basit Abdus Samad"),
        AdhanVoice(R.raw.adhan_minshawi, "الشيخ محمد صديق المنشاوي", "Sheikh Muhammad Siddiq al-Minshawi"),
        AdhanVoice(R.raw.adhan_hussary, "الشيخ محمود خليل الحصري", "Sheikh Mahmoud Khalil al-Hussary"),
        AdhanVoice(R.raw.adhan_qatami, "الشيخ ناصر القطامي", "Sheikh Nasser al-Qatami"),
    )

    /** أذان الفجر (فيه «الصلاة خير من النوم») – الحرم المكي؛ يُشغَّل في الفجر إذا فعّله المستخدم. */
    val fajrVoice = AdhanVoice(R.raw.adhan_fajr_makkah, "أذان الفجر – الحرم المكي", "Fajr adhan – Makkah")

    /** الصوت الذي يُشغَّل لصلاة معيّنة. */
    fun voiceFor(ctx: Context, prayerKey: String?): AdhanVoice {
        val p = com.zad.muslim.data.Prefs(ctx)
        return if (prayerKey == "fajr" && p.fajrAdhan) fajrVoice else voice(p.adhanVoice)
    }

    fun voice(i: Int) = voices[i.coerceIn(0, voices.lastIndex)]

    // معاينة الصوت من الإعدادات
    private var preview: MediaPlayer? = null

    fun playPreview(ctx: Context, index: Int) = playPreviewOf(ctx, voice(index))

    fun playPreviewOf(ctx: Context, v: AdhanVoice) {
        stopPreview()
        preview = MediaPlayer.create(ctx, v.res)?.apply { setOnCompletionListener { stopPreview() }; start() }
    }

    fun stopPreview() {
        preview?.runCatching { stop(); release() }
        preview = null
    }

    val isPreviewing get() = preview != null
}

/**
 * خدمة أمامية قصيرة تشغّل الأذان عند دخول الوقت (إذا اختار المستخدم «الأذان بالصوت»).
 * تتوقف عند انتهاء التسجيل أو بالضغط على «إيقاف» في الإشعار.
 */
class AdhanService : Service() {
    private var player: MediaPlayer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopAll(); return START_NOT_STICKY }
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: getString(R.string.app_name)
        val text = intent?.getStringExtra(EXTRA_TEXT) ?: ""
        val en = Prefs(this).lang == "en"
        ensureChannel(this)
        val open = PendingIntent.getActivity(this, 70, Intent(this, MainActivity::class.java).putExtra("open", "prayer")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this, 71, Intent(this, AdhanService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val n: Notification = NotificationCompat.Builder(this, CH_ADHAN)
            .setSmallIcon(R.drawable.ic_stat_zad)
            .setContentTitle(title).setContentText(text)
            .setColor(0xFF0E3B2E.toInt())
            .setContentIntent(open)
            .setDeleteIntent(stop)
            .addAction(0, if (en) "Stop" else "إيقاف الأذان", stop)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setLocalOnly(true) // إشعار التحكم بالأذان يبقى على الهاتف؛ الساعة يصلها إشعار الصلاة العادي
            .build()
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        ServiceCompat.startForeground(this, 77, n, type)
        player?.runCatching { stop(); release() }
        val voice = Adhan.voiceFor(this, intent?.getStringExtra(EXTRA_PRAYER))
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                val afd = resources.openRawResourceFd(voice.res)
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length); afd.close()
                setOnCompletionListener { stopAll() }
                setOnErrorListener { _, _, _ -> stopAll(); true }
                prepare(); start()
            }
        }.getOrNull()
        if (player == null) stopAll()
        return START_NOT_STICKY
    }

    private fun stopAll() {
        player?.runCatching { stop(); release() }
        player = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    override fun onDestroy() { player?.runCatching { release() }; player = null; super.onDestroy() }

    companion object {
        const val CH_ADHAN = "adhan"
        const val ACTION_STOP = "com.zad.muslim.STOP_ADHAN"
        const val EXTRA_TITLE = "title"
        const val EXTRA_TEXT = "text"
        const val EXTRA_PRAYER = "prayer"

        fun ensureChannel(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            // قناة صامتة: الصوت يأتي من المشغّل نفسه لا من الإشعار
            nm.createNotificationChannel(NotificationChannel(CH_ADHAN, "الأذان", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "تشغيل الأذان عند دخول وقت الصلاة"; setSound(null, null)
            })
        }

        /** يحاول تشغيل الأذان؛ يعيد false إن منع النظام بدء الخدمة (فيُكتفى بالإشعار). */
        fun start(ctx: Context, title: String, text: String, prayerKey: String? = null): Boolean {
            val am = ctx.getSystemService(AudioManager::class.java)
            // احترام الوضع الصامت/الاهتزاز إلا إذا اختار المستخدم تشغيل الأذان فيه
            if (am.ringerMode != AudioManager.RINGER_MODE_NORMAL && !com.zad.muslim.data.Prefs(ctx).adhanInSilent) return false
            return runCatching {
                val i = Intent(ctx, AdhanService::class.java).putExtra(EXTRA_TITLE, title).putExtra(EXTRA_TEXT, text).putExtra(EXTRA_PRAYER, prayerKey)
                androidx.core.content.ContextCompat.startForegroundService(ctx, i)
                true
            }.getOrDefault(false)
        }
    }
}
