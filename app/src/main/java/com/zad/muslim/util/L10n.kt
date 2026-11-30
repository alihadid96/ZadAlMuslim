package com.zad.muslim.util

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * لغة الواجهة (القوائم والأزرار). المحتوى الشرعي يبقى بالعربية دائماً،
 * وتُضاف ترجمة معاني القرآن الإنكليزية تحت الآية عند اختيار الإنكليزية.
 */
object L {
    var en by mutableStateOf(false)
}

/** نص الواجهة بحسب اللغة المختارة. */
fun tr(ar: String, en: String): String = if (L.en) en else ar

/** تنسيق الأوقات: أرقام 0-9 دائماً، ونظام 12 أو 24 ساعة بحسب الإعدادات. */
object TimeFmt {
    var h12 by mutableStateOf(false)

    fun time(t: ZonedDateTime): String = hm(t.hour, t.minute)

    fun time(t: LocalTime): String = hm(t.hour, t.minute)

    fun hm(hour: Int, minute: Int, use12: Boolean = h12, en: Boolean = L.en): String {
        if (!use12) return "%02d:%02d".format(java.util.Locale.ROOT, hour, minute)
        val h = if (hour % 12 == 0) 12 else hour % 12
        val suffix = if (hour < 12) (if (en) "AM" else "ص") else (if (en) "PM" else "م")
        return "%d:%02d %s".format(java.util.Locale.ROOT, h, minute, suffix)
    }

    fun minutes(min: Int) = hm(min / 60, min % 60)

    fun duration(d: Duration): String {
        val s = d.seconds.coerceAtLeast(0)
        return "%02d:%02d:%02d".format(java.util.Locale.ROOT, s / 3600, (s % 3600) / 60, s % 60)
    }
}
