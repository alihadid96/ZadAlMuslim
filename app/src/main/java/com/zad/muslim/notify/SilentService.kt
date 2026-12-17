package com.zad.muslim.notify

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.zad.muslim.R
import com.zad.muslim.data.Prefs
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * خدمة أمامية قصيرة (ثوانٍ) لتغيير وضع الرنين وإعادته.
 * منذ Android 17 يتجاهل النظام بصمت طلب تغيير وضع الرنين إذا جاء من تطبيق في الخلفية
 * ليس له شاشة ظاهرة ولا خدمة أمامية عاملة؛ فكان الإشعار يظهر والهاتف باقٍ على الوضع العادي.
 * تعمل الخدمة لحظة التغيير فقط ثم تتوقف، فلا أثر لها على البطارية.
 */
class SilentService : Service() {
    companion object {
        private const val EXTRA_OP = "op"
        private const val EXTRA_KEY = "key"
        private const val NOTIF_ID = 92
        private val worker = Executors.newSingleThreadExecutor()

        /** op = "on" (بدء الصمت لصلاة key) أو "off" (إعادة الصوت؛ key = "user" إن طلبها المستخدم). */
        fun run(ctx: Context, op: String, key: String) {
            val app = ctx.applicationContext
            val ok = runCatching {
                ContextCompat.startForegroundService(app, Intent(app, SilentService::class.java).putExtra(EXTRA_OP, op).putExtra(EXTRA_KEY, key))
            }.isSuccess
            // إن رفض النظام بدء الخدمة (مثلاً دون إذن المنبّهات الدقيقة) ننفّذ مباشرة كما كان سابقاً
            if (!ok) { SilentMode.perform(app, op, key); Alarms.scheduleAll(app) }
        }
    }

    private val pending = AtomicInteger(0)

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        SilentMode.ensureChannel(this)
        val en = Prefs(this).lang == "en"
        val n = NotificationCompat.Builder(this, SilentMode.CH)
            .setSmallIcon(R.drawable.ic_stat_zad).setColor(0xFF0E3B2E.toInt())
            .setContentTitle(if (en) "Adjusting sound mode…" else "ضبط وضع الصوت…")
            .setPriority(NotificationCompat.PRIORITY_LOW).setSilent(true).build()
        val fg = runCatching {
            if (Build.VERSION.SDK_INT >= 34) ServiceCompat.startForeground(this, NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(NOTIF_ID, n)
        }.isSuccess
        val op = intent?.getStringExtra(EXTRA_OP)
        val key = intent?.getStringExtra(EXTRA_KEY) ?: ""
        if (op != "on" && op != "off") { finishOne(); return START_NOT_STICKY }
        android.util.Log.i("ZadSilent", "op=$op fg=$fg")
        pending.incrementAndGet()
        worker.execute {
            try {
                // مهلة قصيرة حتى يسجّل النظام أن للتطبيق خدمة أمامية قبل طلب تغيير الوضع
                if (fg) Thread.sleep(400)
                SilentMode.perform(applicationContext, op, key)
                Alarms.scheduleAll(applicationContext)
            } catch (_: Throwable) {
            } finally {
                if (pending.decrementAndGet() <= 0) Handler(Looper.getMainLooper()).post { finishOne() }
            }
        }
        return START_NOT_STICKY
    }

    private fun finishOne() {
        if (pending.get() > 0) return
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }
}
