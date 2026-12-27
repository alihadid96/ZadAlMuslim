package com.zad.muslim.prayer

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

// الصلوات وطرق الحساب والمعادلات الفلكية في الوحدة المشتركة (shared: PrayerMath.kt)؛
// هنا تحويل النتيجة إلى أوقات java.time التي تستخدمها واجهة أندرويد وتنبيهاته.

data class DayTimes(val date: LocalDate, val zone: ZoneId, val times: Map<Prayer, ZonedDateTime>) {
    operator fun get(p: Prayer) = times.getValue(p)
}

object PrayerCalc {
    fun compute(date: LocalDate, lat: Double, lng: Double, zone: ZoneId, p: CalcParams): DayTimes {
        val tz = zone.rules.getOffset(date.atTime(12, 0)).totalSeconds / 3600.0
        val minutes = PrayerMath.minutes(date.year, date.monthValue, date.dayOfMonth, lat, lng, tz, p)
        val base = date.atStartOfDay(zone)
        return DayTimes(date, zone, minutes.mapValues { (_, m) -> base.plusMinutes(m) })
    }

    /** الصلاة القادمة (يتخطى الشروق) والوقت المتبقي. */
    fun next(now: ZonedDateTime, today: DayTimes, tomorrow: DayTimes): Pair<Prayer, ZonedDateTime> {
        for (pr in Prayer.values()) {
            if (pr == Prayer.SUNRISE) continue
            val t = today[pr]
            if (t.isAfter(now)) return pr to t
        }
        return Prayer.FAJR to tomorrow[Prayer.FAJR]
    }

    fun nowIn(zone: ZoneId): ZonedDateTime = LocalDateTime.now(zone).atZone(zone)
}
