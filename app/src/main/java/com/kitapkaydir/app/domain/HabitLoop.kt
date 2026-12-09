package com.kitapkaydir.app.domain

import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.BookWithStatus
import com.kitapkaydir.app.data.Prefs
import com.kitapkaydir.app.data.ReadingSession
import com.kitapkaydir.app.data.categoryEnum
import com.kitapkaydir.habit.DailyGoal
import com.kitapkaydir.habit.DayTotal
import com.kitapkaydir.habit.FinishEstimate
import com.kitapkaydir.habit.GoalUnit
import com.kitapkaydir.habit.GoalWeek
import com.kitapkaydir.habit.HabitEngine
import com.kitapkaydir.habit.HabitMoments
import com.kitapkaydir.habit.HabitSnapshot
import com.kitapkaydir.habit.WeeklyReport
import com.kitapkaydir.habit.dayTotals
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Bugün ekranındaki V3 alışkanlık döngüsü durumu: hedef halkası, haftalık özet, mezuniyet, geri dönüş. */
data class HabitLoopState(
    val dailyGoal: DailyGoal = DailyGoal.DEFAULT,
    val todayMinutes: Int = 0,
    val todayPages: Int = 0,
    val goalWeek: GoalWeek = GoalWeek(0, 5),
    val weekly: WeeklyReport? = null,
    val showGraduation: Boolean = false,
    val showWelcomeBack: Boolean = false,
    val freshWeek: Boolean = false,
    val estimates: Map<String, FinishEstimate.Result> = emptyMap(),
) {
    val progress: Float get() = dailyGoal.progress(todayMinutes, todayPages)
    val remaining: Int get() = dailyGoal.remaining(todayMinutes, todayPages)
    val goalMet: Boolean get() = dailyGoal.met(todayMinutes, todayPages)
}

/** Widget'ın gösterdiği her şey; ağ ya da kapak görseli gerektirmez. */
data class WidgetState(
    val streakWeeks: Int,
    val freshWeek: Boolean,
    val readToday: Boolean,
    val goalMet: Boolean,
    val remaining: Int,
    val unit: GoalUnit,
    val goalProgress: Float,
    val bookId: String?,
    val bookTitle: String?,
    val bookAuthor: String?,
    val bookPercent: Int?,
    val currentPage: Int?,
    val totalPages: Int?,
    /** Tipografik kapağın rengi (kitabın kategori rengi). */
    val coverColor: Long?,
) {
    companion object {
        val EMPTY = WidgetState(0, false, false, false, DailyGoal.DEFAULT_AMOUNT, GoalUnit.MINUTES, 0f, null, null, null, null, null, null, null)
    }
}

object HabitLoop {

    fun date(millis: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    fun totals(sessions: List<ReadingSession>, zone: ZoneId): Map<LocalDate, DayTotal> =
        dayTotals(sessions.map { Triple(date(it.startedAt, zone), it.minutes, it.pagesRead) })

    fun estimate(book: Book, currentPage: Int?, sessions: List<ReadingSession>, today: LocalDate, zone: ZoneId): FinishEstimate.Result? {
        val mine = sessions.filter { it.bookId == book.id }
        val pagesByDay = mine.groupBy { date(it.startedAt, zone) }.mapValues { (_, l) -> l.sumOf { it.pagesRead } }
        return FinishEstimate.of(currentPage, book.pages, pagesByDay, today)
    }

    fun state(
        sessions: List<ReadingSession>,
        readingDays: Set<LocalDate>,
        habit: HabitSnapshot?,
        weeklyGoal: Int,
        dailyGoal: DailyGoal,
        moments: Prefs.Moments,
        reading: List<BookWithStatus>,
        startDate: LocalDate,
        today: LocalDate,
        zone: ZoneId,
    ): HabitLoopState {
        val totals = totals(sessions, zone)
        val t = totals[today]
        // Motorla aynı: ilk okuma günü başlangıçtan önceyse (ör. içe aktarılan geçmiş) o gün esas alınır.
        val start = readingDays.minOrNull()?.let { minOf(it, startDate) } ?: startDate
        val weekStart = HabitEngine.weekStart(today)
        val lastWeekEnd = weekStart.minusDays(1)
        val weekly = if (WeeklyReport.isSummaryDay(today) && moments.summaryDismissedWeek != weekStart && !start.isAfter(lastWeekEnd)) {
            val past = readingDays.filter { !it.isAfter(lastWeekEnd) }.toSet()
            // Geçen hafta kapanmış sayılır (dinlenme günleri uygulanır): seri bu pazartesi itibarıyla, bu haftanın okumaları hariç.
            val streak = HabitEngine.compute(past, weeklyGoal, start, weekStart).streakWeeks
            WeeklyReport.lastWeek(today, totals, readingDays, weeklyGoal, dailyGoal, streak)
        } else {
            null
        }
        return HabitLoopState(
            dailyGoal = dailyGoal,
            todayMinutes = t?.minutes ?: 0,
            todayPages = t?.pages ?: 0,
            goalWeek = GoalWeek.of(dailyGoal, totals.values, weekStart, weeklyGoal),
            weekly = weekly,
            showGraduation = habit != null && HabitMoments.showGraduation(habit, moments.graduationCelebrated),
            showWelcomeBack = habit != null && HabitMoments.showWelcomeBack(habit, moments.welcomeBackDismissedOn, today),
            freshWeek = habit != null && HabitMoments.freshWeek(habit),
            estimates = reading.mapNotNull { r -> estimate(r.book, r.user?.currentPage, sessions, today, zone)?.let { r.book.id to it } }.toMap(),
        )
    }

    fun widget(habit: HabitSnapshot?, loop: HabitLoopState, current: BookWithStatus?): WidgetState {
        val est = current?.let { loop.estimates[it.book.id] }
        return WidgetState(
            streakWeeks = habit?.streakWeeks ?: 0,
            freshWeek = loop.freshWeek,
            readToday = habit?.readToday ?: false,
            goalMet = loop.goalMet,
            remaining = loop.remaining,
            unit = loop.dailyGoal.unit,
            goalProgress = loop.progress,
            bookId = current?.book?.id,
            bookTitle = current?.book?.title,
            bookAuthor = current?.book?.author,
            bookPercent = est?.percent,
            currentPage = current?.user?.currentPage,
            totalPages = current?.book?.pages,
            coverColor = current?.book?.categoryEnum?.color,
        )
    }
}
