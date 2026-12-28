package com.zad.muslim.data

import android.content.Context

/** القواعد الكبيرة في أندرويد: تُفك من أصول التطبيق عند أول استخدام. */
class AndroidPacks(ctx: Context) : DataPacks {
    private val app = ctx.applicationContext
    override fun libReady() = HadithLibDb.ready(app)
    override fun installLib(onProgress: (Float) -> Unit) = HadithLibDb.install(app, onProgress)
    override fun lib() = HadithLib(app)
    override fun sharhReady() = HadithLibDb.sharhReady(app)
    override fun installSharh(onProgress: (Float) -> Unit) = HadithLibDb.installSharh(app, onProgress)
    override fun books() = BooksRepo(app)
}
