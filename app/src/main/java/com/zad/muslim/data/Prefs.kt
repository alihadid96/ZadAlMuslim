package com.zad.muslim.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/** الإعدادات الشخصية (محلية بالكامل). الخصائص في ZadPrefs المشترك؛ هنا ما يخص أندرويد: SharedPreferences والنسخ الاحتياطي. */
class Prefs private constructor(private val akv: AndroidKeyValue) : ZadPrefs(akv) {
    constructor(ctx: Context) : this(AndroidKeyValue(ctx.applicationContext.getSharedPreferences("zad_prefs", Context.MODE_PRIVATE)))

    val sp: SharedPreferences get() = akv.sp

    fun exportJson(): JSONObject = JSONObject().apply {
        for ((k, v) in sp.all) when (v) {
            is Int -> put(k, JSONObject().put("t", "i").put("v", v))
            is Long -> put(k, JSONObject().put("t", "l").put("v", v))
            is Float -> put(k, JSONObject().put("t", "f").put("v", v.toDouble()))
            is Boolean -> put(k, JSONObject().put("t", "b").put("v", v))
            is String -> put(k, JSONObject().put("t", "s").put("v", v))
        }
    }

    fun importJson(o: JSONObject) {
        val e = sp.edit()
        for (k in o.keys()) {
            // نقبل الإعدادات المعروفة فقط (الملف قد يكون مصنوعاً)، ولا ننقل حالة خاصة بالجهاز القديم
            if (k !in BACKUP_KEYS) continue
            val it = o.optJSONObject(k) ?: continue
            val cur = sp.all[k]
            runCatching {
                when (it.getString("t")) {
                    "i" -> if (cur == null || cur is Int) e.putInt(k, it.getInt("v"))
                    "l" -> if (cur == null || cur is Long) {
                        val v = it.getLong("v")
                        // الإحداثيات مخزّنة كبتات double: نرفض القيم خارج النطاق حتى لا تُحسب مواقيت خاطئة
                        val ok = when (k) {
                            "lat" -> java.lang.Double.longBitsToDouble(v).let { d -> !d.isNaN() && d in -90.0..90.0 }
                            "lng" -> java.lang.Double.longBitsToDouble(v).let { d -> !d.isNaN() && d in -180.0..180.0 }
                            else -> true
                        }
                        if (ok) e.putLong(k, v)
                    }
                    "f" -> if (cur == null || cur is Float) e.putFloat(k, it.getDouble("v").toFloat())
                    "b" -> if (cur == null || cur is Boolean) e.putBoolean(k, it.getBoolean("v"))
                    "s" -> if (cur == null || cur is String) it.getString("v").takeIf { v -> v.length <= 2000 }?.let { v -> e.putString(k, v) }
                }
            }
        }
        e.apply()
    }

    companion object {
        /** مفاتيح الإعدادات التي تُستعاد من النسخة الاحتياطية (اختبار وحدة يتأكد أن كل مفتاح في هذا الملف مذكور هنا أو مستثنى عمداً). */
        val BACKUP_KEYS = setOf(
            "adhan_in_silent", "adhan_mode", "book_marks", "adhan_voice", "fajr_adhan", "asr_hanafi", "azkar_e_min", "azkar_e_on", "azkar_m_min", "azkar_m_on",
            "calc_method", "daily_pages", "day_notes_notify", "end_reminder", "high_lat", "hijri_adj", "imsak_min", "lang",
            "last_ayah", "last_surah", "lat", "lng", "loc_mode", "loc_name", "madhab", "madhab_compare", "onboarded", "pre_alert",
            "qada_left", "qada_per_day", "qada_total", "quran_font", "show_translation", "silent_delay", "silent_jumuah_min",
            "silent_min", "silent_mode", "silent_on", "silent_prayers", "suhoor_min", "tafsir_src", "tasbeeh_target",
            "tasbeeh_total", "text_scale", "theme", "tz_id", "use_12h", "use_city_tz", "vibrate")
        /** مفاتيح خاصة بالجهاز لا تُستعاد. */
        val DEVICE_KEYS = setOf("content_version", "day_card_hidden", "last_backup", "books_version", "hadith_lib_version")
    }
}
