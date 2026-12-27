package com.zad.muslim

import android.app.Application
import com.zad.muslim.data.ContentDb
import com.zad.muslim.notify.Alarms
import com.zad.muslim.util.L
import com.zad.muslim.util.SharedLang
import kotlin.concurrent.thread

class ZadApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // أسماء الصلوات في الكود المشترك تتبع لغة الواجهة نفسها
        SharedLang.english = { L.en }
        Alarms.channels(this)
        thread(name = "zad-init") {
            runCatching { ContentDb.get(this) }
            runCatching { Alarms.scheduleAll(this) }
        }
    }
}
