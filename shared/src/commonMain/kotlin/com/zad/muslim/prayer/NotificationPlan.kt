package com.zad.muslim.prayer

import com.zad.muslim.data.DayNotesRepo
import com.zad.muslim.data.Occasions
import com.zad.muslim.data.ZadPrefs
import com.zad.muslim.time.Duration
import com.zad.muslim.time.LocalDate
import com.zad.muslim.time.ZonedDateTime
import com.zad.muslim.util.Hijri

/** تنبيه مجدول: وقته ونصه والشاشة التي يفتحها، وصوته (اسم ملف الأذان، أو null للصوت الافتراضي). */
data class PlannedNotification(val id: String, val at: ZonedDateTime, val title: String, val body: String, val open: String, val sound: String?)

/**
 * خطة التنبيهات للأيام القادمة بالقواعد والنصوص نفسها التي في تنبيهات أندرويد (Alarms):
 * الصلوات والتنبيه قبلها، وتذكير خروج الوقت، والأذكار، وتذكير اليوم، والسحور في رمضان، وزكاة الفطر.
 * على iOS تُجدول إشعارات محلية (حد النظام ٦٤ إشعاراً معلّقاً، فنأخذ الأقرب).
 */
object NotificationPlan {
    /** ملفات الأذان بترتيب الأصوات في الإعدادات، وأذان الفجر الخاص. */
    val VOICE_FILES = listOf("adhan_makkah", "adhan_madinah", "adhan_aqsa", "adhan_alafasy", "adhan_abdulbasit", "adhan_minshawi", "adhan_hussary", "adhan_qatami")
    const val FAJR_FILE = "adhan_fajr_makkah"

    /** نهاية وقت كل صلاة: الفجر إلى الشروق، والظهر إلى العصر، والعصر إلى المغرب، والمغرب إلى العشاء، والعشاء إلى منتصف الليل. */
    fun endOf(pr: Prayer, d: PrayerDay, next: PrayerDay): ZonedDateTime? = when (pr) {
        Prayer.FAJR -> d[Prayer.SUNRISE]
        Prayer.DHUHR -> d[Prayer.ASR]
        Prayer.ASR -> d[Prayer.MAGHRIB]
        Prayer.MAGHRIB -> d[Prayer.ISHA]
        Prayer.ISHA -> d[Prayer.MAGHRIB].plusSeconds(Duration.between(d[Prayer.MAGHRIB], next[Prayer.FAJR]).seconds / 2)
        Prayer.SUNRISE -> null
    }

