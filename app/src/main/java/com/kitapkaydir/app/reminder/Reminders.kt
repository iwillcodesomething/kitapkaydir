package com.kitapkaydir.app.reminder

import com.kitapkaydir.app.ui.L
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.kitapkaydir.app.KitapKaydirApp
import com.kitapkaydir.app.MainActivity
import com.kitapkaydir.app.R
import com.kitapkaydir.app.data.LibraryRepository
import com.kitapkaydir.app.data.Settings
import com.kitapkaydir.app.domain.Ages
import com.kitapkaydir.habit.ReminderPolicy
import com.kitapkaydir.habit.WeeklyReport
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Akıllı okuma hatırlatması (V3, madde 3). Kurallar `core/habit` içindeki [ReminderPolicy]'dedir:
 * - Saat: son 14 gündeki oturum başlangıçlarının medyanından 30 dk önce; veri yoksa seçilen okuma anı.
 * - Günde en fazla 1 bildirim; o gün okunduysa gönderilmez; sessiz saatler 22:00–08:00 (7–12 yaş: 21:00–08:00).
 * - Art arda 3 yanıtsız bildirimden sonra 7 günde en fazla 3.
 * - Davet eden dil; suçluluk ve kayıp dili yok ([ReminderTexts]). Ağ kullanılmaz.
 */
object Reminders {
    private const val WORK = "okuma-ani-hatirlatma"
    private const val CHANNEL = "okuma-ani"
    private const val NOTIFICATION_ID = 1001

    fun config(settings: Settings): ReminderPolicy.Config = ReminderPolicy.Config(
        fallbackMinutes = settings.momentMinutes,
        child = Ages.isChild(settings.ageRange),
        enabled = settings.onboarded && settings.remindersEnabled,
    )

    /** Cihazdaki oturumlardan ve gönderim günlüğünden hatırlatma geçmişi. */
    suspend fun history(repo: LibraryRepository, zone: ZoneId): ReminderPolicy.History {
        val sessions = repo.allSessions()
        return ReminderPolicy.History(
            sessionStarts = sessions.filter { it.minutes > 0 }.map { LocalDateTime.ofInstant(Instant.ofEpochMilli(it.startedAt), zone) },
            readingDays = repo.readingDays(sessions),
            sentDates = repo.prefs.reminderSentDays,
        )
    }

    /** Bir sonraki hatırlatma işini kurar (ayar, oturum ve her çalışmadan sonra çağrılır). */
    suspend fun schedule(context: Context, repo: LibraryRepository, clock: Clock = Clock.systemDefaultZone()) {
        val wm = WorkManager.getInstance(context)
        val settings = repo.prefs.settings.value
        val cfg = config(settings)
        if (!cfg.enabled) {
            wm.cancelUniqueWork(WORK)
            return
        }
        val now = LocalDateTime.now(clock)
        val next = ReminderPolicy.nextRun(now, history(repo, clock.zone), cfg)
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(Duration.between(now, next).toMillis().coerceAtLeast(0), TimeUnit.MILLISECONDS)
            .build()
        wm.enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, request)
    }

    /**
     * Planlanan anda çalışır: kurallar izin veriyorsa tek bildirimi gönderir ve günlüğe yazar.
     * Gönderilen metni (ya da null) döndürür. [clock] testte sabittir.
     */
    suspend fun runNow(context: Context, repo: LibraryRepository, clock: Clock = Clock.systemDefaultZone()): String? {
        val settings = repo.prefs.settings.value
        val now = LocalDateTime.now(clock)
        val today = now.toLocalDate()
        val decision = ReminderPolicy.decide(now, history(repo, clock.zone), config(settings))
        if (decision != ReminderPolicy.Decision.Send) return null
        val text = if (settings.weeklySummary && WeeklyReport.isSummaryDay(today)) {
            val weekStart = com.kitapkaydir.habit.HabitEngine.weekStart(today).minusWeeks(1)
            val days = repo.readingDays(repo.allSessions()).count { !it.isBefore(weekStart) && it.isBefore(weekStart.plusDays(7)) }
            weeklySummary(days, repo.prefs.weeklyGoal.value)
        } else {
            ReminderTexts.pick(today, repo.readingBooks().firstOrNull()?.book?.title)
        }
        if (!post(context, text)) return null
        repo.prefs.reminderSentDays = repo.prefs.reminderSentDays + today
        return text
    }

    /** Bir sonraki okuma anına kalan süre (bugün geçtiyse yarın). */
    fun delayUntil(momentMinutes: Int, now: LocalDateTime): Duration {
        val time = java.time.LocalTime.of((momentMinutes / 60).coerceIn(0, 23), (momentMinutes % 60).coerceIn(0, 59))
        var target = now.toLocalDate().atTime(time)
        if (!target.isAfter(now.plusSeconds(30))) target = target.plusDays(1)
        return Duration.between(now, target)
    }

    /** Kitap adı bilinmeden günün metni (V1 uyumluluğu). */
    fun message(@Suppress("UNUSED_PARAMETER") settings: Settings, date: java.time.LocalDate): String = ReminderTexts.pick(date, null)

    /** Pazartesi, haftalık özet açıksa günün tek bildirimi geçen haftanın özetidir. */
    fun weeklySummary(daysRead: Int, goal: Int): String = when {
        daysRead >= goal -> L.t("Geçen hafta $daysRead gün okudun ve hedefini tutturdun. Özetin hazır.", "You read $daysRead days last week and met your goal. Your summary is ready.")
        daysRead > 0 -> L.t("Geçen hafta $daysRead gün okudun. Haftalık özetin hazır.", "You read $daysRead days last week. Your weekly summary is ready.")
        else -> L.t("Yeni hafta, yeni sayfalar. 1 sayfa ile başlamaya ne dersin?", "New week, new pages. How about starting with 1 page?")
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun post(context: Context, text: String, id: Int = NOTIFICATION_ID): Boolean {
        if (!canNotify(context)) return false
        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, L.t("Okuma anı", "Reading moment"), NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = L.t("Seçtiğin okuma anında günde en fazla bir hatırlatma", "At most one reminder a day at your reading moment")
                },
            )
        }
        val intent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("KitapKaydır")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(intent)
            .setAutoCancel(true)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(id, notification)
            true
        } catch (e: SecurityException) {
            // İzin geri alındıysa sessizce geç.
            false
        }
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as KitapKaydirApp
        runCatching { Reminders.runNow(applicationContext, app.repository) }
        Reminders.schedule(applicationContext, app.repository)
        return Result.success()
    }
}
