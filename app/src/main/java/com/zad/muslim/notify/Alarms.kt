package com.zad.muslim.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.zad.muslim.R
import com.zad.muslim.data.Prefs
import com.zad.muslim.prayer.Prayer
import com.zad.muslim.prayer.PrayerRepo
import com.zad.muslim.ui.MainActivity
import com.zad.muslim.widget.ZadWidget
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * جدولة التنبيهات محلياً عبر AlarmManager. تُعاد الجدولة بعد كل تنبيه، وبعد إعادة تشغيل الهاتف،
 * وعند تغيير الوقت/المنطقة الزمنية، وعند تغيير الإعدادات.
 */
object Alarms {
    const val CH_PRAYER = "prayer"
    const val CH_AZKAR = "azkar"
    private const val EXTRA_KIND = "kind"
    private const val EXTRA_KEY = "key"

    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_PRAYER, "مواقيت الصلاة", NotificationManager.IMPORTANCE_HIGH).apply { description = "تنبيه عند دخول وقت الصلاة أو قبله" })
        nm.createNotificationChannel(NotificationChannel(CH_AZKAR, "تذكير الأذكار", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "أذكار الصباح والمساء" })
    }

    private fun pi(ctx: Context, req: Int, kind: String, key: String): PendingIntent {
        val i = Intent(ctx, AlarmReceiver::class.java).putExtra(EXTRA_KIND, kind).putExtra(EXTRA_KEY, key)
        return PendingIntent.getBroadcast(ctx, req, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun set(ctx: Context, at: ZonedDateTime, pending: PendingIntent) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val ms = at.toInstant().toEpochMilli()
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pending)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pending)
    }

    fun canExact(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun scheduleAll(ctx: Context) {
        val p = Prefs(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java)
        // إلغاء القديم
        Prayer.values().forEachIndexed { i, pr ->
            am.cancel(pi(ctx, 100 + i, "prayer", pr.key)); am.cancel(pi(ctx, 200 + i, "pre", pr.key))
        }
        am.cancel(pi(ctx, 300, "azkar", "morning")); am.cancel(pi(ctx, 301, "azkar", "evening"))
        am.cancel(pi(ctx, 400, "widget", "tick"))

        if (PrayerRepo.hasLocation(ctx)) {
            val zone = PrayerRepo.zone(p)
            val now = ZonedDateTime.now(zone)
            val today = PrayerRepo.day(ctx, now.toLocalDate())
            val tomorrow = PrayerRepo.day(ctx, now.toLocalDate().plusDays(1))
            Prayer.values().forEachIndexed { i, pr ->
                if (!p.prayerAlert(pr.key)) return@forEachIndexed
                val t = today[pr].let { if (it.isAfter(now)) it else tomorrow[pr] }
                set(ctx, t, pi(ctx, 100 + i, "prayer", pr.key))
                if (p.preAlertMin > 0 && pr != Prayer.SUNRISE) {
                    val pre = t.minusMinutes(p.preAlertMin.toLong()).let { if (it.isAfter(now)) it else tomorrow[pr].minusMinutes(p.preAlertMin.toLong()) }
                    set(ctx, pre, pi(ctx, 200 + i, "pre", pr.key))
                }
            }
            // تحديث الويدجت عند كل صلاة
            val (_, nextAt) = PrayerRepo.next(ctx)
            set(ctx, nextAt.plusSeconds(5), pi(ctx, 400, "widget", "tick"))
        }
        val zone = PrayerRepo.zone(p)
        val now = ZonedDateTime.now(zone)
        fun daily(min: Int): ZonedDateTime {
            val t = LocalDate.now(zone).atStartOfDay(zone).plusMinutes(min.toLong())
            return if (t.isAfter(now)) t else t.plusDays(1)
        }
        if (p.azkarMorningOn) set(ctx, daily(p.azkarMorningMin), pi(ctx, 300, "azkar", "morning"))
        if (p.azkarEveningOn) set(ctx, daily(p.azkarEveningMin), pi(ctx, 301, "azkar", "evening"))
    }

    fun handle(ctx: Context, kind: String, key: String) {
        val p = Prefs(ctx)
        when (kind) {
            "prayer" -> {
                val pr = Prayer.values().firstOrNull { it.key == key } ?: return
                val title = if (pr == Prayer.SUNRISE) "وقت الشروق" else "حان الآن وقت صلاة ${pr.ar}"
                notify(ctx, 10 + pr.ordinal, CH_PRAYER, title, p.locName, "prayer")
            }
            "pre" -> {
                val pr = Prayer.values().firstOrNull { it.key == key } ?: return
                notify(ctx, 20 + pr.ordinal, CH_PRAYER, "بقي ${p.preAlertMin} دقيقة على صلاة ${pr.ar}", p.locName, "prayer")
            }
            "azkar" -> {
                val morning = key == "morning"
                notify(ctx, if (morning) 31 else 32, CH_AZKAR, if (morning) "أذكار الصباح" else "أذكار المساء", "اضغط لفتح الأذكار مع العدّاد", if (morning) "azkar_morning" else "azkar_evening")
            }
        }
        ZadWidget.updateAll(ctx)
        scheduleAll(ctx)
    }

    private fun notify(ctx: Context, id: Int, channel: String, title: String, text: String, deeplink: String) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(ctx, id, Intent(ctx, MainActivity::class.java).putExtra("open", deeplink).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_stat_zad)
            .setContentTitle(title).setContentText(text)
            .setColor(0xFF0E3B2E.toInt())
            .setAutoCancel(true).setContentIntent(open)
            .setCategory(if (channel == CH_PRAYER) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .build()
        NotificationManagerCompat.from(ctx).notify(id, n)
    }

    internal fun extras(i: Intent) = (i.getStringExtra(EXTRA_KIND) ?: "") to (i.getStringExtra(EXTRA_KEY) ?: "")
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val (kind, key) = Alarms.extras(intent)
        if (kind == "widget") { ZadWidget.updateAll(context); Alarms.scheduleAll(context); return }
        Alarms.handle(context, kind, key)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Alarms.channels(context)
        Alarms.scheduleAll(context)
        ZadWidget.updateAll(context)
    }
}
