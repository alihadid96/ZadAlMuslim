package com.zad.muslim.prayer

import com.zad.muslim.data.ZadPrefs
import com.zad.muslim.time.LocalDate
import com.zad.muslim.time.ZoneId
import com.zad.muslim.time.ZonedDateTime

/** مواقيت يوم واحد بتوقيت المدينة أو الجهاز. */
data class PrayerDay(val date: LocalDate, val zone: ZoneId, val times: Map<Prayer, ZonedDateTime>) {
    operator fun get(p: Prayer) = times.getValue(p)
}

/** يربط الإعدادات بحساب المواقيت في الكود المشترك (الشاشات على أندرويد و iOS). */
object Prayers {
    fun hasLocation(p: ZadPrefs) = p.locMode != "none"

    fun zone(p: ZadPrefs): ZoneId =
        runCatching { if (!p.useCityTz || p.tzId.isBlank()) ZoneId.systemDefault() else ZoneId.of(p.tzId) }.getOrDefault(ZoneId.systemDefault())

    fun params(p: ZadPrefs) = CalcParams(
        method = Methods.byId(p.calcMethod),
        asrFactor = if (p.asrHanafi) 2 else 1,
        highLat = p.highLat,
        offsets = Prayer.values().associateWith { p.offset(it.key) },
    )

    /** المعادلات في PrayerMath؛ فرق التوقيت يؤخذ عند ظهر اليوم، والدقائق تُضاف إلى منتصف ليل اليوم المحلي. */
    fun compute(date: LocalDate, lat: Double, lng: Double, zone: ZoneId, params: CalcParams): PrayerDay {
        val tz = date.atTime(12, 0, zone).offsetHours()
        val minutes = PrayerMath.minutes(date.year, date.monthValue, date.dayOfMonth, lat, lng, tz, params)
        val base = date.atStartOfDay(zone)
        return PrayerDay(date, zone, minutes.mapValues { (_, m) -> base.plusMinutes(m) })
    }

    fun day(p: ZadPrefs, date: LocalDate) = compute(date, p.lat, p.lng, zone(p), params(p))

    fun today(p: ZadPrefs) = day(p, LocalDate.now(zone(p)))

    /** الصلاة القادمة (يتخطى الشروق). */
    fun next(now: ZonedDateTime, today: PrayerDay, tomorrow: PrayerDay): Pair<Prayer, ZonedDateTime> {
        for (pr in Prayer.values()) {
            if (pr == Prayer.SUNRISE) continue
            val t = today[pr]
            if (t.isAfter(now)) return pr to t
        }
        return Prayer.FAJR to tomorrow[Prayer.FAJR]
    }

    fun next(p: ZadPrefs): Pair<Prayer, ZonedDateTime> {
        val now = ZonedDateTime.now(zone(p))
        val d = now.toLocalDate()
        return next(now, day(p, d), day(p, d.plusDays(1)))
    }

    fun month(p: ZadPrefs, year: Int, month: Int): List<PrayerDay> {
        val first = LocalDate.of(year, month, 1)
        return (0 until first.lengthOfMonth()).map { day(p, first.plusDays(it.toLong())) }
    }
}
