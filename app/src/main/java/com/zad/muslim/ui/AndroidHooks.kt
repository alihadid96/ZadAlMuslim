package com.zad.muslim.ui

import android.content.Context
import com.zad.muslim.data.ContentDb
import com.zad.muslim.notify.Alarms
import com.zad.muslim.widget.ZadWidget

/** يربط الشاشات المشتركة بما يخص أندرويد: تفسير ابن كثير، والأذان والتنبيهات، والويدجت. */
object AndroidHooks {
    fun install(ctx: Context) {
        val app = ctx.applicationContext
        AppHooks.ibnKathirReady = { ContentDb.ibnKathirReady(app) }
        AppHooks.installIbnKathir = { progress -> ContentDb.installIbnKathir(app) { progress(it) } }
        AppHooks.scheduleAlarms = { Alarms.scheduleAll(app) }
        AppHooks.updateWidgets = { ZadWidget.updateAll(app) }
        AppHooks.adhanOnTimeCard = { AdhanOnTimeCard() }
    }
}
