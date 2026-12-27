package com.zad.muslim.notify

import com.zad.muslim.util.time
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.zad.muslim.R
import com.zad.muslim.data.Prefs
import com.zad.muslim.prayer.DayTimes
import com.zad.muslim.prayer.Prayer
import com.zad.muslim.prayer.PrayerRepo
import com.zad.muslim.ui.MainActivity
import com.zad.muslim.util.TimeFmt
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZonedDateTime

/**
 * الوضع الصامت وقت الصلاة: يحوّل الهاتف إلى الاهتزاز (أو الصامت) بعد الأذان بدقائق يحددها المستخدم،
 * ولمدة يحددها، ثم يعيده كما كان. لا يغيّر شيئاً إن كان المستخدم قد وضع هاتفه على الصامت بنفسه،
 * ولا يعيد الصوت إن غيّر المستخدم الوضع يدوياً أثناء المدة.
 */
object SilentMode {
    const val CH = "silent_mode"
    private const val NOTIF_ID = 90
    private const val REQ_ON = 800      // 800..805 لكل صلاة
    private const val REQ_OFF = 810
    private const val K_PREV = "silent_state_prev"
    private const val K_SET = "silent_state_set"
    private const val K_UNTIL = "silent_state_until"
    private const val K_PRAYER = "silent_state_prayer"
    private const val K_SKIP = "silent_state_skip"
    private const val K_MECH = "silent_state_mech"
    const val K_FAILED = "silent_state_failed"

    /** آخر محاولة لم تغيّر وضع الهاتف (يُعرض تنبيه في الإعدادات). */
    fun lastFailed(ctx: Context) = Prefs(ctx).sp.getBoolean(K_FAILED, false)

    /** ينتظر قليلاً حتى يطبّق النظام التغيير ثم يقرأ الوضع الفعلي. */
    private fun settled(audio: AudioManager): Int {
        repeat(6) { if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return audio.ringerMode; Thread.sleep(250) }
        return audio.ringerMode
    }

