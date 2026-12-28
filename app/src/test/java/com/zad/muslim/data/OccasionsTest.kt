package com.zad.muslim.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.zad.muslim.time.LocalDate

/** مناسبات «تذكير اليوم» على تواريخ معروفة في تقويم أم القرى (١٤٤٨هـ). */
class OccasionsTest {
    private fun ids(y: Int, m: Int, d: Int, adj: Int = 0) = Occasions.forDate(LocalDate.of(y, m, d), adj).map { it.id }

    @Test fun friday() = assertEquals(listOf("friday"), ids(2026, 12, 4))                         // الجمعة ٢٤ جمادى الآخرة
    @Test fun ordinaryDay() = assertEquals(emptyList<String>(), ids(2026, 12, 8))                 // الثلاثاء: لا شيء
    @Test fun sundayBeforeMonday() = assertEquals(listOf("fast_mon"), ids(2026, 12, 13))          // الأحد ٤ رجب
    @Test fun eveOfEidFitr() = assertTrue(ids(2027, 3, 8).containsAll(listOf("fitr_eve", "ramadan_last10")))  // ٢٩ رمضان
    @Test fun eidFitr() = assertEquals(Occasions.EID_FITR, ids(2027, 3, 9).first())              // ١ شوال
    @Test fun shawwalSix() = assertEquals(listOf("shawwal6", "fast_thu"), ids(2027, 3, 10))       // ٢ شوال (الأربعاء): ست شوال وصيام الخميس
    @Test fun ramadanMidMonthHasNoCard() = assertEquals(emptyList<String>(), ids(2027, 2, 13))    // ٦ رمضان: بطاقة رمضان وحدها
    @Test fun lastDayOfShaban() = assertEquals(listOf("ramadan_eve"), ids(2027, 2, 7))            // ٣٠ شعبان (الأحد): لا «صيام الاثنين» لأن الغد رمضان
    @Test fun dayBeforeArafahOnFriday() = assertEquals(listOf("arafah_eve", "dhulhijja10", "friday"), ids(2027, 5, 14))
    @Test fun arafah() = assertEquals(listOf("arafah", "adha_eve"), ids(2027, 5, 15))
    @Test fun eidAdha() = assertEquals(Occasions.EID_ADHA, ids(2027, 5, 16).first())
    @Test fun hijriAdjustShifts() = assertEquals(Occasions.EID_FITR, ids(2027, 3, 8, adj = 1).first())
}
