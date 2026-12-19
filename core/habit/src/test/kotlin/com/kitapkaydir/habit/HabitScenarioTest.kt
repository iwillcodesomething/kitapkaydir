package com.kitapkaydir.habit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** V3 ölçüt 1: 60 günlük senaryolarda seri değerleri gün gün beklenenle birebir aynıdır. */
class HabitScenarioTest {

    private fun run(s: Scenario60): List<HabitSnapshot> =
        (0 until Scenarios60.DAYS).map { d ->
            HabitEngine.compute(Scenarios60.readingDaysUpTo(s, d), s.weeklyGoal, Scenarios60.START, Scenarios60.date(d))
        }

    private fun check(s: Scenario60) {
        assertEquals("${s.key}: beklenen liste 60 gün olmalı", Scenarios60.DAYS, s.expectedStreak.size)
        val actual = run(s).map { it.streakWeeks }
        val diffs = actual.indices.filter { actual[it] != s.expectedStreak[it] }
        assertTrue(
            "${s.key}: ${diffs.size} günde fark; ilk farklar: " +
                diffs.take(5).joinToString { "gün $it (${Scenarios60.date(it)}) beklenen ${s.expectedStreak[it]} ölçülen ${actual[it]}" },
            diffs.isEmpty(),
        )
        assertEquals("${s.key}: kullanılan dinlenme günü", s.expectedRestUsed, run(s).last().restDaysUsed)
    }

    @Test fun duzenli() = check(Scenarios60.regular)
    @Test fun aralikli() = check(Scenarios60.intermittent)
    @Test fun birakipDonen() = check(Scenarios60.dropout)
    @Test fun tatil() = check(Scenarios60.holiday)

    @Test
    fun `birakip donende durumlar suclamasiz gecis yapar ve toplam okuma gunu korunur`() {
        val snaps = run(Scenarios60.dropout)
        assertEquals(HabitState.READ_TODAY, snaps[18].state) // son okuma cuma
        assertEquals(HabitState.MISSED_YESTERDAY, snaps[20].state)
        assertEquals(HabitState.COMEBACK, snaps[21].state)
        assertEquals(HabitState.COMEBACK, snaps[32].state) // 14 gün: henüz uzun ara değil
        assertEquals(HabitState.LONG_BREAK, snaps[33].state) // 15 gün
        assertEquals(15, snaps[34].totalReadingDays) // ara boyunca toplam sıfırlanmaz
        assertEquals(HabitState.READ_TODAY, snaps[35].state)
        // Gün 25'ten itibaren (7+ gün ara) "tekrar hoş geldin / yeni hafta" ekranı gösterilir.
        assertTrue(HabitMoments.showWelcomeBack(snaps[25], null, Scenarios60.date(25)))
        assertTrue(!HabitMoments.showWelcomeBack(snaps[24], null, Scenarios60.date(24)))
        assertTrue(HabitMoments.freshWeek(snaps[30])) // seri 0 → "yeni hafta" gösterimi
    }

    @Test
    fun `tatilde dinlenme gunleri seriyi korur`() {
        val snaps = run(Scenarios60.holiday)
        assertEquals(2, snaps[27].restDaysBanked) // tatil sürerken haklar duruyor
        assertEquals(4, snaps[28].streakWeeks)
        assertEquals(0, snaps[28].restDaysBanked)
    }
}
