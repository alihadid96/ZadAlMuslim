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

    private val quotePairs = listOf("(" to ")", "[" to "]", "{" to "}", "\"" to "\"", "«" to "»", "“" to "”", "﴿" to "﴾", "'" to "'", "”" to "“", "﴾" to "﴿")

    /** عبارة بين أقواس أو علامات تنصيص = بحث عن الجملة نفسها متصلة؛ وإلا فالكلمات في أي موضع. */
    fun isPhraseQuery(raw: String): Boolean {
        val t = raw.trim()
        return t.length > 3 && quotePairs.any { (a, b) -> t.startsWith(a) && t.endsWith(b) }
    }

    /** مقطع من النص (بلا تشكيل) حول أول موضع تظهر فيه كلمات البحث. */
    fun snippetAround(text: String, query: String, before: Int = 8, after: Int = 22): String {
        val words = stripTashkeel(text).split(Regex("\\s+")).filter { it.isNotEmpty() }
        val q = normalize(query).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return ""
        val nw = words.map { normalize(it) }
        var hit = -1
        if (q.isNotEmpty()) for (i in nw.indices) {
            if (q.indices.all { k -> i + k < nw.size && (if (k == q.lastIndex) nw[i + k].startsWith(q[k]) || nw[i + k].contains(q[k]) else nw[i + k] == q[k] || nw[i + k].endsWith(q[k])) }) { hit = i; break }
        }
        if (hit < 0 && q.isNotEmpty()) hit = nw.indexOfFirst { it.contains(q[0]) }
        if (hit < 0) hit = 0
        val from = (hit - before).coerceAtLeast(0); val to = (hit + after).coerceAtMost(words.size)
        return (if (from > 0) "… " else "") + words.subList(from, to).joinToString(" ") + (if (to < words.size) " …" else "")
    }
}
