package com.zad.muslim.notify

import com.zad.muslim.data.Occasions
import com.zad.muslim.util.of
import com.zad.muslim.util.toGregorianJava
import com.zad.muslim.util.isRamadan
import com.zad.muslim.util.forDate
import com.zad.muslim.util.dayNotesRepo
import com.zad.muslim.util.time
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
import com.zad.muslim.util.Hijri
import com.zad.muslim.widget.ZadWidget
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * جدولة التنبيهات محلياً عبر AlarmManager. تُعاد الجدولة بعد كل تنبيه، وبعد إعادة تشغيل الهاتف،
 * وعند تغيير الوقت/المنطقة الزمنية، وعند تغيير الإعدادات.
 */
object Alarms {
    // معرّفات قنوات جديدة لأن إعداد الاهتزاز لا يتغير في القنوات المنشأة سابقاً
    const val CH_PRAYER = "prayer_v2"
    /** إشعار صامت يهتز ويُنقل إلى الساعات الذكية عند تشغيل الأذان بالصوت */
    const val CH_PRAYER_SILENT = "prayer_watch"
    private val VIBRATION = longArrayOf(0, 600, 250, 600, 250, 900)
    const val CH_AZKAR = "azkar"
    const val CH_REMIND = "remind_v2"
    private const val EXTRA_KIND = "kind"
    private const val EXTRA_KEY = "key"

    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        listOf("prayer", "remind").forEach { runCatching { nm.deleteNotificationChannel(it) } }
        nm.createNotificationChannel(NotificationChannel(CH_PRAYER, "مواقيت الصلاة", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "تنبيه عند دخول وقت الصلاة أو قبله"; enableVibration(true); vibrationPattern = VIBRATION
        })
        nm.createNotificationChannel(NotificationChannel(CH_PRAYER_SILENT, "تنبيه الصلاة مع الأذان (للساعة الذكية)", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "إشعار بلا صوت يرافق الأذان ليصل إلى الساعة الذكية"; setSound(null, null); enableVibration(true); vibrationPattern = VIBRATION
        })
        nm.createNotificationChannel(NotificationChannel(CH_AZKAR, "تذكير الأذكار", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "أذكار الصباح والمساء" })
        nm.createNotificationChannel(NotificationChannel(CH_REMIND, "التذكيرات", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "التذكير قبل خروج وقت الصلاة، وتذكير زكاة الفطر"; enableVibration(true); vibrationPattern = VIBRATION
        })
        AdhanService.ensureChannel(ctx)
        SilentMode.ensureChannel(ctx)
    }

    private fun pi(ctx: Context, req: Int, kind: String, key: String): PendingIntent {
        val i = Intent(ctx, AlarmReceiver::class.java).putExtra(EXTRA_KIND, kind).putExtra(EXTRA_KEY, key)
        return PendingIntent.getBroadcast(ctx, req, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /**
     * [clock] = منبّه الأذان: يُجدول كـ «منبّه ساعة» (setAlarmClock) فيوقظ الهاتف في الدقيقة نفسها حتى في وضع
     * توفير الطاقة العميق (Doze)، ولا يخضع لحدّ «مرة كل ٩ دقائق» الذي كان يؤخّر الأذان أحياناً.
     */
    private fun set(ctx: Context, at: ZonedDateTime, pending: PendingIntent, clock: Boolean = false) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        // حماية عامة: أي موعد في الماضي يُؤجَّل ٣٠ ثانية على الأقل، فلا يمكن أن تتكوّن حلقة إيقاظ متكررة
        val ms = maxOf(at.toInstant().toEpochMilli(), System.currentTimeMillis() + 30_000)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (exact && clock) {
            val show = PendingIntent.getActivity(ctx, 73, Intent(ctx, com.zad.muslim.ui.MainActivity::class.java).putExtra("open", "prayer")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            if (runCatching { am.setAlarmClock(AlarmManager.AlarmClockInfo(ms, show), pending) }.isSuccess) return
        }
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pending)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pending)
    }

    /** هل يستثني النظام التطبيق من تحسين البطارية؟ (إن لم يكن، قد تؤخّر بعض الهواتف التنبيهات) */
    fun batteryUnrestricted(ctx: Context): Boolean =
        ctx.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)

    fun canExact(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** نهاية وقت كل صلاة: الفجر إلى الشروق، والظهر إلى العصر، والعصر إلى المغرب، والمغرب إلى العشاء، والعشاء إلى منتصف الليل. */
    private fun endOf(pr: Prayer, d: com.zad.muslim.prayer.DayTimes, next: com.zad.muslim.prayer.DayTimes): ZonedDateTime? = when (pr) {
        Prayer.FAJR -> d[Prayer.SUNRISE]
        Prayer.DHUHR -> d[Prayer.ASR]
        Prayer.ASR -> d[Prayer.MAGHRIB]
        Prayer.MAGHRIB -> d[Prayer.ISHA]
        Prayer.ISHA -> d[Prayer.MAGHRIB].plusSeconds(java.time.Duration.between(d[Prayer.MAGHRIB], next[Prayer.FAJR]).seconds / 2)
        Prayer.SUNRISE -> null
    }

    /** موعد تذكير زكاة الفطر: قبل عيد الفطر بيومين (الساعة العاشرة صباحاً) بحسب التقويم الهجري في التطبيق. */
    fun zakatFitrAt(p: com.zad.muslim.data.ZadPrefs, zone: java.time.ZoneId, now: ZonedDateTime = ZonedDateTime.now(zone)): ZonedDateTime {
        val h = Hijri.of(now.toLocalDate(), p.hijriAdjust)
        var y = h.year
        while (true) {
            val eid = Hijri.toGregorianJava(y, 10, 1, p.hijriAdjust)
            val at = eid.minusDays(2).atTime(10, 0).atZone(zone)
            if (at.isAfter(now)) return at
            y++
        }
    }

    fun scheduleAll(ctx: Context) {
        val p = Prefs(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java)
        // إلغاء القديم
        Prayer.values().forEachIndexed { i, pr ->
            am.cancel(pi(ctx, 100 + i, "prayer", pr.key)); am.cancel(pi(ctx, 200 + i, "pre", pr.key)); am.cancel(pi(ctx, 500 + i, "end", pr.key))
        }
        am.cancel(pi(ctx, 300, "azkar", "morning")); am.cancel(pi(ctx, 301, "azkar", "evening"))
        am.cancel(pi(ctx, 400, "widget", "tick")); am.cancel(pi(ctx, 600, "zakat_fitr", "fitr"))
        am.cancel(pi(ctx, 700, "daynote", "day")); am.cancel(pi(ctx, 701, "suhoor", "fajr"))

        val zone = PrayerRepo.zone(p)
        val now = ZonedDateTime.now(zone)
        if (PrayerRepo.hasLocation(ctx)) {
            val today = PrayerRepo.day(ctx, now.toLocalDate())
            val tomorrow = PrayerRepo.day(ctx, now.toLocalDate().plusDays(1))
            val after = PrayerRepo.day(ctx, now.toLocalDate().plusDays(2))
            val alertsOn = p.adhanMode != "off"
            Prayer.values().forEachIndexed { i, pr ->
                if (alertsOn && p.prayerAlert(pr.key)) {
                    val t = today[pr].let { if (it.isAfter(now)) it else tomorrow[pr] }
                    set(ctx, t, pi(ctx, 100 + i, "prayer", pr.key), clock = true)
                    if (p.preAlertMin > 0 && pr != Prayer.SUNRISE) {
                        val pre = t.minusMinutes(p.preAlertMin.toLong()).let { if (it.isAfter(now)) it else tomorrow[pr].minusMinutes(p.preAlertMin.toLong()) }
                        set(ctx, pre, pi(ctx, 200 + i, "pre", pr.key))
                    }
                }
                // تذكير قبل خروج الوقت بنصف ساعة (مستقل عن الأذان، متوقف افتراضياً)
                if (p.endReminder && pr != Prayer.SUNRISE) {
                    val r1 = endOf(pr, today, tomorrow)?.minusMinutes(30)
                    val r2 = endOf(pr, tomorrow, after)?.minusMinutes(30)
                    val r = when {
                        r1 != null && r1.isAfter(now) && r1.isAfter(today[pr]) -> r1
                        r2 != null && r2.isAfter(tomorrow[pr]) -> r2
                        else -> null
                    }
                    if (r != null) set(ctx, r, pi(ctx, 500 + i, "end", pr.key))
                }
            }
            // تذكير السحور في رمضان: قبل أذان الفجر بالدقائق المختارة (متوقف افتراضياً)
            if (p.suhoorMin > 0) {
                val cand = listOf(today, tomorrow, after).map { it[Prayer.FAJR].minusMinutes(p.suhoorMin.toLong()) to it.date }
                    .firstOrNull { (t, d) -> t.isAfter(now) && Occasions.isRamadan(d, p.hijriAdjust) }
                if (cand != null) set(ctx, cand.first, pi(ctx, 701, "suhoor", "fajr"))
                else {
                    // خارج رمضان: نوقظ التطبيق مرة يومياً ليعيد الجدولة عند دخول الشهر
                    set(ctx, LocalDate.now(zone).plusDays(1).atStartOfDay(zone).plusHours(1), pi(ctx, 701, "suhoor", "check"))
                }
            }
            // الوضع الصامت وقت الصلاة (متوقف افتراضياً)
            runCatching { SilentMode.schedule(ctx, today, tomorrow, now) }
            // تحديث الويدجت عند كل صلاة
            // (لا يقل عن دقيقة من الآن، حتى لا يتكرر التنبيه في حلقة إن جاء الوقت المحسوب في الماضي)
            val (_, nextAt) = PrayerRepo.next(ctx)
            set(ctx, maxOf(nextAt.plusSeconds(5), now.plusMinutes(1)), pi(ctx, 400, "widget", "tick"))
        }
        fun daily(min: Int): ZonedDateTime {
            val t = LocalDate.now(zone).atStartOfDay(zone).plusMinutes(min.toLong())
            return if (t.isAfter(now)) t else t.plusDays(1)
        }
        if (p.azkarMorningOn) set(ctx, daily(p.azkarMorningMin), pi(ctx, 300, "azkar", "morning"))
        if (p.azkarEveningOn) set(ctx, daily(p.azkarEveningMin), pi(ctx, 301, "azkar", "evening"))
        // تذكير اليوم (الجمعة والأعياد والأيام الفاضلة): متوقف افتراضياً، الساعة التاسعة صباحاً
        if (p.dayNotesNotify) set(ctx, daily(9 * 60), pi(ctx, 700, "daynote", "day"))
        // تذكير زكاة الفطر: دائم (لا يُعطَّل من الإعدادات)، بلا مقادير لأنها تتبع بلد المستخدم
        runCatching { set(ctx, zakatFitrAt(p, zone, now), pi(ctx, 600, "zakat_fitr", "fitr")) }
    }

    fun handle(ctx: Context, kind: String, key: String) {
        val p = Prefs(ctx)
        val en = p.lang == "en"
        fun t(ar: String, e: String) = if (en) e else ar
        when (kind) {
            "prayer" -> {
                val pr = Prayer.values().firstOrNull { it.key == key } ?: return
                val title = if (pr == Prayer.SUNRISE) t("وقت الشروق", "Sunrise") else t("حان الآن وقت صلاة ${pr.ar}", "It is time for ${pr.en} prayer")
                val playing = p.adhanMode == "sound" && pr != Prayer.SUNRISE && AdhanService.start(ctx, title, p.locName, pr.key)
                // مع الأذان: إشعار عادي صامت يهتز، فتنقله ساعات Samsung وHuawei (إشعار تشغيل الأذان لا تنقله أغلب الساعات)
                notify(ctx, 10 + pr.ordinal, if (playing) CH_PRAYER_SILENT else CH_PRAYER, title, p.locName, "prayer", stopAdhan = playing)
            }
            "pre" -> {
                val pr = Prayer.values().firstOrNull { it.key == key } ?: return
                notify(ctx, 20 + pr.ordinal, CH_PRAYER, t("بقي ${p.preAlertMin} دقيقة على صلاة ${pr.ar}", "${p.preAlertMin} minutes until ${pr.en}"), p.locName, "prayer")
            }
            "end" -> {
                val pr = Prayer.values().firstOrNull { it.key == key } ?: return
                notify(ctx, 40 + pr.ordinal, CH_REMIND, t("تذكير: بقي نصف ساعة على خروج وقت صلاة ${pr.ar}", "Reminder: 30 minutes left for ${pr.en} prayer"),
                    t("إن لم تكن صليت بعد", "If you have not prayed yet"), "prayer")
            }
            "zakat_fitr" -> notify(ctx, 60, CH_REMIND, t("تذكير بزكاة الفطر", "Zakat al-Fitr reminder"),
                t("عيد الفطر بعد يومين بإذن الله. «وكانوا يعطون قبل الفطر بيوم أو يومين» (صحيح البخاري ١٥١١). مقدارها وما يُخرج منها بحسب ما تحدده الجهة الشرعية في بلدك.",
                    "Eid al-Fitr is in two days, in sha Allah. Pay Zakat al-Fitr before the Eid prayer; the amount follows the religious authority in your country."),
                "route:topics/fiqh")
            "daynote" -> {
                val occ = Occasions.forDate(LocalDate.now(PrayerRepo.zone(p)), p.hijriAdjust)
                if (occ.isNotEmpty()) {
                    val notes = dayNotesRepo(ctx)
                    val first = occ.first()
                    val titles = occ.flatMap { notes.forOccasion(it) }.map { it.title }.distinct().take(4)
                    val head = if (Occasions.isEid(first)) t("عيدكم مبارك – ${first.ar}", "Eid Mubarak – ${first.en}") else t(first.ar, first.en)
                    notify(ctx, 70, CH_REMIND, head, titles.joinToString(" • "), "route:home")
                }
            }
            "suhoor" -> if (key == "fajr") {
                val fajr = runCatching { PrayerRepo.day(ctx, LocalDate.now(PrayerRepo.zone(p)).let { d -> if (ZonedDateTime.now(PrayerRepo.zone(p)).isAfter(PrayerRepo.day(ctx, d)[Prayer.FAJR])) d.plusDays(1) else d })[Prayer.FAJR] }.getOrNull()
                notify(ctx, 71, CH_REMIND, t("تذكير السحور", "Suhoor reminder"),
                    if (fajr != null) t("أذان الفجر الساعة ${com.zad.muslim.util.TimeFmt.time(fajr)}", "Fajr at ${com.zad.muslim.util.TimeFmt.time(fajr)}") else "", "route:imsakiya")
            }
            "azkar" -> {
                val morning = key == "morning"
                notify(ctx, if (morning) 31 else 32, CH_AZKAR, if (morning) t("أذكار الصباح", "Morning adhkar") else t("أذكار المساء", "Evening adhkar"),
                    t("اضغط لفتح الأذكار مع العدّاد", "Tap to open the adhkar with counter"), if (morning) "azkar_morning" else "azkar_evening")
            }
        }
        ZadWidget.updateAll(ctx)
        scheduleAll(ctx)
    }

    private fun notify(ctx: Context, id: Int, channel: String, title: String, text: String, deeplink: String, stopAdhan: Boolean = false) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(ctx, id, Intent(ctx, MainActivity::class.java).putExtra("open", deeplink).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_stat_zad)
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setColor(0xFF0E3B2E.toInt())
            .setAutoCancel(true).setContentIntent(open)
            .apply {
                if (stopAdhan) {
                    // زر يظهر على الهاتف والساعة لإيقاف الأذان
                    val stop = PendingIntent.getService(ctx, 72, Intent(ctx, AdhanService::class.java).setAction(AdhanService.ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
                    addAction(0, if (Prefs(ctx).lang == "en") "Stop adhan" else "إيقاف الأذان", stop)
                    setDeleteIntent(stop)
                }
            }
            .setCategory(if (channel == CH_PRAYER || channel == CH_PRAYER_SILENT) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .build()
        NotificationManagerCompat.from(ctx).notify(id, n)
    }

    internal fun extras(i: Intent) = (i.getStringExtra(EXTRA_KIND) ?: "") to (i.getStringExtra(EXTRA_KEY) ?: "")
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val (kind, key) = Alarms.extras(intent)
        if (kind == "widget") { ZadWidget.updateAll(context); Alarms.scheduleAll(context); return }
        // تغيير وضع الرنين يتم داخل خدمة أمامية قصيرة (شرط Android 17)، وهي تعيد الجدولة بعد التنفيذ
        if (kind == "silent_on") { SilentService.run(context, "on", key); return }
        if (kind == "silent_off") { SilentService.run(context, "off", key); return }
        Alarms.handle(context, kind, key)
    }
}

class BootReceiver : BroadcastReceiver() {
    private companion object {
        val SYSTEM_ACTIONS = setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, "android.intent.action.QUICKBOOT_POWERON",
            android.app.AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED)
    }
    override fun onReceive(context: Context, intent: Intent) {
        // المستقبِل مُصدَّر لأجل أحداث النظام؛ نتجاهل أي بث آخر يرسله تطبيق غريب
        if (intent.action !in SYSTEM_ACTIONS) return
        Alarms.channels(context)
        Alarms.scheduleAll(context)
        ZadWidget.updateAll(context)
    }
}
