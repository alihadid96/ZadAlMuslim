package com.zad.muslim.util

import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

actual object HijriCalendar {
    actual fun fromGregorian(year: Int, month: Int, day: Int): IntArray {
        val h = HijrahDate.from(LocalDate.of(year, month, day))
        return intArrayOf(h.get(ChronoField.DAY_OF_MONTH), h.get(ChronoField.MONTH_OF_YEAR), h.get(ChronoField.YEAR))
    }

    actual fun toGregorian(year: Int, month: Int, day: Int): IntArray {
        val g = LocalDate.from(HijrahDate.of(year, month, day))
        return intArrayOf(g.year, g.monthValue, g.dayOfMonth)
    }

    actual fun monthLength(year: Int, month: Int): Int = HijrahDate.of(year, month, 1).lengthOfMonth()
}
