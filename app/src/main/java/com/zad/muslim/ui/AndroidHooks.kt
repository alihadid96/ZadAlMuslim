package com.zad.muslim.ui

import android.content.Context
import com.zad.muslim.data.ContentDb
import com.zad.muslim.data.HadithLib
import com.zad.muslim.data.HadithLibDb
import com.zad.muslim.data.LibQuery
import com.zad.muslim.data.SearchHit
import com.zad.muslim.notify.Alarms
import com.zad.muslim.util.Arabic
import com.zad.muslim.widget.ZadWidget
import com.zad.muslim.ui.screens.LibraryHomeContent

/** يربط الشاشات المشتركة بما يخص أندرويد: مكتبة الحديث، وتفسير ابن كثير، والأذان والتنبيهات، والويدجت. */
object AndroidHooks {
    fun install(ctx: Context) {
        val app = ctx.applicationContext
        AppHooks.libraryHome = { nav -> LibraryHomeContent(nav) }
        AppHooks.ibnKathirReady = { ContentDb.ibnKathirReady(app) }
        AppHooks.installIbnKathir = { progress -> ContentDb.installIbnKathir(app) { progress(it) } }
        AppHooks.scheduleAlarms = { Alarms.scheduleAll(app) }
        AppHooks.updateWidgets = { ZadWidget.updateAll(app) }
        AppHooks.adhanOnTimeCard = { AdhanOnTimeCard() }
        AppHooks.libReady = { HadithLibDb.ready(app) }
        AppHooks.libSearch = { q ->
            HadithLib(app).search(LibQuery(text = q), limit = 60).map { h ->
                SearchHit("lib", h.uid, "${HadithLib.NAMES[h.collection] ?: h.collection} – ${Arabic.digits(h.number)}", Arabic.snippetAround(h.text ?: "", q))
            }
        }
    }
}
