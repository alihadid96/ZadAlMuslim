package com.zad.muslim.prayer

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.*

/**
 * حساب مواقيت الصلاة محلياً (خوارزمية فلكية قياسية مبنية على معادلات PrayTimes.org).
 * لا يحتاج إلى إنترنت. الدقة عادةً ضمن دقيقة إلى دقيقتين؛ وقد تختلف عن التقويم الرسمي المحلي.
 */
enum class Prayer(val key: String, val ar: String, val en: String) {
    FAJR("fajr", "الفجر", "Fajr"), SUNRISE("sunrise", "الشروق", "Sunrise"), DHUHR("dhuhr", "الظهر", "Dhuhr"),
    ASR("asr", "العصر", "Asr"), MAGHRIB("maghrib", "المغرب", "Maghrib"), ISHA("isha", "العشاء", "Isha");

    val label: String get() = com.zad.muslim.util.tr(ar, en)
}

data class Method(val id: String, val name: String, val fajr: Double, val isha: Double?, val ishaMinutes: Int? = null, val maghribAngle: Double? = null)

object Methods {
    val all = listOf(
        Method("mwl", "رابطة العالم الإسلامي", 18.0, 17.0),
        Method("egypt", "الهيئة المصرية العامة للمساحة", 19.5, 17.5),
        Method("makkah", "أم القرى – مكة المكرمة", 18.5, null, 90),
        Method("karachi", "جامعة العلوم الإسلامية – كراتشي", 18.0, 18.0),
        Method("isna", "الجمعية الإسلامية لأمريكا الشمالية", 15.0, 15.0),
        Method("gulf", "منطقة الخليج", 19.5, null, 90),
        Method("kuwait", "الكويت", 18.0, 17.5),
        Method("qatar", "قطر", 18.0, null, 90),
        Method("dubai", "دبي", 18.2, 18.2),
        Method("turkey", "رئاسة الشؤون الدينية – تركيا (تقريبي)", 18.0, 17.0),
        Method("singapore", "سنغافورة", 20.0, 18.0),
        Method("france", "اتحاد المنظمات الإسلامية – فرنسا", 12.0, 12.0),
        Method("russia", "الإدارة الدينية لمسلمي روسيا", 16.0, 15.0),
        Method("jakim", "ماليزيا (JAKIM)", 20.0, 18.0),
        Method("tunisia", "تونس", 18.0, 18.0),
        Method("algeria", "الجزائر", 18.0, 17.0),
        Method("morocco", "المغرب", 19.0, 17.0),
        Method("jordan", "الأردن", 18.0, 18.0),
    )
    fun byId(id: String) = all.firstOrNull { it.id == id } ?: all.first()
}

data class CalcParams(
    val method: Method,
    val asrFactor: Int = 1,           // 1 = الجمهور (المثل)، 2 = الحنفية (المثلين)
    val highLat: String = "angle",    // angle | middle | seventh | none
    val offsets: Map<Prayer, Int> = emptyMap(),
)

data class DayTimes(val date: LocalDate, val zone: ZoneId, val times: Map<Prayer, ZonedDateTime>) {
    operator fun get(p: Prayer) = times.getValue(p)
}

object PrayerCalc {
    private fun dtr(d: Double) = d * PI / 180.0
    private fun rtd(r: Double) = r * 180.0 / PI
    private fun sinD(d: Double) = sin(dtr(d))
    private fun cosD(d: Double) = cos(dtr(d))
    private fun tanD(d: Double) = tan(dtr(d))
    private fun arcsinD(x: Double) = rtd(asin(x))
    private fun arccosD(x: Double) = rtd(acos(x))
    private fun arctan2D(y: Double, x: Double) = rtd(atan2(y, x))
    private fun arccotD(x: Double) = rtd(atan(1.0 / x))
    private fun fix(a: Double, b: Double): Double { val r = a - b * floor(a / b); return if (r < 0) r + b else r }
    private fun fixAngle(a: Double) = fix(a, 360.0)
    private fun fixHour(a: Double) = fix(a, 24.0)

    private fun julian(y: Int, m: Int, d: Int): Double {
        var yy = y; var mm = m
        if (mm <= 2) { yy -= 1; mm += 12 }
        val a = floor(yy / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (yy + 4716)) + floor(30.6001 * (mm + 1)) + d + b - 1524.5
    }

