package com.zad.muslim.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * النسخة الاحتياطية في الكود المشترك (يستخدمها iOS)، بصيغة ملف أندرويد نفسها تماماً،
 * فتُستعاد نسخة أندرويد على iPhone وبالعكس: الجداول صفاً صفاً، والإعدادات بأنواعها (i/l/f/b/s).
 */
object BackupCodec {
    val TABLES = listOf("favorite", "bookmark", "note", "zikr_progress", "zikr_group_done", "page_read", "task_def", "task_done", "history")

    /** نوع كل إعداد كما يُخزَّن (الإحداثيات بتات double في Long). */
    private val TYPES = mapOf(
        "content_version" to "i", "quran_font" to "i", "adhan_voice" to "i", "pre_alert" to "i", "azkar_m_min" to "i", "azkar_e_min" to "i",
        "hijri_adj" to "i", "suhoor_min" to "i", "imsak_min" to "i", "qada_total" to "i", "silent_delay" to "i", "silent_min" to "i",
        "silent_jumuah_min" to "i", "qada_per_day" to "i", "last_surah" to "i", "last_ayah" to "i", "daily_pages" to "i", "tasbeeh_target" to "i",
        "theme" to "s", "madhab" to "s", "loc_mode" to "s", "loc_name" to "s", "tz_id" to "s", "calc_method" to "s", "high_lat" to "s", "lang" to "s",
        "adhan_mode" to "s", "day_card_hidden" to "s", "silent_mode" to "s", "tafsir_src" to "s", "book_marks" to "s", "qada_left" to "s", "silent_prayers" to "s",
        "madhab_compare" to "b", "use_city_tz" to "b", "asr_hanafi" to "b", "use_12h" to "b", "show_translation" to "b", "fajr_adhan" to "b",
        "adhan_in_silent" to "b", "end_reminder" to "b", "azkar_m_on" to "b", "azkar_e_on" to "b", "day_notes_notify" to "b", "silent_on" to "b",
        "vibrate" to "b", "onboarded" to "b",
        "lat" to "l", "lng" to "l", "last_backup" to "l", "tasbeeh_total" to "l", "text_scale" to "f",
    )

    private val json = Json { prettyPrint = true; prettyPrintIndent = "  " }

    fun export(db: SqlDb, prefs: ZadPrefs): String {
        val kv = prefs.kv
        val root = buildJsonObject {
            put("app", "zad-al-muslim"); put("format", 1); put("exported", DeviceClock.nowMillis())
            put("tables", buildJsonObject {
                for (t in TABLES) put(t, buildJsonArray {
                    db.dump(t).forEach { row ->
                        add(buildJsonObject {
                            row.forEach { (k, v) ->
                                when (v) {
                                    null -> put(k, JsonNull)
                                    is Long -> put(k, v)
                                    is Double -> put(k, v.toString())
                                    else -> put(k, v.toString())
                                }
                            }
                        })
                    }
                })
            })
            put("prefs", buildJsonObject {
                for ((k, t) in TYPES) {
                    if (!kv.contains(k)) continue
                    put(k, buildJsonObject {
                        put("t", t)
                        when (t) {
                            "i" -> put("v", kv.getInt(k, 0))
                            "l" -> put("v", kv.getLong(k, 0))
                            "f" -> put("v", kv.getFloat(k, 0f).toDouble())
                            "b" -> put("v", kv.getBoolean(k, false))
                            else -> put("v", kv.getString(k) ?: "")
                        }
                    })
                }
            })
        }
        return json.encodeToString(JsonObject.serializer(), root)
    }

    fun import(text: String, db: SqlDb, prefs: ZadPrefs) {
        val root = Json.parseToJsonElement(text).jsonObject
        require((root["app"] as? JsonPrimitive)?.contentOrNull == "zad-al-muslim") { "ملف غير صالح" }
        val data = root["tables"]?.jsonObject ?: error("ملف غير صالح")
        db.transaction {
            for (t in TABLES) {
                val arr = data[t] as? JsonArray ?: continue
                require(arr.size <= 200_000) { "ملف غير صالح" }
                // أسماء الأعمدة تُقبل من بنية الجدول الفعلية فقط (الملف قد يكون مصنوعاً)
                val cols = db.query("PRAGMA table_info($t)") { it.getString(1).orEmpty() }.toSet()
                db.exec("DELETE FROM $t")
                for (el in arr) {
                    val o = el as? JsonObject ?: continue
                    val pairs = o.entries.filter { it.key in cols }.mapNotNull { (k, v) ->
                        when {
                            v is JsonNull -> k to null
                            v is JsonPrimitive && !v.isString -> (v.longOrNull ?: v.doubleOrNull?.toLong())?.let { k to it }
                            v is JsonPrimitive -> k to v.content.take(100_000)
                            else -> null
                        }
                    }
                    if (pairs.isEmpty()) continue
                    db.exec("INSERT OR REPLACE INTO $t(${pairs.joinToString(",") { it.first }}) VALUES(${pairs.joinToString(",") { "?" }})",
                        pairs.map { it.second }.toTypedArray())
                }
            }
        }
        val pj = root["prefs"] as? JsonObject ?: return
        val kv = prefs.kv
        for ((k, el) in pj) {
            // نقبل الإعدادات المعروفة فقط، ولا ننقل حالة خاصة بالجهاز القديم
            if (k !in ZadPrefs.BACKUP_KEYS) continue
            val o = el as? JsonObject ?: continue
            val v = o["v"] as? JsonPrimitive ?: continue
            when ((o["t"] as? JsonPrimitive)?.contentOrNull) {
                "i" -> v.intOrNull?.let { kv.putInt(k, it) }
                "l" -> v.longOrNull?.let { bits ->
                    // الإحداثيات مخزّنة كبتات double: نرفض القيم خارج النطاق حتى لا تُحسب مواقيت خاطئة
                    val ok = when (k) {
                        "lat" -> Double.fromBits(bits).let { d -> !d.isNaN() && d in -90.0..90.0 }
                        "lng" -> Double.fromBits(bits).let { d -> !d.isNaN() && d in -180.0..180.0 }
                        else -> true
                    }
                    if (ok) kv.putLong(k, bits)
                }
                "f" -> v.doubleOrNull?.let { kv.putFloat(k, it.toFloat()) }
                "b" -> v.booleanOrNull?.let { kv.putBoolean(k, it) }
                "s" -> v.contentOrNull?.takeIf { it.length <= 2000 }?.let { kv.putString(k, it) }
            }
        }
    }
}
