package com.zad.muslim.util

import org.junit.Assert.assertEquals
import org.junit.Test

class QadaTest {
    @Test fun tenGregorianYears() {
        val r = Qada.compute(10, 0, 0, hijri = false)
        assertEquals(3652, r.days); assertEquals(0, r.excluded); assertEquals(18260, r.prayers)
    }
    @Test fun tenHijriYears() = assertEquals(3544, Qada.compute(10, 0, 0, hijri = true).days)
    @Test fun monthsAndDays() = assertEquals(68, Qada.compute(0, 2, 9, hijri = true).days)
    @Test fun excludedDays() {
        val r = Qada.compute(1, 0, 0, hijri = true, excludedPerMonth = 7)
        assertEquals(354, r.days); assertEquals(84, r.excluded); assertEquals(270, r.net)
    }
    @Test fun negativeInputs() = assertEquals(0, Qada.compute(-3, -1, -5, hijri = false).days)
    @Test fun finish() {
        assertEquals(0, Qada.daysToFinish(0, 1))
        assertEquals(3652, Qada.daysToFinish(18260, 1))
        assertEquals(1826, Qada.daysToFinish(18260, 2))
        assertEquals(1, Qada.daysToFinish(3, 1))
    }
}
