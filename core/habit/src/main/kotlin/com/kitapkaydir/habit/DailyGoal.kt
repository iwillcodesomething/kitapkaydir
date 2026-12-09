package com.kitapkaydir.habit

import java.time.LocalDate
import kotlin.math.ceil

/** Günlük hedefin birimi: dakika ya da sayfa. */
enum class GoalUnit { MINUTES, PAGES }

/**
 * Günlük okuma hedefi (V3). Kullanıcı 5 / 10 / 20 dakika ya da sayfa seçer; varsayılan 10 dakikadır.
 *
 * Hedef seriyi kırmak için değil, günü görünür kılmak içindir: seri yine "okuma günü" kuralıyla
 * (5 dakika veya 1 sayfa) sayılır. Günlük hedef haftalık değerlendirilir: haftada kaç gün tutturuldu?
 */
data class DailyGoal(
    val amount: Int = DEFAULT_AMOUNT,
    val unit: GoalUnit = GoalUnit.MINUTES,
) {
    init {
        require(amount > 0) { "Günlük hedef pozitif olmalı" }
    }

    private fun done(minutes: Int, pages: Int): Int = if (unit == GoalUnit.MINUTES) minutes else pages

    /** Halka göstergesi için 0..1 arası ilerleme. */
    fun progress(minutes: Int, pages: Int): Float =
        (done(minutes, pages).coerceAtLeast(0).toFloat() / amount).coerceIn(0f, 1f)

    /** Hedefe kalan miktar (dakika ya da sayfa); hedef tuttuysa 0. */
    fun remaining(minutes: Int, pages: Int): Int = (amount - done(minutes, pages)).coerceAtLeast(0)

    fun met(minutes: Int, pages: Int): Boolean = done(minutes, pages) >= amount

    companion object {
        const val DEFAULT_AMOUNT = 10
        val OPTIONS = listOf(5, 10, 20)
        val DEFAULT = DailyGoal()
    }
}

/** Bir günün okuma toplamı. */
data class DayTotal(val date: LocalDate, val minutes: Int, val pages: Int)

/** Günlük hedefin haftalık değerlendirmesi. */
data class GoalWeek(
    /** Bu hafta günlük hedefin tutturulduğu gün sayısı. */
    val daysMet: Int,
    /** Haftalık gün hedefi (seri hedefiyle aynı). */
    val weeklyDays: Int,
) {
    val complete: Boolean get() = daysMet >= weeklyDays

    companion object {
        fun of(goal: DailyGoal, totals: Collection<DayTotal>, weekStart: LocalDate, weeklyDays: Int): GoalWeek {
            val end = weekStart.plusDays(6)
            val met = totals.count { !it.date.isBefore(weekStart) && !it.date.isAfter(end) && goal.met(it.minutes, it.pages) }
            return GoalWeek(met, weeklyDays)
        }
    }
}

/** Gün gün toplamlar: aynı günün oturumları birleştirilir. */
fun dayTotals(entries: Iterable<Triple<LocalDate, Int, Int>>): Map<LocalDate, DayTotal> =
    entries.groupBy({ it.first }) { it }
        .mapValues { (d, list) -> DayTotal(d, list.sumOf { it.second }, list.sumOf { it.third }) }

/**
 * Kitap ilerlemesi ve tahmini bitiş ("bu hızla 12 günde biter").
 * Hız, son 14 günde okunan sayfaların takvim gününe bölünmesiyle bulunur; kitap daha yeni başladıysa
 * başlangıçtan bugüne geçen gün sayısı kullanılır. Sayfa sayısı bilinmiyorsa tahmin yapılmaz (uydurma yok).
 */
object FinishEstimate {
    const val WINDOW_DAYS = 14

    data class Result(val currentPage: Int, val totalPages: Int, val percent: Int, val daysLeft: Int?)

    fun of(
        currentPage: Int?,
        totalPages: Int?,
        pagesByDay: Map<LocalDate, Int>,
        today: LocalDate,
        firstReadDate: LocalDate? = pagesByDay.keys.minOrNull(),
    ): Result? {
        if (currentPage == null || totalPages == null || totalPages <= 0) return null
        val page = currentPage.coerceIn(0, totalPages)
        val percent = (page * 100 / totalPages).coerceIn(0, 100)
        val left = totalPages - page
        if (left == 0) return Result(page, totalPages, 100, 0)
        val windowStart = today.minusDays((WINDOW_DAYS - 1).toLong())
        val pages = pagesByDay.filterKeys { !it.isBefore(windowStart) && !it.isAfter(today) }.values.sum()
        if (pages <= 0) return Result(page, totalPages, percent, null)
        val start = maxOf(windowStart, firstReadDate ?: windowStart)
        val days = (java.time.temporal.ChronoUnit.DAYS.between(start, today).toInt() + 1).coerceIn(1, WINDOW_DAYS)
        val perDay = pages.toDouble() / days
        return Result(page, totalPages, percent, ceil(left / perDay).toInt().coerceAtLeast(1))
    }
}