    private fun notifyNeedsPermission(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS)
            != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        ensureChannel(ctx)
        val en = Prefs(ctx).lang == "en"
        val open = PendingIntent.getActivity(ctx, NOTIF_ID + 1, Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, CH)
            .setSmallIcon(R.drawable.ic_stat_zad).setColor(0xFF0E3B2E.toInt())
            .setContentTitle(if (en) "Couldn't silence the phone" else "لم يتمكن التطبيق من إسكات الهاتف")
            .setContentText(if (en) "This phone requires Do Not Disturb access. Tap to grant it." else "هاتفك يتطلب إذن «عدم الإزعاج». اضغط لمنحه.")
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (en) "This phone requires Do Not Disturb access for automatic silent mode. Tap, then allow «Manhal Al Muslim»."
                else "هاتفك يتطلب إذن «عدم الإزعاج» لتفعيل الوضع الصامت تلقائياً. اضغط هنا ثم اسمح لـ«منهل المسلم»."))
            .setContentIntent(open).setAutoCancel(true).build()
        NotificationManagerCompat.from(ctx).notify(NOTIF_ID, n)
    }

    private fun notifyRestoreFailed(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS)
            != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        ensureChannel(ctx)
        val en = Prefs(ctx).lang == "en"
        val open = PendingIntent.getActivity(ctx, NOTIF_ID + 3, Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, CH)
            .setSmallIcon(R.drawable.ic_stat_zad).setColor(0xFF0E3B2E.toInt())
            .setContentTitle(if (en) "Sound wasn't restored" else "لم يُعِد الهاتف الصوت تلقائياً")
            .setContentText(if (en) "Your phone is still on vibrate. Tap to restore sound." else "هاتفك ما زال على الاهتزاز. اضغط لإعادة الصوت.")
            .setContentIntent(open).setAutoCancel(true).build()
        NotificationManagerCompat.from(ctx).notify(NOTIF_ID + 2, n)
    }

    val PRAYERS = listOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA)

    fun ensureChannel(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CH, "الوضع الصامت وقت الصلاة", NotificationManager.IMPORTANCE_LOW).apply {
                description = "إشعار يبيّن متى يعود صوت الهاتف"; setSound(null, null); enableVibration(false)
            })
    }

    /** إذن «عدم الإزعاج» مطلوب للصامت التام فقط؛ الاهتزاز لا يحتاجه. */
    fun hasDndAccess(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted

    fun isFriday(t: ZonedDateTime) = t.dayOfWeek == DayOfWeek.FRIDAY

    /** مدة الصمت لصلاة معيّنة: الجمعة لها مدة خاصة وتبدأ مع الأذان (الخطبة تبدأ عنده). */
    fun window(p: com.zad.muslim.data.ZadPrefs, pr: Prayer, adhan: ZonedDateTime): Pair<ZonedDateTime, ZonedDateTime> {
        val jumuah = pr == Prayer.DHUHR && isFriday(adhan)
        val start = adhan.plusMinutes(if (jumuah) 0 else p.silentDelay.toLong()).plusSeconds(10)
        return start to start.plusMinutes((if (jumuah) p.silentJumuahMin else p.silentMin).toLong())
    }

    /** أقرب فترة صمت قادمة (للعرض في الإعدادات). */
    fun nextWindow(ctx: Context, p: com.zad.muslim.data.ZadPrefs): Triple<Prayer, ZonedDateTime, ZonedDateTime>? {
        if (!PrayerRepo.hasLocation(ctx)) return null
        val zone = PrayerRepo.zone(p); val now = ZonedDateTime.now(zone)
        return (0L..2L).asSequence().flatMap { d ->
            val day = PrayerRepo.day(ctx, now.toLocalDate().plusDays(d))
            PRAYERS.filter { it.key in p.silentPrayers }.asSequence().map { pr -> window(p, pr, day[pr]).let { (a, b) -> Triple(pr, a, b) } }
        }.firstOrNull { it.third.isAfter(now) }
    }

    private fun pi(ctx: Context, req: Int, kind: String, key: String): PendingIntent =
        PendingIntent.getBroadcast(ctx, req, Intent(ctx, AlarmReceiver::class.java).putExtra("kind", kind).putExtra("key", key),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun setAlarm(ctx: Context, at: ZonedDateTime, pending: PendingIntent) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val ms = at.toInstant().toEpochMilli()
        if (Alarms.canExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pending)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pending)
    }

    /** تُستدعى من Alarms.scheduleAll. */
    fun schedule(ctx: Context, today: DayTimes, tomorrow: DayTimes, now: ZonedDateTime) {
        val p = Prefs(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java)
        PRAYERS.forEachIndexed { i, _ -> am.cancel(pi(ctx, REQ_ON + i, "silent_on", "")) }
        PRAYERS.forEachIndexed { i, pr -> am.cancel(pi(ctx, REQ_ON + i, "silent_on", pr.key)) }
        if (!p.silentOn) { if (active(ctx)) restore(ctx); return }
        PRAYERS.forEachIndexed { i, pr ->
            if (pr.key !in p.silentPrayers) return@forEachIndexed
            val (s1, e1) = window(p, pr, today[pr])
            val inWindow = !s1.isAfter(now) && e1.isAfter(now)
            val skipped = (p as Prefs).sp.getLong(K_SKIP, 0L) >= e1.toInstant().toEpochMilli() - 1000
            val start = when {
                s1.isAfter(now) -> s1
                // داخل الفترة الآن (مثلاً بعد تفعيل الميزة) ولم يُعِد المستخدم الصوت بنفسه: نبدأ فوراً
                inWindow && !active(ctx) && !skipped -> now.plusSeconds(2)
                else -> window(p, pr, tomorrow[pr]).first
            }
            setAlarm(ctx, start, pi(ctx, REQ_ON + i, "silent_on", pr.key))
        }
        // استعادة الصوت إن فات موعدها (مثلاً بعد إعادة تشغيل الهاتف)
        val until = (p as Prefs).sp.getLong(K_UNTIL, 0L)
        if (until > 0) {
            if (until <= System.currentTimeMillis()) SilentService.run(ctx, "off", "auto")
            else setAlarm(ctx, ZonedDateTime.ofInstant(Instant.ofEpochMilli(until), now.zone), pi(ctx, REQ_OFF, "silent_off", "auto"))
        }
    }

    fun active(ctx: Context) = Prefs(ctx).sp.getLong(K_UNTIL, 0L) > 0

    /** تُنفَّذ من داخل SilentService (خدمة أمامية قصيرة) حتى يقبل النظام تغيير وضع الرنين. */
    fun perform(ctx: Context, op: String, key: String) {
        if (op == "on") start(ctx, key) else restore(ctx, byUser = key == "user")
    }

    fun start(ctx: Context, prayerKey: String) {
        val p = Prefs(ctx)
        if (!p.silentOn) return
        val pr = PRAYERS.firstOrNull { it.key == prayerKey } ?: return
        val zone = PrayerRepo.zone(p); val now = ZonedDateTime.now(zone)
        val adhan = runCatching { PrayerRepo.day(ctx, now.toLocalDate())[pr] }.getOrNull()
            ?: run { (p as Prefs).sp.edit().putLong(K_SKIP, now.plusMinutes(p.silentMin.toLong() + 1).toInstant().toEpochMilli()).apply(); return }
        val end = window(p, pr, adhan).second.let { if (it.isAfter(now)) it else now.plusMinutes(p.silentMin.toLong()) }
        val audio = ctx.getSystemService(AudioManager::class.java)
        if (!active(ctx)) {
            // الهاتف صامت أو على الاهتزاز أصلاً، أو تعذّر التغيير: لا نتدخل، ونسجّل ذلك حتى لا نعيد المحاولة كل ثانيتين
            // طوال المدة (كان هذا يوقظ الهاتف باستمرار ويستهلك البطارية)
            val skip = { (p as Prefs).sp.edit().putLong(K_SKIP, end.toInstant().toEpochMilli()).apply() }
            if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) { skip(); return }
            val target = if (p.silentMode == "silent" && hasDndAccess(ctx)) AudioManager.RINGER_MODE_SILENT else AudioManager.RINGER_MODE_VIBRATE
            runCatching { audio.ringerMode = target }
            // بعض الهواتف (مثل سامسونج) تتجاهل الطلب دون أي خطأ؛ نتحقق فعلاً من أن الوضع تغيّر
            var mode = settled(audio)
            var mech = "ringer"
            if (mode == AudioManager.RINGER_MODE_NORMAL && hasDndAccess(ctx)) {
                // بديل بإذن «عدم الإزعاج»: كتم المكالمات والإشعارات مع إبقاء المنبّهات (ومنها الأذان)
                val nm = ctx.getSystemService(NotificationManager::class.java)
                if (runCatching { nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS) }.isSuccess &&
                    nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALARMS) { mech = "dnd"; mode = AudioManager.RINGER_MODE_SILENT }
            }
            if (mode == AudioManager.RINGER_MODE_NORMAL) {
                // لم يتغير شيء: لا نُظهر إشعاراً كاذباً، بل نطلب من المستخدم الإذن اللازم
                skip(); (p as Prefs).sp.edit().putBoolean(K_FAILED, true).apply(); notifyNeedsPermission(ctx); return
            }
            (p as Prefs).sp.edit().putInt(K_PREV, AudioManager.RINGER_MODE_NORMAL).putInt(K_SET, mode).putString(K_MECH, mech).putBoolean(K_FAILED, false).apply()
        }
        (p as Prefs).sp.edit().putLong(K_UNTIL, end.toInstant().toEpochMilli()).putString(K_PRAYER, pr.key).apply()
        setAlarm(ctx, end, pi(ctx, REQ_OFF, "silent_off", "auto"))
        showNotification(ctx, pr, end)
    }

    /** إعادة الصوت كما كان، إلا إذا غيّر المستخدم الوضع بنفسه أثناء المدة. */
    fun restore(ctx: Context, byUser: Boolean = false) {
        val p = Prefs(ctx)
        // إن أعاد المستخدم الصوت بنفسه لا نعيد الصمت لهذه الصلاة
        if (byUser) (p as Prefs).sp.getLong(K_UNTIL, 0L).takeIf { it > 0 }?.let { (p as Prefs).sp.edit().putLong(K_SKIP, it).apply() }
        val prev = (p as Prefs).sp.getInt(K_PREV, -1); val set = (p as Prefs).sp.getInt(K_SET, -1)
        val audio = ctx.getSystemService(AudioManager::class.java)
        if ((p as Prefs).sp.getString(K_MECH, "ringer") == "dnd") {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALARMS) runCatching { nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL) }
        } else if (prev >= 0 && audio.ringerMode == set) {
            runCatching { audio.ringerMode = prev }
            // نتحقق أن الصوت عاد فعلاً؛ إن رفض النظام نُعلم المستخدم بدل أن يبقى هاتفه صامتاً دون علمه
            var now = audio.ringerMode
            repeat(6) { if (now != set) return@repeat; Thread.sleep(250); now = audio.ringerMode }
            if (now == set && set != prev) notifyRestoreFailed(ctx)
        }
        (p as Prefs).sp.edit().remove(K_PREV).remove(K_SET).remove(K_UNTIL).remove(K_PRAYER).remove(K_MECH).apply()
        ctx.getSystemService(AlarmManager::class.java).cancel(pi(ctx, REQ_OFF, "silent_off", "auto"))
        NotificationManagerCompat.from(ctx).cancel(NOTIF_ID)
    }

    private fun showNotification(ctx: Context, pr: Prayer, end: ZonedDateTime) {
        if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS)
            != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        ensureChannel(ctx)
        val en = Prefs(ctx).lang == "en"
        val vib = Prefs(ctx).sp.getInt(K_SET, -1) == AudioManager.RINGER_MODE_VIBRATE
        val title = if (en) (if (vib) "Phone on vibrate for ${pr.en}" else "Phone silenced for ${pr.en}")
            else (if (vib) "الهاتف على الاهتزاز لصلاة ${pr.ar}" else "الهاتف صامت لصلاة ${pr.ar}")
        val text = if (en) "Sound returns at ${TimeFmt.time(end)}" else "يعود الصوت الساعة ${TimeFmt.time(end)}"
        val open = PendingIntent.getActivity(ctx, NOTIF_ID, Intent(ctx, MainActivity::class.java).putExtra("open", "settings")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, CH)
            .setSmallIcon(R.drawable.ic_stat_zad).setColor(0xFF0E3B2E.toInt())
            .setContentTitle(title).setContentText(text).setOngoing(true).setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(0, if (en) "Restore sound now" else "إعادة الصوت الآن", pi(ctx, REQ_OFF + 1, "silent_off", "user"))
            .setWhen(end.toInstant().toEpochMilli()).setUsesChronometer(false)
            .build()
        NotificationManagerCompat.from(ctx).notify(NOTIF_ID, n)
    }
}
