package com.zad.muslim.util

import kotlin.math.roundToInt

/** حساب عدد الأيام الفائتة من مدة (سنوات وأشهر وأيام)، حساب تقريبي بالأيام. */
object Qada {
    const val HIJRI_YEAR = 354.367
    const val HIJRI_MONTH = 29.5306
    const val GREG_YEAR = 365.2425
    const val GREG_MONTH = 30.436875

    data class Result(val days: Int, val excluded: Int) { val net get() = (days - excluded).coerceAtLeast(0); val prayers get() = net * 5 }

    /** [excludedPerMonth]: أيام في كل شهر لا تُحسب (اختياري)، تُطرح عن كل شهر من المدة. */
    fun compute(years: Int, months: Int, days: Int, hijri: Boolean, excludedPerMonth: Int = 0): Result {
        val y = years.coerceAtLeast(0); val m = months.coerceAtLeast(0); val d = days.coerceAtLeast(0)
        val yl = if (hijri) HIJRI_YEAR else GREG_YEAR
        val ml = if (hijri) HIJRI_MONTH else GREG_MONTH
        val total = (y * yl + m * ml + d).roundToInt()
        val monthsCount = y * 12 + m + d / ml
        val ex = (excludedPerMonth.coerceIn(0, 15) * monthsCount).roundToInt().coerceAtMost(total)
        return Result(total, ex)
    }

    /** عدد الأيام اللازمة لإنهاء [left] صلاة إذا قُضي كل يوم ما يعادل [daysPerDay] يوماً (خمس صلوات لكل يوم). */
    fun daysToFinish(left: Int, daysPerDay: Int): Int = if (left <= 0) 0 else (5 * daysPerDay.coerceAtLeast(1)).let { per -> (left + per - 1) / per }
}
