package com.kitapkaydir.habit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DailyGoalTest {
    private val mon = LocalDate.of(2026, 1, 5)

    @Test
    fun `varsayilan hedef 10 dakikadir ve secenekler 5 10 20`() {
        assertEquals(10, DailyGoal.DEFAULT.amount)
        assertEquals(GoalUnit.MINUTES, DailyGoal.DEFAULT.unit)
        assertEquals(listOf(5, 10, 20), DailyGoal.OPTIONS)
    }

    @Test
    fun `halka ilerlemesi ve kalan miktar`() {
        val g = DailyGoal(10)
        assertEquals(0.5f, g.progress(5, 40), 0.001f)
        assertEquals(5, g.remaining(5, 40))
        assertFalse(g.met(9, 100))
        assertTrue(g.met(12, 0))
        assertEquals(1f, g.progress(30, 0), 0.001f)
        val p = DailyGoal(20, GoalUnit.PAGES)
        assertEquals(15, p.remaining(60, 5))
        assertTrue(p.met(0, 20))
    }

    @Test
    fun `hedef haftalik degerlendirilir`() {
        val g = DailyGoal(10)
        val totals = listOf(
            DayTotal(mon, 12, 5), DayTotal(mon.plusDays(1), 5, 3), DayTotal(mon.plusDays(2), 10, 4),
            DayTotal(mon.plusDays(7), 30, 10), // sonraki hafta sayılmaz
        )
        val w = GoalWeek.of(g, totals, mon, weeklyDays = 3)
        assertEquals(2, w.daysMet)
        assertFalse(w.complete)
    }

    @Test
    fun `ayni gunun oturumlari birlestirilir`() {
        val m = dayTotals(listOf(Triple(mon, 4, 2), Triple(mon, 7, 3), Triple(mon.plusDays(1), 5, 1)))
        assertEquals(DayTotal(mon, 11, 5), m[mon])
    }

    @Test
    fun `tahmini bitis son 14 gun hizina gore`() {
        val today = mon.plusDays(20)
        // Son 14 günde 7 gün × 10 sayfa = 70 sayfa → günde 5 sayfa; kalan 60 sayfa → 12 gün.
        val pages = (0 until 14 step 2).associate { today.minusDays(it.toLong()) to 10 }
        val r = FinishEstimate.of(currentPage = 190, totalPages = 250, pagesByDay = pages, today = today, firstReadDate = mon)!!
        assertEquals(76, r.percent)
        assertEquals(12, r.daysLeft)
    }

    @Test
    fun `yeni baslanan kitapta hiz baslangictan hesaplanir`() {
        val today = mon.plusDays(1)
        val r = FinishEstimate.of(40, 200, mapOf(mon to 20, today to 20), today)!!
        assertEquals(8, r.daysLeft) // 40 sayfa / 2 gün = 20/gün; kalan 160 → 8 gün
    }

    @Test
    fun `sayfa sayisi bilinmiyorsa tahmin yok`() {
        assertNull(FinishEstimate.of(40, null, mapOf(mon to 20), mon))
        assertNull(FinishEstimate.of(40, 200, emptyMap(), mon)!!.daysLeft)
        assertEquals(0, FinishEstimate.of(200, 200, emptyMap(), mon)!!.daysLeft)
    }

    @Test
    fun `haftalik ozet gecen haftayi ve tek oneriyi verir`() {
        val today = mon.plusDays(7) // pazartesi
        assertTrue(WeeklyReport.isSummaryDay(today))
        assertFalse(WeeklyReport.isSummaryDay(today.plusDays(1)))
        val totals = dayTotals(listOf(Triple(mon, 12, 8), Triple(mon.plusDays(1), 6, 4), Triple(mon.plusDays(3), 15, 10), Triple(today, 30, 30)))
        val r = WeeklyReport.lastWeek(today, totals, totals.keys, weeklyGoal = 3, dailyGoal = DailyGoal(10), streakWeeks = 2)
        assertEquals(mon, r.weekStart)
        assertEquals(33, r.minutes)
        assertEquals(22, r.pages)
        assertEquals(3, r.readingDays)
        assertEquals(2, r.goalDaysMet)
        assertEquals(WeeklyTip.LONGER_SESSIONS, r.tip)
        val none = WeeklyReport.lastWeek(today, emptyMap(), emptySet(), 3, DailyGoal(10), 0)
        assertEquals(WeeklyTip.START_SMALL, none.tip)
        val few = WeeklyReport.lastWeek(today, totals, totals.keys, 5, DailyGoal(10), 0)
        assertEquals(WeeklyTip.ADD_ONE_DAY, few.tip)
    }

    @Test
    fun `mezuniyet bir kez kutlanir`() {
        val days = (0 until 66).map { mon.plusDays(it.toLong()) }.toSet()
        val s = HabitEngine.compute(days, 5, mon, mon.plusDays(65))
        assertTrue(HabitMoments.showGraduation(s, alreadyCelebrated = false))
        assertFalse(HabitMoments.showGraduation(s, alreadyCelebrated = true))
    }
}
