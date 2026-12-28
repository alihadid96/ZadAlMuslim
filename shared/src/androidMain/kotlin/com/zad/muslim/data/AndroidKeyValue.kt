package com.zad.muslim.data

import android.content.SharedPreferences

class AndroidKeyValue(val sp: SharedPreferences) : KeyValue {
    override fun getInt(k: String, d: Int) = sp.getInt(k, d)
    override fun putInt(k: String, v: Int) = sp.edit().putInt(k, v).apply()
    override fun getLong(k: String, d: Long) = sp.getLong(k, d)
    override fun putLong(k: String, v: Long) = sp.edit().putLong(k, v).apply()
    override fun getFloat(k: String, d: Float) = sp.getFloat(k, d)
    override fun putFloat(k: String, v: Float) = sp.edit().putFloat(k, v).apply()
    override fun getBoolean(k: String, d: Boolean) = sp.getBoolean(k, d)
    override fun putBoolean(k: String, v: Boolean) = sp.edit().putBoolean(k, v).apply()
    override fun getString(k: String): String? = sp.getString(k, null)
    override fun putString(k: String, v: String) = sp.edit().putString(k, v).apply()
    override fun contains(k: String) = sp.contains(k)
}

actual object DeviceClock {
    actual fun today(): String = java.time.LocalDate.now().toString()
    actual fun nowMillis(): Long = System.currentTimeMillis()
    actual fun daysAgo(days: Int): String = java.time.LocalDate.now().minusDays(days.toLong()).toString()
}
