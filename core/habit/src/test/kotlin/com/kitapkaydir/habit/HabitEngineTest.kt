package com.kitapkaydir.habit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HabitEngineTest {

    // 5 Ocak 2026 pazartesidir.
    private val mon = LocalDate.of(2026, 1, 5)

    private fun range(from: LocalDate, count: Int): Set<LocalDate> =
        (0 until count).map { from.plusDays(it.toLong()) }.toSet()

    @Test
    fun `hic okuma yoksa baslanmamis durumdadir`() {
        val s = HabitEngine.compute(emptySet(), 5, mon, mon.plusDays(2))
        assertEquals(HabitState.NOT_STARTED, s.state)
        assertEquals(0, s.streakWeeks)
        assertEquals(0, s.totalReadingDays)
    }

    @Test
    fun `hedefi tutan iki hafta iki haftalik seri ve bir dinlenme gunu verir`() {
        val days = range(mon, 5) + range(mon.plusDays(7), 5)
        val s = HabitEngine.compute(days, 5, mon, mon.plusDays(14))
        assertEquals(2, s.streakWeeks)
        assertEquals(1, s.restDaysBanked)
    }

    @Test
    fun `dinlenme gunu eksik bir gunu kapatir ve seri devam eder`() {
        val days = range(mon, 7) + range(mon.plusDays(7), 4)
        val s = HabitEngine.compute(days, 5, mon, mon.plusDays(14))
        assertEquals(2, s.streakWeeks)
        assertEquals(1, s.restDaysUsed)
        assertEquals(0, s.restDaysBanked)
    }

    @Test
    fun `yetersiz dinlenme gunu varsa seri kirilir ama toplam okuma gunu sifirlanmaz`() {
        val days = range(mon, 5) + range(mon.plusDays(7), 2)
        val s = HabitEngine.compute(days, 5, mon, mon.plusDays(14))
        assertEquals(0, s.streakWeeks)
        assertEquals(7, s.totalReadingDays)
    }

    @Test
    fun `seri kirildiktan sonra yeni hafta yeniden baslatir`() {
        val days = range(mon, 5) + range(mon.plusDays(7), 2) + range(mon.plusDays(14), 5)
        val s = HabitEngine.compute(days, 5, mon, mon.plusDays(18))
        assertEquals(1, s.streakWeeks)
        assertTrue(s.currentWeekComplete)
    }

    @Test
    fun `suren hafta henuz tamamlanmadiysa seriyi kirmaz`() {
        val days = range(mon, 5) + setOf(mon.plusDays(7))
        val s = HabitEngine.compute(days, 5, mon, mon.plusDays(8))
        assertEquals(1, s.streakWeeks)
        assertFalse(s.currentWeekComplete)
        assertEquals(1, s.currentWeekDays)
    }

    @Test
    fun `hafta ortasinda baslayan kullanicinin ilk haftasi orantilanir`() {
        val saturday = mon.plusDays(5)
        val days = setOf(saturday, saturday.plusDays(1))
        val s = HabitEngine.compute(days, 5, saturday, mon.plusDays(7))
        assertEquals(1, s.streakWeeks)
    }

    @Test
    fun `biriktirilen dinlenme gunu en fazla iki olur`() {
        val days = range(mon, 28)
        val s = HabitEngine.compute(days, 5, mon, mon.plusDays(28))
        assertEquals(4, s.streakWeeks)
        assertEquals(HabitRules.MAX_REST_DAYS_BANKED, s.restDaysBanked)
    }

    @Test
    fun `durumlar kacirilan gun sayisina gore belirlenir`() {
        val read = setOf(mon.plusDays(7))
        assertEquals(HabitState.READ_TODAY, HabitEngine.compute(read, 5, mon, mon.plusDays(7)).state)
        assertEquals(HabitState.ON_TRACK, HabitEngine.compute(read, 5, mon, mon.plusDays(8)).state)
        assertEquals(HabitState.MISSED_YESTERDAY, HabitEngine.compute(read, 5, mon, mon.plusDays(9)).state)
        assertEquals(HabitState.COMEBACK, HabitEngine.compute(read, 5, mon, mon.plusDays(10)).state)
        assertEquals(HabitState.LONG_BREAK, HabitEngine.compute(read, 5, mon, mon.plusDays(25)).state)
    }

    @Test
    fun `66 okuma gununden sonra mezuniyet gelir`() {
        val days = range(mon, 66)
        val s = HabitEngine.compute(days, 5, mon, mon.plusDays(65))
        assertTrue(s.graduated)
        assertFalse(HabitEngine.compute(range(mon, 65), 5, mon, mon.plusDays(64)).graduated)
    }

    @Test
    fun `gelecekteki tarihler sayilmaz`() {
        val days = setOf(mon, mon.plusDays(10))
        val s = HabitEngine.compute(days, 5, mon, mon.plusDays(2))
        assertEquals(1, s.totalReadingDays)
    }

    @Test
    fun `okuma gunu esigi bes dakika veya bir sayfadir`() {
        assertTrue(HabitEngine.countsAsReadingDay(minutes = 5, pages = 0))
        assertTrue(HabitEngine.countsAsReadingDay(minutes = 0, pages = 1))
        assertFalse(HabitEngine.countsAsReadingDay(minutes = 4, pages = 0))
    }
}
