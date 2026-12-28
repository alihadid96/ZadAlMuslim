package com.zad.muslim.time

import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.offsetAt
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.datetime.LocalDate as KDate

/*
 * أنواع التاريخ والوقت للكود المشترك، بأسماء java.time ودوالها التي تستخدمها الشاشات
 * (LocalDate و ZonedDateTime و Duration و ZoneId و DayOfWeek)، فوق kotlinx-datetime.
 * على أندرويد تعتمد kotlinx-datetime على java.time نفسها، فالقيم مطابقة.
 */

enum class DayOfWeek {
    MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY;

    /** 1 = الإثنين … 7 = الأحد (كما في java.time). */
    val value: Int get() = ordinal + 1
}

class ZoneId private constructor(val tz: TimeZone) {
    val id: String get() = tz.id
    override fun equals(other: Any?) = other is ZoneId && other.id == id
    override fun hashCode() = id.hashCode()
    override fun toString() = id

    companion object {
        fun systemDefault() = ZoneId(TimeZone.currentSystemDefault())
        fun of(id: String) = ZoneId(TimeZone.of(id))
    }
}

class LocalDate private constructor(val k: KDate) : Comparable<LocalDate> {
    val year: Int get() = k.year
    val monthValue: Int get() = k.monthNumber
    val dayOfMonth: Int get() = k.dayOfMonth
    val dayOfYear: Int get() = k.dayOfYear
    val dayOfWeek: DayOfWeek get() = DayOfWeek.entries[k.dayOfWeek.isoDayNumber - 1]

    fun plusDays(n: Long) = LocalDate(k.plus(n, DateTimeUnit.DAY))
    fun plusDays(n: Int) = plusDays(n.toLong())
    fun minusDays(n: Long) = plusDays(-n)
    fun minusDays(n: Int) = plusDays(-n.toLong())
    fun plusMonths(n: Long) = LocalDate(k.plus(n, DateTimeUnit.MONTH))
    fun plusMonths(n: Int) = plusMonths(n.toLong())
    fun minusMonths(n: Long) = plusMonths(-n)
    fun minusMonths(n: Int) = plusMonths(-n.toLong())
    fun withDayOfMonth(d: Int) = of(year, monthValue, d)
    fun lengthOfMonth(): Int {
        val first = KDate(year, monthValue, 1)
        return (first.plus(1, DateTimeUnit.MONTH).toEpochDays() - first.toEpochDays())
    }
    fun isBefore(o: LocalDate) = k < o.k
    fun isAfter(o: LocalDate) = k > o.k
    fun toEpochDay(): Long = k.toEpochDays().toLong()
    fun atStartOfDay(zone: ZoneId) = ZonedDateTime(k.atStartOfDayIn(zone.tz), zone)
    fun atTime(hour: Int, minute: Int, zone: ZoneId) = ZonedDateTime(LocalDateTime(year, monthValue, dayOfMonth, hour, minute).toInstant(zone.tz), zone)

    override fun compareTo(other: LocalDate) = k.compareTo(other.k)
    override fun equals(other: Any?) = other is LocalDate && other.k == k
    override fun hashCode() = k.hashCode()
    /** yyyy-MM-dd كما في java.time. */
    override fun toString() = k.toString()

    companion object {
        fun of(year: Int, month: Int, day: Int) = LocalDate(KDate(year, month, day))
        fun now(zone: ZoneId = ZoneId.systemDefault()) = LocalDate(Clock.System.now().toLocalDateTime(zone.tz).date)
        fun parse(s: String) = LocalDate(KDate.parse(s))
        fun ofEpochDay(d: Long) = LocalDate(KDate.fromEpochDays(d.toInt()))
    }
}

class ZonedDateTime(val instant: Instant, val zone: ZoneId) : Comparable<ZonedDateTime> {
    private val local by lazy { instant.toLocalDateTime(zone.tz) }
    val hour: Int get() = local.hour
    val minute: Int get() = local.minute
    val second: Int get() = local.second
    val year: Int get() = local.year
    val monthValue: Int get() = local.monthNumber
    val dayOfMonth: Int get() = local.dayOfMonth
    val dayOfWeek: DayOfWeek get() = DayOfWeek.entries[local.dayOfWeek.isoDayNumber - 1]

    fun toLocalDate() = LocalDate.of(local.year, local.monthNumber, local.dayOfMonth)
    fun isAfter(o: ZonedDateTime) = instant > o.instant
    fun isBefore(o: ZonedDateTime) = instant < o.instant
    fun plusMinutes(n: Long) = ZonedDateTime(instant + n.minutes, zone)
    fun minusMinutes(n: Long) = plusMinutes(-n)
    fun plusSeconds(n: Long) = ZonedDateTime(instant + n.seconds, zone)
    fun toEpochSecond(): Long = instant.epochSeconds
    fun toEpochMilli(): Long = instant.toEpochMilliseconds()
    /** فرق التوقيت عن غرينتش بالساعات في هذه اللحظة. */
    fun offsetHours(): Double = zone.tz.offsetAt(instant).totalSeconds / 3600.0

    override fun compareTo(other: ZonedDateTime) = instant.compareTo(other.instant)
    override fun equals(other: Any?) = other is ZonedDateTime && other.instant == instant && other.zone == zone
    override fun hashCode() = instant.hashCode() * 31 + zone.hashCode()
    override fun toString() = "$local[$zone]"

    companion object {
        fun now(zone: ZoneId = ZoneId.systemDefault()) = ZonedDateTime(Clock.System.now(), zone)
        fun ofEpochMilli(ms: Long, zone: ZoneId) = ZonedDateTime(Instant.fromEpochMilliseconds(ms), zone)
    }
}

/** مدة بالثواني (كما تُستخدم في العدّاد التنازلي). */
class Duration private constructor(private val millis: Long) : Comparable<Duration> {
    /** الثواني الكاملة (تقريب نحو الأسفل كما في java.time.Duration.getSeconds). */
    val seconds: Long get() = floorDiv(millis, 1000)
    val isNegative: Boolean get() = millis < 0
    fun toMinutes(): Long = seconds / 60
    fun toHours(): Long = seconds / 3600
    fun toDays(): Long = seconds / 86400
    override fun compareTo(other: Duration) = millis.compareTo(other.millis)
    override fun equals(other: Any?) = other is Duration && other.millis == millis
    override fun hashCode() = millis.hashCode()

    companion object {
        private fun floorDiv(a: Long, b: Long): Long { val q = a / b; return if ((a % b != 0L) && ((a < 0) != (b < 0))) q - 1 else q }
        fun between(a: ZonedDateTime, b: ZonedDateTime) = Duration((b.instant - a.instant).inWholeMilliseconds)
        fun ofMinutes(n: Long) = Duration(n * 60_000)
        fun ofSeconds(n: Long) = Duration(n * 1000)
    }
}
