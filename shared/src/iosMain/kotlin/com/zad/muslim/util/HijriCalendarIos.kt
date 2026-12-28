@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.zad.muslim.util

import kotlinx.cinterop.useContents
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSCalendarIdentifierIslamicUmmAlQura
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSCalendarUnitMonth
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSDate
import platform.Foundation.NSDateComponents
import platform.Foundation.NSTimeZone
import platform.Foundation.timeZoneForSecondsFromGMT

/** تقويم أم القرى في iOS؛ كل الحسابات عند الظهر بتوقيت غرينتش حتى لا يؤثر التوقيت الصيفي على اليوم. */
actual object HijriCalendar {
    private val utc = NSTimeZone.timeZoneForSecondsFromGMT(0)
    private val greg = NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian).also { it.timeZone = utc }
    private val islamic = NSCalendar(calendarIdentifier = NSCalendarIdentifierIslamicUmmAlQura).also { it.timeZone = utc }
    private const val YMD = NSCalendarUnitYear or NSCalendarUnitMonth or NSCalendarUnitDay

    private fun date(cal: NSCalendar, y: Int, m: Int, d: Int): NSDate {
        val c = NSDateComponents().apply { year = y.toLong(); month = m.toLong(); day = d.toLong(); hour = 12 }
        return cal.dateFromComponents(c) ?: error("invalid date $y-$m-$d")
    }

    actual fun fromGregorian(year: Int, month: Int, day: Int): IntArray {
        val c = islamic.components(YMD, fromDate = date(greg, year, month, day))
        return intArrayOf(c.day.toInt(), c.month.toInt(), c.year.toInt())
    }

    actual fun toGregorian(year: Int, month: Int, day: Int): IntArray {
        val c = greg.components(YMD, fromDate = date(islamic, year, month, day))
        return intArrayOf(c.year.toInt(), c.month.toInt(), c.day.toInt())
    }

    actual fun monthLength(year: Int, month: Int): Int =
        islamic.rangeOfUnit(NSCalendarUnitDay, inUnit = NSCalendarUnitMonth, forDate = date(islamic, year, month, 1)).useContents { length.toInt() }
}
