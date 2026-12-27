package com.zad.muslim.prayer

import android.content.Context
import com.zad.muslim.data.Prefs
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** يربط الإعدادات بحساب المواقيت (يستخدمه الواجهة والتنبيهات والويدجت). */
object PrayerRepo {
    fun hasLocation(ctx: Context) = Prefs(ctx).locMode != "none"

    fun zone(p: com.zad.muslim.data.ZadPrefs): ZoneId = runCatching { if (!p.useCityTz || p.tzId.isBlank()) ZoneId.systemDefault() else ZoneId.of(p.tzId) }.getOrDefault(ZoneId.systemDefault())

    fun params(p: com.zad.muslim.data.ZadPrefs) = CalcParams(
        method = Methods.byId(p.calcMethod),
        asrFactor = if (p.asrHanafi) 2 else 1,
        highLat = p.highLat,
        offsets = Prayer.values().associateWith { p.offset(it.key) },
    )

    fun day(ctx: Context, date: LocalDate): DayTimes {
        val p = Prefs(ctx)
        return PrayerCalc.compute(date, p.lat, p.lng, zone(p), params(p))
    }

    fun today(ctx: Context): DayTimes = day(ctx, LocalDate.now(zone(Prefs(ctx))))

    fun next(ctx: Context): Pair<Prayer, ZonedDateTime> {
        val z = zone(Prefs(ctx))
        val now = ZonedDateTime.now(z)
        val d = now.toLocalDate()
        return PrayerCalc.next(now, day(ctx, d), day(ctx, d.plusDays(1)))
    }

    fun month(ctx: Context, year: Int, month: Int): List<DayTimes> {
        val first = LocalDate.of(year, month, 1)
        return (0 until first.lengthOfMonth()).map { day(ctx, first.plusDays(it.toLong())) }
    }
}
