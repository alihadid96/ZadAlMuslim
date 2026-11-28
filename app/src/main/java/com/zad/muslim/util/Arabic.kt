package com.zad.muslim.util

/** مطابِق تماماً لدالة norm() في tools/build_content.py حتى يتطابق البحث مع الفهرس. */
object Arabic {
    private val diacritics = Regex("[ؐ-ًؚ-ٰٟۖ-ۭ࣓-ࣿـ‌-‏]")
    private val nonLetter = Regex("[^ء-ي0-9a-zA-Z]+")

    fun normalize(input: String?): String {
        if (input.isNullOrEmpty()) return ""
        val sb = StringBuilder(input.length)
        for (ch in diacritics.replace(input, "")) {
            sb.append(
                when (ch) {
                    'آ', 'أ', 'إ', 'ٱ', 'ٲ', 'ٳ' -> 'ا'
                    'ى', 'ی', 'ئ' -> 'ي'
                    'ة' -> 'ه'
                    'ؤ' -> 'و'
                    'ک' -> 'ك'
                    else -> ch
                }
            )
        }
        return nonLetter.replace(sb.toString(), " ").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
    }

    private val digits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')

    fun digits(n: Number): String = digits(n.toString())
    fun digits(s: String): String = buildString { for (c in s) append(if (c in '0'..'9') digits[c - '0'] else c) }

    fun stripTashkeel(s: String): String = diacritics.replace(s, "")
}
