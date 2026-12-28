package com.zad.muslim.data

import com.zad.muslim.util.HDate
import com.zad.muslim.util.Hijri
import com.zad.muslim.time.DayOfWeek
import com.zad.muslim.time.LocalDate

/** نص من «تذكير اليوم»: مقتطف حرفي من حديث في الكتب الستة أو من فتوى، مع إحالته. */
data class DayNote(val title: String, val kind: String, val ref: String, val excerpt: String, val text: String, val link: String?)

/** مناسبة اليوم: عنوانها، ومفاتيح نصوصها في جدول day_note. */
data class Occasion(val id: String, val ar: String, val en: String, val notes: List<String>)

object Occasions {
    const val EID_FITR = "eid_fitr_day"
    const val EID_ADHA = "eid_adha_day"

    /**
     * مناسبات اليوم حسب يوم الأسبوع والتاريخ الهجري (مع تعديل المستخدم ±يوم).
     * بداية الشهر ونهايته تتبعان رؤية الهلال، فتذكير «الغد» في آخر الشهر يُصاغ احتمالاً.
     */
    fun forDate(date: LocalDate, adjust: Int): List<Occasion> {
        val h = Hijri.of(date, adjust)
        val len = Hijri.monthLength(h)
        val tomorrow = Hijri.of(date.plusDays(1), adjust)
        val out = mutableListOf<Occasion>()
        val m = h.month; val d = h.day

        // الأعياد
        if (m == 10 && d == 1) out += Occasion(EID_FITR, "عيد الفطر", "Eid al-Fitr", listOf("eid", "eid_fitr"))
        if (m == 12 && d == 10) out += Occasion(EID_ADHA, "عيد الأضحى", "Eid al-Adha", listOf("eid"))
        // ليلة عيد الفطر (آخر رمضان)
        if (m == 9 && d >= 29) out += Occasion("fitr_eve",
            if (d == 30 || len == 29) "غداً عيد الفطر إن شاء الله" else "قد يكون غداً عيد الفطر إن ثبتت رؤية الهلال",
            "Eid al-Fitr may be tomorrow", listOf("fitr_eve"))
        // ذو الحجة: العشر، عرفة، ليلة الأضحى، التشريق
        if (m == 12 && d == 9) {
            out += Occasion("arafah", "يوم عرفة", "Day of Arafah", listOf("arafah_fast", "arafah"))
            out += Occasion("adha_eve", "غداً عيد الأضحى إن شاء الله", "Eid al-Adha is tomorrow", listOf("adha_eve"))
        }
        if (m == 12 && d == 8) out += Occasion("arafah_eve", "غداً يوم عرفة", "Tomorrow is the Day of Arafah", listOf("arafah_fast"))
        if (m == 12 && d in 1..8) out += Occasion("dhulhijja10", "العشر الأوائل من ذي الحجة", "The first ten days of Dhul-Hijjah", listOf("dhulhijja10", "udhiya"))
        if (m == 12 && d in 11..13) out += Occasion("tashreeq", "أيام التشريق", "Days of Tashreeq", listOf("tashreeq"))
        // رمضان
        if (m == 8 && d >= 29) out += Occasion("ramadan_eve",
            if (d == 30 || len == 29) "غداً أول أيام رمضان إن شاء الله" else "قد يبدأ رمضان غداً إن ثبتت رؤية الهلال",
            "Ramadan may begin tomorrow", listOf("ramadan_eve"))
        if (m == 9 && d >= 20) out += Occasion("ramadan_last10", "العشر الأواخر من رمضان", "The last ten nights of Ramadan", listOf("ramadan_last10"))
        if (m == 10 && d >= 2) out += Occasion("shawwal6", "صيام ست من شوال", "Six days of Shawwal", listOf("shawwal6"))
        // محرم
        if (m == 1 && d in 1..7) out += Occasion("muharram", "شهر الله المحرم", "The month of Muharram", listOf("muharram"))
        if (m == 1 && d in 8..10) out += Occasion("ashura", "تاسوعاء وعاشوراء", "Tasu'a and Ashura", listOf("ashura"))
        // الجمعة
        if (date.dayOfWeek == DayOfWeek.FRIDAY) out += Occasion("friday", "يوم الجمعة", "Friday", listOf("friday"))
        // صيام الغد: الاثنين والخميس، والأيام البيض (لا في رمضان، ولا إن كان الغد عيداً أو من أيام التشريق)
        val tomorrowForbidden = (tomorrow.month == 10 && tomorrow.day == 1) || (tomorrow.month == 12 && tomorrow.day in 10..13)
        val fastingOk = m != 9 && tomorrow.month != 9 && !tomorrowForbidden
        if (fastingOk && date.dayOfWeek == DayOfWeek.SUNDAY) out += Occasion("fast_mon", "غداً الاثنين", "Tomorrow is Monday", listOf("fast_mon_thu"))
        if (fastingOk && date.dayOfWeek == DayOfWeek.WEDNESDAY) out += Occasion("fast_thu", "غداً الخميس", "Tomorrow is Thursday", listOf("fast_mon_thu"))
        if (m != 9 && m != 12) {
            if (d == 12) out += Occasion("white_eve", "غداً أول الأيام البيض", "The White Days begin tomorrow", listOf("white_days"))
            if (d in 13..15) out += Occasion("white", "الأيام البيض", "The White Days", listOf("white_days"))
        }
        return out
    }

    fun isEid(o: Occasion) = o.id == EID_FITR || o.id == EID_ADHA
    fun isRamadan(date: LocalDate, adjust: Int) = Hijri.of(date, adjust).month == 9
}

/** نصوص «تذكير اليوم» من جدول day_note في قاعدة المحتوى. */
class DayNotesRepo(private val db: () -> SqlDb) {
    fun notes(occasion: String): List<DayNote> = runCatching {
        db().query("SELECT title,kind,ref,excerpt,text,link FROM day_note WHERE occasion=? ORDER BY sort", arrayOf(occasion)) {
            DayNote(it.getString(0).orEmpty(), it.getString(1).orEmpty(), it.getString(2).orEmpty(), it.getString(3).orEmpty(), it.getString(4).orEmpty(), it.getString(5))
        }
    }.getOrDefault(emptyList())

    fun forOccasion(o: Occasion): List<DayNote> = o.notes.flatMap { notes(it) }
}
