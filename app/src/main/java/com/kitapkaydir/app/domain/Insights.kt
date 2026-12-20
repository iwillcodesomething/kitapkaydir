package com.kitapkaydir.app.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * V7: okuma içgörüleri. Saf Kotlin, Android'e bağımlı değil; ekranlar yalnız sonuçları gösterir.
 *
 * Kurallar:
 * - "Bitirilen kitap" = bitirme tarihi o yıla düşen okuma kaydı (V6). Yeniden okuma ayrı sayılır; bitirme tarihi
 *   bilinmeyen kitaplara tarih uydurulmaz (Keşfet'te "okudum" denen geçmiş okumalar yıllık sayıma girmez).
 * - Gün, cihazın saat diliminde hesaplanır (oturumun başladığı yerel gün).
 */
object Insights {

    data class BookInfo(
        val id: String,
        val title: String,
        val author: String,
        val category: String,
        val pages: Int?,
        val themes: List<String> = emptyList(),
        val rating: Int? = null,
    )

    data class Period(val bookId: String, val startedAt: Long?, val finishedAt: Long?)

    data class Session(val startedAt: Long, val minutes: Int, val pagesRead: Int)

    data class Finished(val book: BookInfo, val finishedOn: LocalDate, val days: Int?)

    data class GoalProgress(
        val year: Int,
        val goal: Int,
        val finished: Int,
        /** Yılın geçen kısmına göre bugüne kadar beklenen (kesirli). */
        val expected: Double,
    ) {
        /** Pozitif: hedefin önünde, negatif: gerisinde (en yakın tam kitaba yuvarlanır). */
        val ahead: Int get() = if (goal <= 0) 0 else kotlin.math.round(finished - expected).toInt()
        val fraction: Float get() = if (goal <= 0) 0f else (finished / goal.toFloat()).coerceAtMost(1f)
    }

    data class Calendar(
        val start: LocalDate,
        val end: LocalDate,
        val minutes: Map<LocalDate, Int>,
        val longestStreak: Int,
        val activeDays: Int,
        val bestWeekday: DayOfWeek?,
        val bestHour: Int?,
    )

    data class YearSummary(
        val year: Int,
        val finished: List<Finished>,
        val distinctBooks: Int,
        val rereads: Int,
        val pages: Int,
        val minutes: Int,
        val readingDays: Int,
        val perMonth: IntArray,
        val categories: List<Pair<String, Int>>,
        val themes: List<Pair<String, Int>>,
        val authors: List<Pair<String, Int>>,
        val favourite: Finished?,
        val longest: Finished?,
        val fastest: Finished?,
        val longestStreak: Int,
    ) {
        val isEmpty: Boolean get() = finished.isEmpty() && minutes == 0
    }

    private fun day(ms: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    fun finishedIn(year: Int, periods: List<Period>, books: Map<String, BookInfo>, zone: ZoneId): List<Finished> =
        periods.mapNotNull { p ->
            val f = p.finishedAt ?: return@mapNotNull null
            val d = day(f, zone)
            if (d.year != year) return@mapNotNull null
            val b = books[p.bookId] ?: return@mapNotNull null
            val days = p.startedAt?.let { s -> (java.time.temporal.ChronoUnit.DAYS.between(day(s, zone), d) + 1).toInt().takeIf { it >= 1 } }
            Finished(b, d, days)
        }.sortedWith(compareBy({ it.finishedOn }, { it.book.id }))

    fun goal(year: Int, goal: Int, today: LocalDate, periods: List<Period>, books: Map<String, BookInfo>, zone: ZoneId): GoalProgress {
        val finished = finishedIn(year, periods, books, zone).size
        val daysInYear = LocalDate.of(year, 12, 31).dayOfYear
        val elapsed = when {
            today.year < year -> 0
            today.year > year -> daysInYear
            else -> today.dayOfYear
        }
        return GoalProgress(year, goal, finished, goal * elapsed / daysInYear.toDouble())
    }

    fun streak(days: Set<LocalDate>): Int {
        var best = 0
        for (d in days) {
            if (d.minusDays(1) in days) continue
            var n = 1
            while (d.plusDays(n.toLong()) in days) n++
            if (n > best) best = n
        }
        return best
    }

    /** Son [weeks] hafta (bugün dahil, pazartesiden başlayan haftalar) için gün başına okuma dakikası. */
    fun calendar(sessions: List<Session>, today: LocalDate, zone: ZoneId, weeks: Int = 53): Calendar {
        val start = today.with(DayOfWeek.MONDAY).minusWeeks((weeks - 1).toLong())
        val minutes = HashMap<LocalDate, Int>()
        val byWeekday = IntArray(7)
        val byHour = IntArray(24)
        for (s in sessions) {
            val zdt = Instant.ofEpochMilli(s.startedAt).atZone(zone)
            val d = zdt.toLocalDate()
            if (d.isBefore(start) || d.isAfter(today)) continue
            if (s.minutes <= 0 && s.pagesRead <= 0) continue
            minutes[d] = (minutes[d] ?: 0) + s.minutes
            byWeekday[d.dayOfWeek.value - 1] += s.minutes
            byHour[zdt.hour] += s.minutes
        }
        val bestWd = byWeekday.indices.maxByOrNull { byWeekday[it] }?.takeIf { byWeekday[it] > 0 }?.let { DayOfWeek.of(it + 1) }
        val bestH = byHour.indices.maxByOrNull { byHour[it] }?.takeIf { byHour[it] > 0 }
        return Calendar(start, today, minutes, streak(minutes.keys), minutes.size, bestWd, bestH)
    }

    private fun <T> top(items: List<T>, n: Int): List<Pair<T, Int>> =
        items.groupingBy { it }.eachCount().toList().sortedWith(compareByDescending<Pair<T, Int>> { it.second }.thenBy { it.first.toString() }).take(n)

    fun year(
        year: Int,
        periods: List<Period>,
        sessions: List<Session>,
        books: Map<String, BookInfo>,
        zone: ZoneId,
    ): YearSummary {
        val finished = finishedIn(year, periods, books, zone)
        val yearSessions = sessions.filter { day(it.startedAt, zone).year == year && (it.minutes > 0 || it.pagesRead > 0) }
        val sessionDays = yearSessions.map { day(it.startedAt, zone) }.toSet()
        val perMonth = IntArray(12)
        finished.forEach { perMonth[it.finishedOn.monthValue - 1]++ }
        val distinct = finished.map { it.book.id }.toSet().size
        // Sayfa: bitirilen kitapların sayfa toplamı ile yıl içinde oturumlarda kaydedilen sayfadan büyüğü. İkisi
        // aynı okumayı sayabildiği için toplanmaz; sayfa sayısı bilinmeyen kitaplarda oturum kaydı esas olur.
        val bookPages = finished.sumOf { it.book.pages ?: 0 }
        val pages = maxOf(bookPages, yearSessions.sumOf { it.pagesRead })
        val favourite = finished.filter { (it.book.rating ?: 0) > 0 }
            .maxWithOrNull(compareBy<Finished>({ it.book.rating ?: 0 }, { it.finishedOn }))
        val longest = finished.filter { it.book.pages != null }.maxWithOrNull(compareBy<Finished>({ it.book.pages ?: 0 }, { it.finishedOn }))
        val fastest = finished.filter { it.days != null && (it.book.pages ?: 0) > 0 }
            .minWithOrNull(compareBy<Finished>({ it.days!! }, { -(it.book.pages ?: 0) }))
        return YearSummary(
            year = year,
            finished = finished,
            distinctBooks = distinct,
            rereads = finished.size - distinct,
            pages = pages,
            minutes = yearSessions.sumOf { it.minutes },
            readingDays = sessionDays.size,
            perMonth = perMonth,
            categories = top(finished.map { it.book.category }, 5),
            themes = top(finished.flatMap { it.book.themes }, 5),
            authors = top(finished.map { it.book.author }, 5),
            favourite = favourite,
            longest = longest,
            fastest = fastest,
            longestStreak = streak(sessionDays),
        )
    }

    /** Özeti gösterilebilecek yıllar (bitirilen okuma ya da oturum olan), yeniden eskiye. */
    fun years(periods: List<Period>, sessions: List<Session>, zone: ZoneId): List<Int> =
        (periods.mapNotNull { it.finishedAt }.map { day(it, zone).year } + sessions.map { day(it.startedAt, zone).year })
            .distinct().sortedDescending()
}
