package com.kitapkaydir.habit

import java.time.DayOfWeek
import java.time.LocalDate

/** Bir sonraki hafta için tek öneri (haftalık özet kartı). */
enum class WeeklyTip {
    /** Hiç okunmadı: 1 sayfa ile başlamak. */
    START_SMALL,

    /** Hedefin altında kalındı: tek gün eklemek. */
    ADD_ONE_DAY,

    /** Hedef tuttu ama oturumlar kısa: günlük hedefe 5 dakika eklemeyi denemek. */
    LONGER_SESSIONS,

    /** Hedef tuttu: aynı ritmi sürdürmek. */
    KEEP_RHYTHM,
}

/**
 * Pazartesi gösterilen haftalık özet: geçen haftanın dakikası, sayfası, okuma günü, serisi ve tek öneri.
 * Ağ ya da sunucu gerektirmez; cihazdaki oturumlardan hesaplanır.
 */
data class WeeklyReport(
    val weekStart: LocalDate,
    val minutes: Int,
    val pages: Int,
    val readingDays: Int,
    val weeklyGoal: Int,
    val goalDaysMet: Int,
    val streakWeeks: Int,
    val tip: WeeklyTip,
) {
    val weekEnd: LocalDate get() = weekStart.plusDays(6)

    companion object {
        /** Bugün pazartesi ise özet gösterilir (V3 kapsamı: "Pazartesi, uygulama içi"). */
        fun isSummaryDay(today: LocalDate): Boolean = today.dayOfWeek == DayOfWeek.MONDAY

        /**
         * [today] tarihinden önceki tam haftanın özeti. [streakWeeks] o haftanın sonundaki seridir
         * (çağıran taraf [HabitEngine.compute] ile hafta sonu itibarıyla hesaplar).
         */
        fun lastWeek(
            today: LocalDate,
            totals: Map<LocalDate, DayTotal>,
            readingDays: Set<LocalDate>,
            weeklyGoal: Int,
            dailyGoal: DailyGoal,
            streakWeeks: Int,
        ): WeeklyReport {
            val start = HabitEngine.weekStart(today).minusWeeks(1)
            val end = start.plusDays(6)
            val inWeek = totals.values.filter { !it.date.isBefore(start) && !it.date.isAfter(end) }
            val days = readingDays.count { !it.isBefore(start) && !it.isAfter(end) }
            val minutes = inWeek.sumOf { it.minutes }
            val met = inWeek.count { dailyGoal.met(it.minutes, it.pages) }
            val tip = when {
                days == 0 -> WeeklyTip.START_SMALL
                days < weeklyGoal -> WeeklyTip.ADD_ONE_DAY
                dailyGoal.unit == GoalUnit.MINUTES && met < days -> WeeklyTip.LONGER_SESSIONS
                else -> WeeklyTip.KEEP_RHYTHM
            }
            return WeeklyReport(start, minutes, inWeek.sumOf { it.pages }, days, weeklyGoal, met, streakWeeks, tip)
        }
    }
}

/** 66. gün mezuniyeti ve uzun aradan dönüş için ekran kararları (V3, madde 6). */
object HabitMoments {
    /** 7 gün ve üzeri aradan sonra suçlamasız "kaldığın yerden devam / yeni hafta" ekranı. */
    const val WELCOME_BACK_DAYS = 7

    fun showGraduation(snapshot: HabitSnapshot, alreadyCelebrated: Boolean): Boolean =
        snapshot.graduated && !alreadyCelebrated

    fun showWelcomeBack(snapshot: HabitSnapshot, dismissedOn: LocalDate?, today: LocalDate): Boolean {
        val gap = snapshot.daysSinceLastRead ?: return false
        return !snapshot.readToday && gap >= WELCOME_BACK_DAYS && dismissedOn != today
    }

    /**
     * Seri 0 iken "0 haftalık seri" yerine "yeni hafta" gösterilir: kullanıcı sıfırlanmış hissetmesin.
     * Toplam okuma günü hiçbir zaman sıfırlanmaz ve ayrıca gösterilir.
     */
    fun freshWeek(snapshot: HabitSnapshot): Boolean =
        snapshot.streakWeeks == 0 && snapshot.totalReadingDays > 0
}
