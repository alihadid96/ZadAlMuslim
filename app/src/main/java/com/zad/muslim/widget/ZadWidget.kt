package com.zad.muslim.widget

import com.zad.muslim.util.of
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.zad.muslim.R
import com.zad.muslim.data.Prefs
import com.zad.muslim.data.Repo
import com.zad.muslim.prayer.PrayerRepo
import com.zad.muslim.ui.MainActivity
import com.zad.muslim.util.Arabic
import com.zad.muslim.util.Hijri
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class ZadWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, build(context)) }
    }

    companion object {
        fun updateAll(ctx: Context) {
            runCatching {
                val m = AppWidgetManager.getInstance(ctx)
                val ids = m.getAppWidgetIds(ComponentName(ctx, ZadWidget::class.java))
                if (ids.isNotEmpty()) ids.forEach { m.updateAppWidget(it, build(ctx)) }
            }
        }

        private fun build(ctx: Context): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget_zad)
            val p = Prefs(ctx)
            val today = LocalDate.now()
            v.setTextViewText(R.id.w_hijri, Hijri.of(today, p.hijriAdjust).format())
            if (PrayerRepo.hasLocation(ctx)) {
                val (pr, at) = PrayerRepo.next(ctx)
                val p0 = com.zad.muslim.data.Prefs(ctx)
                val t = com.zad.muslim.util.TimeFmt.hm(at.hour, at.minute, p0.use12h, p0.lang == "en")
                v.setTextViewText(R.id.w_next, "${if (p0.lang == "en") pr.en else pr.ar} $t")
            } else v.setTextViewText(R.id.w_next, "حدّد موقعك لعرض المواقيت")
            val z = runCatching { Repo(ctx).dailyZikr(today.dayOfYear) }.getOrNull()
            v.setTextViewText(R.id.w_zikr, z?.text?.replace("\n", " ") ?: "")
            val open = PendingIntent.getActivity(ctx, 900, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            v.setOnClickPendingIntent(R.id.widget_root, open)
            return v
        }
    }
}