    private class Sun(val decl: Double, val eqt: Double)

    private fun sun(jd: Double): Sun {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sinD(g) + 0.020 * sinD(2 * g))
        val e = 23.439 - 0.00000036 * d
        val ra = arctan2D(cosD(e) * sinD(l), cosD(l)) / 15.0
        val eqt = q / 15.0 - fixHour(ra)
        val decl = arcsinD(sinD(e) * sinD(l))
        return Sun(decl, eqt)
    }

    fun compute(date: LocalDate, lat: Double, lng: Double, zone: ZoneId, p: CalcParams): DayTimes {
        val tz = zone.rules.getOffset(date.atTime(12, 0)).totalSeconds / 3600.0
        val jDate = julian(date.year, date.monthValue, date.dayOfMonth) - lng / (15.0 * 24.0)

        fun midDay(t: Double) = fixHour(12 - sun(jDate + t).eqt)
        fun sunAngleTime(angle: Double, t: Double, ccw: Boolean): Double {
            val decl = sun(jDate + t).decl
            val noon = midDay(t)
            val x = (-sinD(angle) - sinD(decl) * sinD(lat)) / (cosD(decl) * cosD(lat))
            if (x < -1 || x > 1) return Double.NaN
            val tt = arccosD(x) / 15.0
            return noon + if (ccw) -tt else tt
        }
        fun asrTime(factor: Int, t: Double): Double {
            val decl = sun(jDate + t).decl
            val angle = -arccotD(factor + tanD(abs(lat - decl)))
            return sunAngleTime(angle, t, false)
        }

        // تقديرات أولية (بالساعات) ثم تكرار لتحسين الدقة
        var fajr = 5.0; var sunrise = 6.0; var dhuhr = 12.0; var asr = 13.0; var sunset = 18.0; var maghrib = 18.0; var isha = 18.0
        repeat(2) {
            fajr = sunAngleTime(p.method.fajr, fajr / 24, true)
            sunrise = sunAngleTime(0.833, sunrise / 24, true)
            dhuhr = midDay(dhuhr / 24)
            asr = asrTime(p.asrFactor, asr / 24)
            sunset = sunAngleTime(0.833, sunset / 24, false)
            maghrib = p.method.maghribAngle?.let { sunAngleTime(it, maghrib / 24, false) } ?: sunset
            isha = p.method.isha?.let { sunAngleTime(it, isha / 24, false) } ?: Double.NaN
        }
        val shift = tz - lng / 15.0
        fajr += shift; sunrise += shift; dhuhr += shift; asr += shift; sunset += shift; maghrib += shift; isha += shift
        if (p.method.ishaMinutes != null) isha = maghrib + p.method.ishaMinutes / 60.0

        // معالجة خطوط العرض العليا
        if (p.highLat != "none") {
            val night = timeDiff(sunset, sunrise)
            fun portion(angle: Double) = when (p.highLat) { "middle" -> 0.5; "seventh" -> 1.0 / 7.0; else -> angle / 60.0 } * night
            val fp = portion(p.method.fajr)
            if (fajr.isNaN() || timeDiff(fajr, sunrise) > fp) fajr = sunrise - fp
            if (p.method.ishaMinutes == null) {
                val ip = portion(p.method.isha ?: 17.0)
                if (isha.isNaN() || timeDiff(sunset, isha) > ip) isha = sunset + ip
            }
        }

        val raw = mapOf(Prayer.FAJR to fajr, Prayer.SUNRISE to sunrise, Prayer.DHUHR to dhuhr, Prayer.ASR to asr, Prayer.MAGHRIB to maghrib, Prayer.ISHA to isha)
        val base = date.atStartOfDay(zone)
        val out = raw.mapValues { (pr, h) ->
            val minutes = ceil(((if (h.isNaN()) 0.0 else h) * 60.0) - 0.0001).toLong() + (p.offsets[pr] ?: 0)
            base.plusMinutes(minutes)
        }
        return DayTimes(date, zone, out)
    }

    private fun timeDiff(a: Double, b: Double) = fixHour(b - a)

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
