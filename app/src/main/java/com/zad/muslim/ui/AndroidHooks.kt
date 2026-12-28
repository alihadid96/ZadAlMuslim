package com.zad.muslim.ui

import android.content.Context
import com.zad.muslim.data.ContentDb
import com.zad.muslim.data.ContentUpdater
import com.zad.muslim.data.Prefs
import com.zad.muslim.data.UserDb
import com.zad.muslim.notify.Adhan
import com.zad.muslim.ui.screens.SilentSettingsSection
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
        AppHooks.playAdhanPreview = { i -> if (i == -2) Adhan.playPreviewOf(app, Adhan.fajrVoice) else Adhan.playPreview(app, i) }
        AppHooks.stopAdhanPreview = { Adhan.stopPreview() }
        AppHooks.adhanInSilentSupported = true
        AppHooks.silentSection = { p, reschedule -> SilentSettingsSection(p, reschedule) }
        AppHooks.ibnKathirRemovable = true
        AppHooks.removeIbnKathir = { ContentDb.removeIbnKathir(app) }
        AppHooks.contentUpdater = object : ContentUpdaterHook {
            override fun check() = ContentUpdater.check()?.let { ContentUpdaterHook.Info(it.version, it.notes, it) }
            override fun install(info: ContentUpdaterHook.Info, onProgress: (Float) -> Unit) =
                ContentUpdater.install(app, info.raw as ContentUpdater.Info, onProgress)
        }
        AppHooks.exportBackup = { UserDb.get(app).exportJson(Prefs(app)) }
        AppHooks.importBackup = { txt -> UserDb.get(app).importJson(txt, Prefs(app)) }
    }
}
