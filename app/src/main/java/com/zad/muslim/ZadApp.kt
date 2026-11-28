package com.zad.muslim

import android.app.Application
import com.zad.muslim.data.ContentDb
import com.zad.muslim.notify.Alarms
import kotlin.concurrent.thread

class ZadApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Alarms.channels(this)
        thread(name = "zad-init") {
            runCatching { ContentDb.get(this) }
            runCatching { Alarms.scheduleAll(this) }
        }
    }
}
