@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.zad.muslim.ios

import androidx.compose.ui.window.ComposeUIViewController
import com.zad.muslim.data.ContentRepo
import com.zad.muslim.data.IosSqlDb
import com.zad.muslim.prayer.CalcParams
import com.zad.muslim.prayer.Cities
import com.zad.muslim.prayer.Methods
import com.zad.muslim.prayer.Prayer
import com.zad.muslim.prayer.PrayerMath
import com.zad.muslim.prayer.Qibla
import platform.Foundation.NSBundle
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSCalendarUnitMonth
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSDate
import platform.Foundation.NSTimeZone
import platform.Foundation.localTimeZone
import platform.Foundation.secondsFromGMT
import platform.Foundation.timeZoneWithName

/** قاعدة المحتوى المضمّنة في حزمة التطبيق (zad.db)، تُقرأ عبر الكود المشترك نفسه الذي يستخدمه أندرويد. */
private val contentDb: IosSqlDb by lazy {
    val path = NSBundle.mainBundle.pathForResource("zad", ofType = "db") ?: error("zad.db not found in the app bundle")
    IosSqlDb(path)
}
private val repo by lazy { ContentRepo({ contentDb }) }

/** مواقيت اليوم لمدينة (دقائق منذ منتصف الليل المحلي) عبر PrayerMath المشترك. */
private fun todayTimes(cityName: String): Pair<String, Map<Prayer, Long>> {
    val city = Cities.all.first { it.name == cityName }
    val tz = NSTimeZone.timeZoneWithName(city.tz) ?: NSTimeZone.localTimeZone
    val cal = NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian)
    cal.timeZone = tz
    val now = NSDate()
    val c = cal.components(NSCalendarUnitYear or NSCalendarUnitMonth or NSCalendarUnitDay, fromDate = now)
    val tzHours = tz.secondsFromGMT / 3600.0
    val minutes = PrayerMath.minutes(c.year.toInt(), c.month.toInt(), c.day.toInt(), city.lat, city.lng, tzHours, CalcParams(Methods.byId(city.method)))
    return "${c.day}/${c.month}/${c.year}" to minutes
}

internal data class ProbeData(
    val surahCount: Int,
    val firstSurahs: List<Pair<String, Int>>,
    val fatiha: List<String>,
    val zikrGroups: Int,
    val searchHits: Int,
    val cityName: String,
    val date: String,
    val times: List<Pair<String, String>>,
    val qibla: Double,
)

internal fun loadProbeData(): ProbeData {
    val city = "دمشق"
    val (date, mins) = todayTimes(city)
    val c = Cities.all.first { it.name == city }
    return ProbeData(
        surahCount = repo.surahs.size,
        firstSurahs = repo.surahs.take(6).map { it.name to it.ayahCount },
        fatiha = repo.ayat(1).map { it.text + com.zad.muslim.util.Arabic.ayahMark(it.ayah) },
        zikrGroups = repo.zikrGroups().size,
        searchHits = repo.search("الحمد لله", setOf("quran")).size,
        cityName = city,
        date = date,
        times = Prayer.values().map { p -> val m = mins.getValue(p); p.ar to "${(m / 60).toString().padStart(2, '0')}:${(m % 60).toString().padStart(2, '0')}" },
        qibla = Qibla.bearing(c.lat, c.lng),
    )
}

fun MainViewController() = ComposeUIViewController { App() }
