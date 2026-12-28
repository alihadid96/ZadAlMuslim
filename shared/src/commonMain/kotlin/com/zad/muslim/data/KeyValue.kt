package com.zad.muslim.data

/** مخزن إعدادات بسيط: SharedPreferences على أندرويد و NSUserDefaults على iOS. */
interface KeyValue {
    fun getInt(k: String, d: Int): Int
    fun putInt(k: String, v: Int)
    fun getLong(k: String, d: Long): Long
    fun putLong(k: String, v: Long)
    fun getFloat(k: String, d: Float): Float
    fun putFloat(k: String, v: Float)
    fun getBoolean(k: String, d: Boolean): Boolean
    fun putBoolean(k: String, v: Boolean)
    fun getString(k: String): String?
    fun putString(k: String, v: String)
    fun contains(k: String): Boolean
}

/** وقت الجهاز: تاريخ اليوم المحلي (yyyy-MM-dd) والوقت بالميلي ثانية. */
expect object DeviceClock {
    fun today(): String
    fun nowMillis(): Long
    /** تاريخ قبل [days] يوماً من اليوم المحلي (yyyy-MM-dd). */
    fun daysAgo(days: Int): String
}
