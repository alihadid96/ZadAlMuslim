package com.zad.muslim.util

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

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

    private fun p2(n: Int) = n.toString().padStart(2, '0')
    private fun p2(n: Long) = n.toString().padStart(2, '0')

    fun hm(hour: Int, minute: Int, use12: Boolean = h12, en: Boolean = L.en): String {
        if (!use12) return "${p2(hour)}:${p2(minute)}"
        val h = if (hour % 12 == 0) 12 else hour % 12
        val suffix = if (hour < 12) (if (en) "AM" else "ص") else (if (en) "PM" else "م")
        return "$h:${p2(minute)} $suffix"
    }

    fun minutes(min: Int) = hm(min / 60, min % 60)

    /** مدة بالثواني بصيغة ساعات:دقائق:ثوانٍ. */
    fun durationSeconds(seconds: Long): String {
        val s = seconds.coerceAtLeast(0)
        return "${p2(s / 3600)}:${p2((s % 3600) / 60)}:${p2(s % 60)}"
    }
}

fun TimeFmt.time(t: com.zad.muslim.time.ZonedDateTime): String = hm(t.hour, t.minute)

fun TimeFmt.duration(d: com.zad.muslim.time.Duration): String = durationSeconds(d.seconds)
