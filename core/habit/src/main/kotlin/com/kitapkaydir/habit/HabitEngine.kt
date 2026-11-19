package com.kitapkaydir.habit

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * Okuma alışkanlığının o anki durumu.
 *
 * Kurallar KitapKaydır yönergesi v2, Bölüm 3'e dayanır:
 * - Seri haftalıktır; haftalık hedef tutturuldukça seri bir hafta uzar.
 * - Her 7 okuma gününde 1 dinlenme günü kazanılır, en fazla 2 tanesi biriktirilir.
 * - Toplam okuma günü asla sıfırlanmaz.
 * - 66 okuma gününden sonra kullanıcı "mezun" olur; seri geri plana alınır.
 */
enum class HabitState {
    /** Henüz hiç okuma kaydı yok. */
    NOT_STARTED,

    /** Bugün okuma kaydedildi. */
    READ_TODAY,

    /** Dün okundu, bugün henüz okunmadı. */
    ON_TRACK,

    /** Bir gün kaçırıldı: "iki gün üst üste kaçırma" hatırlatması. */
    MISSED_YESTERDAY,

    /** İki veya daha fazla gün kaçırıldı: geri dönüş akışı. */
    COMEBACK,

    /** 14 günden uzun ara: yeniden başlama seçenekleri sunulur. */
    LONG_BREAK,
}

data class HabitSnapshot(
    val streakWeeks: Int,
    val weeklyGoal: Int,
    val currentWeekGoal: Int,
    val currentWeekReadDates: Set<LocalDate>,
    val restDaysBanked: Int,
    val restDaysUsed: Int,
    val totalReadingDays: Int,
    val readToday: Boolean,
    val daysSinceLastRead: Int?,
    val state: HabitState,
    val graduated: Boolean,
) {
    val currentWeekDays: Int get() = currentWeekReadDates.size
    val currentWeekComplete: Boolean get() = currentWeekDays >= currentWeekGoal
}

object HabitRules {
    const val REST_DAY_EVERY_READING_DAYS = 7
    const val MAX_REST_DAYS_BANKED = 2
    const val GRADUATION_READING_DAYS = 66
    const val LONG_BREAK_DAYS = 14
    const val DEFAULT_MIN_MINUTES = 5
    const val DEFAULT_MIN_PAGES = 1
}

object HabitEngine {

    fun weekStart(date: LocalDate): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** Bir oturumun "okuma günü" sayılıp sayılmayacağı: 5 dakika veya 1 sayfa yeterlidir. */
    fun countsAsReadingDay(
        minutes: Int,
        pages: Int,
        minMinutes: Int = HabitRules.DEFAULT_MIN_MINUTES,
        minPages: Int = HabitRules.DEFAULT_MIN_PAGES,
    ): Boolean = minutes >= minMinutes || pages >= minPages

    fun compute(
        readingDays: Set<LocalDate>,
        weeklyGoal: Int,
        startDate: LocalDate,
        today: LocalDate,
    ): HabitSnapshot {
        require(weeklyGoal in 1..7) { "Haftalık hedef 1 ile 7 arasında olmalı" }

        val days = readingDays.filter { !it.isAfter(today) }.toSortedSet()
        val total = days.size
        val readToday = today in days
        val lastRead = if (days.isEmpty()) null else days.last()
        val daysSince = lastRead?.let { ChronoUnit.DAYS.between(it, today).toInt() }

        val effectiveStart = if (days.isEmpty()) startDate else minOf(startDate, days.first())
        val firstWeekStart = weekStart(effectiveStart)
        val currentWeekStart = weekStart(today)

        var streak = 0
        var bank = 0
        var earned = 0
        var used = 0
        var counted = 0

        fun goalFor(weekStartDate: LocalDate): Int {
            // Kullanıcı haftanın ortasında başladıysa ilk haftanın hedefi orantılanır.
            val available = if (weekStartDate == firstWeekStart) {
                ChronoUnit.DAYS.between(effectiveStart, weekStartDate.plusDays(6)).toInt() + 1
            } else {
                7
            }
            return minOf(weeklyGoal, available.coerceAtLeast(1))
        }

        fun earn() {
            val newEarned = counted / HabitRules.REST_DAY_EVERY_READING_DAYS
            if (newEarned > earned) {
                bank = minOf(HabitRules.MAX_REST_DAYS_BANKED, bank + (newEarned - earned))
                earned = newEarned
            }
        }

        var ws = firstWeekStart
        while (ws.isBefore(currentWeekStart)) {
            val we = ws.plusDays(6)
            val inWeek = days.count { !it.isBefore(ws) && !it.isAfter(we) }
            counted += inWeek
            earn()
            val goal = goalFor(ws)
            if (inWeek >= goal) {
                streak++
            } else {
                val shortfall = goal - inWeek
                if (shortfall <= bank) {
                    bank -= shortfall
                    used += shortfall
                    streak++
                } else {
                    streak = 0
                }
            }
            ws = ws.plusWeeks(1)
        }

        val currentWeekDates = days.filter { !it.isBefore(currentWeekStart) }.toSet()
        counted += currentWeekDates.size
        earn()
        val currentGoal = goalFor(currentWeekStart)
        // Süren hafta seriyi asla kırmaz; yalnızca hedef tutunca seriye eklenir.
        if (currentWeekDates.size >= currentGoal) streak++

        val state = when {
            total == 0 -> HabitState.NOT_STARTED
            readToday -> HabitState.READ_TODAY
            daysSince != null && daysSince > HabitRules.LONG_BREAK_DAYS -> HabitState.LONG_BREAK
            daysSince != null && daysSince - 1 >= 2 -> HabitState.COMEBACK
            daysSince != null && daysSince - 1 == 1 -> HabitState.MISSED_YESTERDAY
            else -> HabitState.ON_TRACK
        }

        return HabitSnapshot(
            streakWeeks = streak,
            weeklyGoal = weeklyGoal,
            currentWeekGoal = currentGoal,
            currentWeekReadDates = currentWeekDates,
            restDaysBanked = bank,
            restDaysUsed = used,
            totalReadingDays = total,
            readToday = readToday,
            daysSinceLastRead = daysSince,
            state = state,
            graduated = total >= HabitRules.GRADUATION_READING_DAYS,
        )
    }
}
