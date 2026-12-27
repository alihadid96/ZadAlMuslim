package com.zad.muslim.util

/**
 * لغة الواجهة للكود المشترك بين أندرويد و iOS.
 * كل منصة تربطها بإعدادها (في أندرويد: L.en في L10n.kt) عند بدء التطبيق.
 */
object SharedLang {
    var english: () -> Boolean = { false }

    fun tr(ar: String, en: String): String = if (english()) en else ar
}
