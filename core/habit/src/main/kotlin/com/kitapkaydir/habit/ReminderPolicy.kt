package com.kitapkaydir.habit

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Akıllı hatırlatma kuralları (V3, madde 3). Saf Kotlin: saat dışarıdan verilir, gerçek zamana bağlı değildir.
 *
 * - Saat: son 14 gündeki okuma oturumlarının başlangıç saatlerinin medyanından 30 dk önce;
 *   veri yoksa kullanıcının seçtiği okuma anı.
 * - Sessiz saatler: 22:00–08:00; 13 yaş altı (7–12) için 21:00–08:00. Planlanan saat sessiz aralığa düşerse
 *   sabah 08:00'e ya da akşam sessiz saatin 15 dk öncesine çekilir.
 * - Günde en fazla 1 bildirim; o gün okuma kaydı varsa gönderilmez.
 * - Art arda 3 bildirim yanıtsız kalırsa (gönderildiği gün okuma olmadıysa) sıklık haftada 3'e düşer:
 *   herhangi 7 günlük pencerede en fazla 3 bildirim ve art arda iki gün yok. İlk okumada normale döner.
 */
object ReminderPolicy {
    const val LOOKBACK_DAYS = 14
    const val LEAD_MINUTES = 30
    const val QUIET_END = 8 * 60
    const val QUIET_START_ADULT = 22 * 60
    const val QUIET_START_CHILD = 21 * 60
    const val EVENING_MARGIN = 15
    const val IGNORE_LIMIT = 3
    const val REDUCED_PER_WEEK = 3

    data class Config(
        /** Kullanıcının seçtiği okuma anı (gün içindeki dakika). */
        val fallbackMinutes: Int,
        /** 13 yaş altı: sessiz saat 21:00'de başlar. */
        val child: Boolean,
        val enabled: Boolean = true,
    )

    data class History(
        /** Süreli okuma oturumlarının başlangıç anları. */
        val sessionStarts: List<LocalDateTime>,
        /** Okuma kaydı olan günler (hızlı kayıt dahil). */
        val readingDays: Set<LocalDate>,
        /** Bildirim gönderilen günler. */
        val sentDates: Set<LocalDate>,
    )

    enum class Skip { DISABLED, READ_TODAY, ALREADY_SENT, QUIET_HOURS, REDUCED_FREQUENCY }

    sealed interface Decision {
        data object Send : Decision
        data class Hold(val reason: Skip) : Decision
    }

    fun quietStart(child: Boolean): Int = if (child) QUIET_START_CHILD else QUIET_START_ADULT

    fun isQuiet(minuteOfDay: Int, child: Boolean): Boolean =
        minuteOfDay < QUIET_END || minuteOfDay >= quietStart(child)

    /** Sessiz aralığa düşen saati izinli aralığa çeker. */
    fun clamp(minuteOfDay: Int, child: Boolean): Int {
        val m = ((minuteOfDay % 1440) + 1440) % 1440
        return when {
            m < QUIET_END -> QUIET_END
            m >= quietStart(child) -> quietStart(child) - EVENING_MARGIN
            else -> m
        }
    }

    /** Son 14 günün (bugün hariç) oturum başlangıçlarının medyanı; veri yoksa null. */
    fun medianStart(date: LocalDate, sessionStarts: List<LocalDateTime>): Int? {
        val from = date.minusDays(LOOKBACK_DAYS.toLong())
        val minutes = sessionStarts
            .filter { val d = it.toLocalDate(); !d.isBefore(from) && d.isBefore(date) }
            .map { it.hour * 60 + it.minute }
            .sorted()
        if (minutes.isEmpty()) return null
        val n = minutes.size
        return if (n % 2 == 1) minutes[n / 2] else (minutes[n / 2 - 1] + minutes[n / 2]) / 2
    }

    /** [date] günü için planlanan bildirim saati (gün içindeki dakika, sessiz saat dışında). */
    fun plannedMinute(date: LocalDate, history: History, config: Config): Int {
        val base = medianStart(date, history.sessionStarts)?.let { it - LEAD_MINUTES } ?: config.fallbackMinutes
        return clamp(base, config.child)
    }

    fun plannedTime(date: LocalDate, history: History, config: Config): LocalDateTime {
        val m = plannedMinute(date, history, config)
        return date.atTime(LocalTime.of(m / 60, m % 60))
    }

    /** Son okumadan sonra gönderilip yanıtsız kalan bildirim sayısı ([today] hariç). */
    fun consecutiveIgnored(today: LocalDate, history: History): Int {
        val lastRead = history.readingDays.filter { it.isBefore(today) }.maxOrNull()
        return history.sentDates.count { it.isBefore(today) && (lastRead == null || it.isAfter(lastRead)) && it !in history.readingDays }
    }

    fun reduced(today: LocalDate, history: History): Boolean = consecutiveIgnored(today, history) >= IGNORE_LIMIT

    /** Bildirim anında son karar. */
    fun decide(now: LocalDateTime, history: History, config: Config): Decision {
        val today = now.toLocalDate()
        return when {
            !config.enabled -> Decision.Hold(Skip.DISABLED)
            today in history.readingDays -> Decision.Hold(Skip.READ_TODAY)
            today in history.sentDates -> Decision.Hold(Skip.ALREADY_SENT)
            isQuiet(now.hour * 60 + now.minute, config.child) -> Decision.Hold(Skip.QUIET_HOURS)
            reduced(today, history) && !reducedAllows(today, history) -> Decision.Hold(Skip.REDUCED_FREQUENCY)
            else -> Decision.Send
        }
    }

    private fun reducedAllows(today: LocalDate, history: History): Boolean {
        if (today.minusDays(1) in history.sentDates) return false
        val lastSix = (1..6).count { today.minusDays(it.toLong()) in history.sentDates }
        return lastSix < REDUCED_PER_WEEK
    }

    /**
     * Bir sonraki çalışma zamanı: bugünün planlanan saati henüz gelmediyse bugün, yoksa yarın.
     * Gün içinde bir kez çalışılır; karar [decide] ile o anda verilir.
     */
    fun nextRun(now: LocalDateTime, history: History, config: Config): LocalDateTime {
        val today = now.toLocalDate()
        val todayAt = plannedTime(today, history, config)
        if (todayAt.isAfter(now.plusSeconds(30)) && today !in history.sentDates) return todayAt
        return plannedTime(today.plusDays(1), history, config)
    }
}
