package com.zad.muslim.data

import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSCalendarUnitMonth
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSDate
import platform.Foundation.NSUserDefaults
import platform.Foundation.timeIntervalSince1970

class IosKeyValue(private val d: NSUserDefaults = NSUserDefaults.standardUserDefaults) : KeyValue {
    private fun has(k: String) = d.objectForKey(k) != null
    override fun getInt(k: String, d: Int) = if (has(k)) this.d.integerForKey(k).toInt() else d
    override fun putInt(k: String, v: Int) = d.setInteger(v.toLong(), k)
    override fun getLong(k: String, d: Long) = if (has(k)) this.d.integerForKey(k) else d
    override fun putLong(k: String, v: Long) = d.setInteger(v, k)
    override fun getFloat(k: String, d: Float) = if (has(k)) this.d.floatForKey(k) else d
    override fun putFloat(k: String, v: Float) = d.setFloat(v, k)
    override fun getBoolean(k: String, d: Boolean) = if (has(k)) this.d.boolForKey(k) else d
    override fun putBoolean(k: String, v: Boolean) = d.setBool(v, k)
    override fun getString(k: String): String? = d.stringForKey(k)
    override fun putString(k: String, v: String) = d.setObject(v, k)
    override fun contains(k: String) = has(k)
}

actual object DeviceClock {
    private fun iso(date: NSDate): String {
        val cal = NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian)
        val c = cal.components(NSCalendarUnitYear or NSCalendarUnitMonth or NSCalendarUnitDay, fromDate = date)
        return "${c.year.toString().padStart(4, '0')}-${c.month.toString().padStart(2, '0')}-${c.day.toString().padStart(2, '0')}"
    }
    actual fun today(): String = iso(NSDate())
    actual fun nowMillis(): Long = (NSDate().timeIntervalSince1970 * 1000).toLong()
    actual fun daysAgo(days: Int): String {
        val cal = NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian)
        val d = cal.dateByAddingUnit(NSCalendarUnitDay, value = -days.toLong(), toDate = NSDate(), options = 0u) ?: NSDate()
        return iso(d)
    }
}
