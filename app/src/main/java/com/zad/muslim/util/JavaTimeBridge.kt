package com.zad.muslim.util

import com.zad.muslim.data.AndroidSqlDb
import com.zad.muslim.data.ContentDb
import com.zad.muslim.data.DayNotesRepo
import com.zad.muslim.data.Occasion
import com.zad.muslim.data.Occasions

// جسر بين java.time (التنبيهات والويدجت وبعض شاشات أندرويد) والتاريخ في الكود المشترك.

fun java.time.LocalDate.toShared(): com.zad.muslim.time.LocalDate = com.zad.muslim.time.LocalDate.of(year, monthValue, dayOfMonth)

fun com.zad.muslim.time.LocalDate.toJava(): java.time.LocalDate = java.time.LocalDate.of(year, monthValue, dayOfMonth)

fun Hijri.of(date: java.time.LocalDate, adjust: Int): HDate = of(date.toShared(), adjust)

fun Hijri.gregFormat(date: java.time.LocalDate): String = gregFormat(date.toShared())

fun Hijri.toGregorianJava(year: Int, month: Int, day: Int, adjust: Int): java.time.LocalDate = toGregorian(year, month, day, adjust).toJava()

fun Occasions.forDate(date: java.time.LocalDate, adjust: Int): List<Occasion> = forDate(date.toShared(), adjust)

fun Occasions.isRamadan(date: java.time.LocalDate, adjust: Int): Boolean = isRamadan(date.toShared(), adjust)

fun dayNotesRepo(ctx: android.content.Context) = DayNotesRepo { AndroidSqlDb(ContentDb.get(ctx)) }
