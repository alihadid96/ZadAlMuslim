package com.zad.muslim.util

/** مطابِق تماماً لدالة norm() في tools/build_content.py حتى يتطابق البحث مع الفهرس. */
object Arabic {
    /**
     * نص المجمع يرمز التنوين المتتابع بحروف خاصة بخطه (U+0656 و U+0657 و U+065E).
     * عند النسخ والمشاركة خارج التطبيق تُحوَّل إلى رموزها القياسية في يونيكود (U+08F0–U+08F2) لتظهر صحيحة في أي خط.
     */
    fun quranForExport(t: String): String {
        val s = t.replace('\u0657', '\u08F0').replace('\u065E', '\u08F1').replace('\u0656', '\u08F2')
        // علامات الآيات الخاصة بخط المجمع تُكتب برقمها بين قوسين
        return Regex("\u00A0?([\uFC00-\uFD1D])").replace(s) { m -> " ﴿" + digits(m.groupValues[1][0].code - 0xFC00 + 1) + "﴾" }
    }

    /** علامة نهاية الآية برقمها كما يرسمها خط مصحف المدينة (KFGQPC). */
    fun ayahMark(n: Int): String = "\u00A0" + (0xFC00 + n - 1).toChar()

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
