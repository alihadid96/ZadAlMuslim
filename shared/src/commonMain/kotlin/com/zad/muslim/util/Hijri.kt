package com.zad.muslim.util

import com.zad.muslim.time.LocalDate

/**
 * التقويم الهجري (حساب أم القرى) مع تعديل يدوي ±2 يوم لاختلاف رؤية الهلال.
 * أندرويد: تقويم Java الهجري المضمّن كما كان. iOS: تقويم أم القرى في النظام (NSCalendar).
 */
data class HDate(val day: Int, val month: Int, val year: Int) {
    val monthName get() = Hijri.months[month - 1]
    fun format() = "${(day).toString()} $monthName ${(year).toString()}هـ"
}

object Hijri {
    val months = listOf("محرّم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان", "رمضان", "شوّال", "ذو القعدة", "ذو الحجة")
    val gregMonths = listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
    val weekdays = listOf("الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد")

    fun of(date: LocalDate, adjust: Int): HDate {
        val d = date.plusDays(adjust.toLong())
        val h = HijriCalendar.fromGregorian(d.year, d.monthValue, d.dayOfMonth)
        return HDate(h[0], h[1], h[2])
    }

    /** تحويل عكسي: أول يوم ميلادي يقابل التاريخ الهجري المعطى (مع مراعاة التعديل). */
    fun toGregorian(year: Int, month: Int, day: Int, adjust: Int): LocalDate {
        val g = HijriCalendar.toGregorian(year, month, day)
        return LocalDate.of(g[0], g[1], g[2]).minusDays(adjust.toLong())
    }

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
    fun monthLength(h: HDate): Int = runCatching { HijriCalendar.monthLength(h.year, h.month) }.getOrDefault(30)
}

/** تحويلات تقويم أم القرى على كل نظام. */
expect object HijriCalendar {
    /** [يوم، شهر، سنة] هجرية لليوم الميلادي المعطى. */
    fun fromGregorian(year: Int, month: Int, day: Int): IntArray
    /** [سنة، شهر، يوم] ميلادية لأول يوم يقابل التاريخ الهجري. */
    fun toGregorian(year: Int, month: Int, day: Int): IntArray
    fun monthLength(year: Int, month: Int): Int
}
