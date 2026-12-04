package com.zad.muslim.util

import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

/** التقويم الهجري (حساب أم القرى المضمّن في Java) مع تعديل يدوي ±2 يوم لاختلاف رؤية الهلال. */
data class HDate(val day: Int, val month: Int, val year: Int) {
    val monthName get() = Hijri.months[month - 1]
    fun format() = "${(day).toString()} $monthName ${(year).toString()}هـ"
}

object Hijri {
    val months = listOf("محرّم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان", "رمضان", "شوّال", "ذو القعدة", "ذو الحجة")
    val gregMonths = listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
    val weekdays = listOf("الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد")

    fun of(date: LocalDate, adjust: Int): HDate {
        val h = HijrahDate.from(date.plusDays(adjust.toLong()))
        return HDate(h.get(ChronoField.DAY_OF_MONTH), h.get(ChronoField.MONTH_OF_YEAR), h.get(ChronoField.YEAR))
    }

    /** تحويل عكسي: أول يوم ميلادي يقابل التاريخ الهجري المعطى (مع مراعاة التعديل). */
    fun toGregorian(year: Int, month: Int, day: Int, adjust: Int): LocalDate =
        LocalDate.from(HijrahDate.of(year, month, day)).minusDays(adjust.toLong())

    fun gregFormat(d: LocalDate) = "${weekdays[d.dayOfWeek.value - 1]} ${(d.dayOfMonth).toString()} ${gregMonths[d.monthValue - 1]} ${(d.year).toString()}م"

    /** المناسبات المتفق عليها فقط (لا تُدرج مناسبات مختلف في تحديد تاريخها أو مشروعيتها). */
    fun events(h: HDate): List<String> {
        val out = mutableListOf<String>()
        if (h.month == 1 && h.day == 1) out += "رأس السنة الهجرية"
        if (h.month == 1 && h.day == 9) out += "تاسوعاء"
        if (h.month == 1 && h.day == 10) out += "يوم عاشوراء"
        if (h.month == 9 && h.day == 1) out += "بداية شهر رمضان"
        if (h.month == 9 && h.day >= 21) out += "العشر الأواخر من رمضان"
        if (h.month == 10 && h.day == 1) out += "عيد الفطر"
        if (h.month == 12 && h.day in 1..8) out += "العشر الأوائل من ذي الحجة"
        if (h.month == 12 && h.day == 8) out += "يوم التروية"
        if (h.month == 12 && h.day == 9) out += "يوم عرفة"
        if (h.month == 12 && h.day == 10) out += "عيد الأضحى"
        if (h.month == 12 && h.day in 11..13) out += "أيام التشريق"
        if (h.day in 13..15 && !(h.month == 12 && h.day == 13)) out += "الأيام البيض"
        return out
    }

    fun isWhiteDay(h: HDate) = h.day in 13..15

    /** عدد أيام الشهر الهجري حسب تقويم أم القرى (٢٩ أو ٣٠). */
    fun monthLength(h: HDate): Int = runCatching { HijrahDate.of(h.year, h.month, 1).lengthOfMonth() }.getOrDefault(30)
}