    fun build(p: ZadPrefs, notes: DayNotesRepo?, days: Int = 6, limit: Int = 60): List<PlannedNotification> {
        val zone = Prayers.zone(p)
        val now = ZonedDateTime.now(zone)
        val en = p.lang == "en"
        fun t(ar: String, e: String) = if (en) e else ar
        val out = mutableListOf<PlannedNotification>()
        fun add(id: String, at: ZonedDateTime, title: String, body: String, open: String, sound: String? = null) {
            if (at.isAfter(now)) out += PlannedNotification(id, at, title, body, open, sound)
        }
        val start = now.toLocalDate()
        val dates = (0..days).map { start.plusDays(it.toLong()) }

        if (Prayers.hasLocation(p)) {
            val pd = (dates + start.plusDays((days + 1).toLong())).map { Prayers.day(p, it) }
            val alertsOn = p.adhanMode != "off"
            for (i in 0..days) {
                val d = pd[i]; val next = pd[i + 1]
                for (pr in Prayer.values()) {
                    if (alertsOn && p.prayerAlert(pr.key)) {
                        val title = if (pr == Prayer.SUNRISE) t("وقت الشروق", "Sunrise") else t("حان الآن وقت صلاة ${pr.ar}", "It is time for ${pr.en} prayer")
                        val sound = if (p.adhanMode == "sound" && pr != Prayer.SUNRISE)
                            (if (pr == Prayer.FAJR && p.fajrAdhan) FAJR_FILE else VOICE_FILES.getOrElse(p.adhanVoice) { VOICE_FILES[0] }) else null
                        add("prayer_${pr.key}_$i", d[pr], title, p.locName, "prayer", sound)
                        if (p.preAlertMin > 0 && pr != Prayer.SUNRISE)
                            add("pre_${pr.key}_$i", d[pr].minusMinutes(p.preAlertMin.toLong()),
                                t("بقي ${p.preAlertMin} دقيقة على صلاة ${pr.ar}", "${p.preAlertMin} minutes until ${pr.en}"), p.locName, "prayer")
                    }
                    if (p.endReminder && pr != Prayer.SUNRISE) {
                        val r = endOf(pr, d, next)?.minusMinutes(30)
                        if (r != null && r.isAfter(d[pr]))
                            add("end_${pr.key}_$i", r, t("تذكير: بقي نصف ساعة على خروج وقت صلاة ${pr.ar}", "Reminder: 30 minutes left for ${pr.en} prayer"),
                                t("إن لم تكن صليت بعد", "If you have not prayed yet"), "prayer")
                    }
                }
                if (p.suhoorMin > 0 && Occasions.isRamadan(d.date, p.hijriAdjust))
                    add("suhoor_$i", d[Prayer.FAJR].minusMinutes(p.suhoorMin.toLong()), t("تذكير السحور", "Suhoor reminder"),
                        t("أذان الفجر الساعة ${hm(d[Prayer.FAJR], p)}", "Fajr at ${hm(d[Prayer.FAJR], p)}"), "route:imsakiya")
            }
        }
        for ((i, date) in dates.withIndex()) {
            fun at(min: Int) = date.atStartOfDay(zone).plusMinutes(min.toLong())
            if (p.azkarMorningOn) add("azkar_m_$i", at(p.azkarMorningMin), t("أذكار الصباح", "Morning adhkar"), t("اضغط لفتح الأذكار مع العدّاد", "Tap to open the adhkar with counter"), "azkar_morning")
            if (p.azkarEveningOn) add("azkar_e_$i", at(p.azkarEveningMin), t("أذكار المساء", "Evening adhkar"), t("اضغط لفتح الأذكار مع العدّاد", "Tap to open the adhkar with counter"), "azkar_evening")
            if (p.dayNotesNotify && notes != null) {
                val occ = Occasions.forDate(date, p.hijriAdjust)
                if (occ.isNotEmpty()) {
                    val first = occ.first()
                    val titles = occ.flatMap { notes.forOccasion(it) }.map { it.title }.distinct().take(4)
                    val head = if (Occasions.isEid(first)) t("عيدكم مبارك – ${first.ar}", "Eid Mubarak – ${first.en}") else t(first.ar, first.en)
                    add("daynote_$i", at(9 * 60), head, titles.joinToString(" • "), "route:home")
                }
            }
            // تذكير زكاة الفطر: قبل عيد الفطر بيومين الساعة العاشرة صباحاً (دائم، بلا مقادير)
            val h = Hijri.of(date.plusDays(2), p.hijriAdjust)
            if (h.month == 10 && h.day == 1)
                add("zakat_fitr", at(10 * 60), t("تذكير بزكاة الفطر", "Zakat al-Fitr reminder"),
                    t("عيد الفطر بعد يومين بإذن الله. «وكانوا يعطون قبل الفطر بيوم أو يومين» (صحيح البخاري ١٥١١). مقدارها وما يُخرج منها بحسب ما تحدده الجهة الشرعية في بلدك.",
                        "Eid al-Fitr is in two days, in sha Allah. Pay Zakat al-Fitr before the Eid prayer; the amount follows the religious authority in your country."),
                    "route:topics/fiqh")
        }
        return out.sortedBy { it.at }.take(limit)
    }

    private fun hm(t: ZonedDateTime, p: ZadPrefs): String {
        val h = t.hour; val m = t.minute.toString().padStart(2, '0')
        if (!p.use12h) return "${h.toString().padStart(2, '0')}:$m"
        val h12 = if (h % 12 == 0) 12 else h % 12
        return "$h12:$m " + if (h < 12) (if (p.lang == "en") "AM" else "ص") else (if (p.lang == "en") "PM" else "م")
    }
}
