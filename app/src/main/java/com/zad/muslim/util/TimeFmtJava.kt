package com.zad.muslim.util

import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime

// صيغ java.time الخاصة بأندرويد فوق TimeFmt المشترك (الناتج نفسه حرفاً بحرف).
fun TimeFmt.time(t: ZonedDateTime): String = hm(t.hour, t.minute)

fun TimeFmt.time(t: LocalTime): String = hm(t.hour, t.minute)

fun TimeFmt.duration(d: Duration): String = durationSeconds(d.seconds)
