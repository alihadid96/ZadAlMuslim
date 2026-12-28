package com.zad.muslim.data

/**
 * القواعد الكبيرة المضمّنة: الكتب الستة كاملة وشروحها، وحزمة الكتب.
 * أندرويد: تُفك من أصول التطبيق عند أول استخدام (كما كانت). iOS: مفكوكة مسبقاً داخل حزمة التطبيق.
 */
interface DataPacks {
    fun libReady(): Boolean
    fun installLib(onProgress: (Float) -> Unit)
    fun lib(): HadithLib

    fun sharhReady(): Boolean
    fun installSharh(onProgress: (Float) -> Unit)

    fun books(): BooksRepo
}
