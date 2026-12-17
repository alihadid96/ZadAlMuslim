package com.zad.muslim.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/** الإعدادات الشخصية (محلية بالكامل). */
class Prefs(ctx: Context) {
    val sp: SharedPreferences = ctx.applicationContext.getSharedPreferences("zad_prefs", Context.MODE_PRIVATE)

    private fun int(k: String, d: Int) = sp.getInt(k, d)
    private fun put(k: String, v: Int) = sp.edit().putInt(k, v).apply()
    private fun str(k: String, d: String) = sp.getString(k, d) ?: d
    private fun put(k: String, v: String) = sp.edit().putString(k, v).apply()
    private fun bool(k: String, d: Boolean) = sp.getBoolean(k, d)
    private fun put(k: String, v: Boolean) = sp.edit().putBoolean(k, v).apply()
    private fun dbl(k: String, d: Double) = java.lang.Double.longBitsToDouble(sp.getLong(k, java.lang.Double.doubleToRawLongBits(d)))
    private fun put(k: String, v: Double) = sp.edit().putLong(k, java.lang.Double.doubleToRawLongBits(v)).apply()

    var contentVersion: Int get() = int("content_version", 0); set(v) = put("content_version", v)

    // المظهر والخط
    var theme: String get() = str("theme", "system"); set(v) = put("theme", v) // system | light | dark
    var quranFont: Int get() = int("quran_font", 26); set(v) = put("quran_font", v)
    var textScale: Float get() = sp.getFloat("text_scale", 1f); set(v) = sp.edit().putFloat("text_scale", v).apply()

    // الفقه
    var madhab: String get() = str("madhab", "none"); set(v) = put("madhab", v) // none|hanafi|maliki|shafii|hanbali
    var showMadhabCompare: Boolean get() = bool("madhab_compare", true); set(v) = put("madhab_compare", v)

    // الموقع
    var locMode: String get() = str("loc_mode", "none"); set(v) = put("loc_mode", v) // none|gps|city|manual
    var lat: Double get() = dbl("lat", 33.5138); set(v) = put("lat", v)
    var lng: Double get() = dbl("lng", 36.2765); set(v) = put("lng", v)
    var locName: String get() = str("loc_name", "دمشق"); set(v) = put("loc_name", v)
    var tzId: String get() = str("tz_id", ""); set(v) = put("tz_id", v)
    /** افتراضياً تُعرض المواقيت بتوقيت الجهاز (الأدق لمن يقيم في المدينة، ويتجنب قواعد التوقيت القديمة في بعض الأجهزة). */
    var useCityTz: Boolean get() = bool("use_city_tz", false); set(v) = put("use_city_tz", v)

    // المواقيت
    var calcMethod: String get() = str("calc_method", "mwl"); set(v) = put("calc_method", v)
    var asrHanafi: Boolean get() = bool("asr_hanafi", false); set(v) = put("asr_hanafi", v)
    var highLat: String get() = str("high_lat", "angle"); set(v) = put("high_lat", v) // angle|middle|seventh|none
    fun offset(p: String) = int("off_$p", 0)
    fun setOffset(p: String, v: Int) = put("off_$p", v)

    // اللغة والوقت
    var lang: String get() = str("lang", "ar"); set(v) = put("lang", v) // ar | en
    var use12h: Boolean get() = bool("use_12h", false); set(v) = put("use_12h", v)
    var showTranslation: Boolean get() = bool("show_translation", false); set(v) = put("show_translation", v)

    // الأذان والتنبيهات (كلها متوقفة افتراضياً وتُفعَّل من الإعدادات)
    /** off | notify | sound */
    var adhanMode: String get() = str("adhan_mode", "off"); set(v) = put("adhan_mode", v)
    var adhanVoice: Int get() = int("adhan_voice", 0); set(v) = put("adhan_voice", v)
    /** أذان خاص للفجر (فيه «الصلاة خير من النوم»)؛ مفعّل افتراضياً. */
    var fajrAdhan: Boolean get() = bool("fajr_adhan", true); set(v) = put("fajr_adhan", v)
    /** تشغيل الأذان حتى لو كان الهاتف على الصامت أو الاهتزاز (يُسأل المستخدم عند اختيار الأذان بالصوت) */
    var adhanInSilent: Boolean get() = bool("adhan_in_silent", false); set(v) = put("adhan_in_silent", v)
    var endReminder: Boolean get() = bool("end_reminder", false); set(v) = put("end_reminder", v)

    // التنبيهات
    fun prayerAlert(p: String) = bool("alert_$p", p != "sunrise")
    fun setPrayerAlert(p: String, v: Boolean) = put("alert_$p", v)
    var preAlertMin: Int get() = int("pre_alert", 0); set(v) = put("pre_alert", v)
    var azkarMorningOn: Boolean get() = bool("azkar_m_on", true); set(v) = put("azkar_m_on", v)
    var azkarEveningOn: Boolean get() = bool("azkar_e_on", true); set(v) = put("azkar_e_on", v)
    var azkarMorningMin: Int get() = int("azkar_m_min", 7 * 60); set(v) = put("azkar_m_min", v)
    var azkarEveningMin: Int get() = int("azkar_e_min", 17 * 60); set(v) = put("azkar_e_min", v)

