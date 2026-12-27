package com.zad.muslim.ui

import android.content.Context
import com.zad.muslim.data.ContentDb
import com.zad.muslim.ui.screens.LibraryHomeContent

/** يربط الشاشات المشتركة بما بقي خاصاً بأندرويد حتى يُنقل (مكتبة الحديث وتفعيل تفسير ابن كثير). */
object AndroidHooks {
    fun install(ctx: Context) {
        val app = ctx.applicationContext
        AppHooks.libraryHome = { nav -> LibraryHomeContent(nav) }
        AppHooks.ibnKathirReady = { ContentDb.ibnKathirReady(app) }
        AppHooks.installIbnKathir = { progress -> ContentDb.installIbnKathir(app) { progress(it) } }
    }
}