    // التقويم
    var hijriAdjust: Int get() = int("hijri_adj", 0); set(v) = put("hijri_adj", v)

    // تذكير اليوم ورمضان (الإشعارات متوقفة افتراضياً)
    /** تاريخ اليوم الذي أخفى فيه المستخدم بطاقة «تذكير اليوم» (تعود في اليوم التالي) */
    var dayCardHidden: String get() = str("day_card_hidden", ""); set(v) = put("day_card_hidden", v)
    var dayNotesNotify: Boolean get() = bool("day_notes_notify", false); set(v) = put("day_notes_notify", v)
    /** تذكير السحور قبل أذان الفجر بعدد من الدقائق (٠ = متوقف) */
    var suhoorMin: Int get() = int("suhoor_min", 0); set(v) = put("suhoor_min", v)
    /** عمود الإمساك في الإمساكية: دقائق قبل الفجر (٠ = لا يظهر) */
    var imsakMin: Int get() = int("imsak_min", 0); set(v) = put("imsak_min", v)
    /** قضاء الفوائت: المتبقي لكل صلاة (الفجر، الظهر، العصر، المغرب، العشاء) والعدد الأصلي لكل صلاة. */
    var qadaLeft: List<Int>
        get() = (sp.getString("qada_left", null) ?: "").split(',').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 5 } ?: List(5) { 0 }
        set(v) = put("qada_left", v.joinToString(","))
    var qadaTotal: Int get() = int("qada_total", 0); set(v) = put("qada_total", v)
    /** الوضع الصامت وقت الصلاة (متوقف افتراضياً). */
    var silentOn: Boolean get() = bool("silent_on", false); set(v) = put("silent_on", v)
    /** "vibrate" (لا يحتاج إذناً) أو "silent" (يحتاج إذن «عدم الإزعاج»). */
    var silentMode: String get() = str("silent_mode", "vibrate"); set(v) = put("silent_mode", v)
    var silentDelay: Int get() = int("silent_delay", 5); set(v) = put("silent_delay", v)
    var silentMin: Int get() = int("silent_min", 30); set(v) = put("silent_min", v)
    var silentJumuahMin: Int get() = int("silent_jumuah_min", 60); set(v) = put("silent_jumuah_min", v)
    var silentPrayers: Set<String>
        get() = (sp.getString("silent_prayers", null) ?: "fajr,dhuhr,asr,maghrib,isha").split(',').filter { it.isNotEmpty() }.toSet()
        set(v) = put("silent_prayers", v.joinToString(","))
    var lastBackup: Long get() = sp.getLong("last_backup", 0L); set(v) { sp.edit().putLong("last_backup", v).apply() }
    var qadaPerDay: Int get() = int("qada_per_day", 1); set(v) = put("qada_per_day", v)

    // القرآن
    var lastSurah: Int get() = int("last_surah", 1); set(v) = put("last_surah", v)
    var lastAyah: Int get() = int("last_ayah", 1); set(v) = put("last_ayah", v)
    var dailyPagesGoal: Int get() = int("daily_pages", 4); set(v) = put("daily_pages", v)
    var tafsirSource: String get() = str("tafsir_src", "muyassar"); set(v) = put("tafsir_src", v)

    // علامة القراءة في الكتب (السيرة وغيرها): لكل كتاب آخر قسم فُتح، والتبويب (متن/شرح)، وموضع التمرير
    data class BookMark(val idx: Int, val tab: Int, val item: Int)
    fun bookMarks(): Map<String, BookMark> = str("book_marks", "").split(';').mapNotNull { e ->
        val p = e.split(':')
        if (p.size != 4 || !BOOK_ID.matches(p[0])) return@mapNotNull null
        val idx = p[1].toIntOrNull(); val tab = p[2].toIntOrNull(); val item = p[3].toIntOrNull()
        if (idx == null || tab == null || item == null || idx < 1 || tab !in 0..1 || item < 0) null else p[0] to BookMark(idx, tab, item)
    }.toMap()
    fun bookMark(bookId: String): BookMark? = bookMarks()[bookId]
    fun setBookMark(bookId: String, m: BookMark) {
        if (!BOOK_ID.matches(bookId)) return
        val all = bookMarks().toMutableMap().apply { put(bookId, m) }
        put("book_marks", all.entries.joinToString(";") { (k, v) -> "$k:${v.idx}:${v.tab}:${v.item}" })
    }

    // المسبحة
    var tasbeehTotal: Long get() = sp.getLong("tasbeeh_total", 0); set(v) = sp.edit().putLong("tasbeeh_total", v).apply()
    var tasbeehTarget: Int get() = int("tasbeeh_target", 33); set(v) = put("tasbeeh_target", v)
    var vibrate: Boolean get() = bool("vibrate", true); set(v) = put("vibrate", v)

    var onboarded: Boolean get() = bool("onboarded", false); set(v) = put("onboarded", v)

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
        private val BOOK_ID = Regex("[a-z0-9_]{1,40}")
        /** مفاتيح خاصة بالجهاز لا تُستعاد. */
        val DEVICE_KEYS = setOf("content_version", "day_card_hidden", "last_backup", "books_version", "hadith_lib_version")
    }
}
