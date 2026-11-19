package com.kitapkaydir.app.reminder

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
import com.kitapkaydir.app.data.Settings
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * Okuma anı hatırlatması (Yönerge v2, 3.7):
 * - Günde en fazla 1 hatırlatma, kullanıcının seçtiği okuma anında.
 * - O gün okuma kaydedildiyse gönderilmez.
 * - Davet eden dil; suçluluk ve kayıp dili yok.
 */
object Reminders {
    private const val WORK = "okuma-ani-hatirlatma"
    private const val CHANNEL = "okuma-ani"
    private const val NOTIFICATION_ID = 1001
    private const val SUMMARY_ID = 1002

    /** Pazar akşamı haftalık özet de aynı işle gönderilir. */
    fun schedule(context: Context, settings: Settings, now: LocalDateTime = LocalDateTime.now()) {
        val wm = WorkManager.getInstance(context)
        if (!settings.onboarded || !settings.remindersEnabled) {
            wm.cancelUniqueWork(WORK)
            return
        }
        val delay = delayUntil(settings.momentMinutes, now)
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
            .build()
        wm.enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, request)
    }

    /** Bir sonraki okuma anına kalan süre (bugün geçtiyse yarın). */
    fun delayUntil(momentMinutes: Int, now: LocalDateTime): Duration {
        val time = LocalTime.of((momentMinutes / 60).coerceIn(0, 23), (momentMinutes % 60).coerceIn(0, 59))
        var target = now.toLocalDate().atTime(time)
        if (!target.isAfter(now.plusSeconds(30))) target = target.plusDays(1)
        return Duration.between(now, target)
    }

    /** Kullanıcının okuma anına göre dönüşümlü, suçlamayan mesajlar. */
    fun message(settings: Settings, date: LocalDate): String {
        val anchor = settings.momentAnchor.replaceFirstChar { it.lowercase() }
        val options = listOf(
            "Okuma anın geldi. 1 sayfa bile yeter.",
            "Kitabın seni bekliyor; 5 dakika yeter.",
            "Bugün $anchor birkaç sayfaya ne dersin?",
            "Kaldığın yer seni bekliyor. 2 sayfa ile devam et.",
            "Küçük bir okuma molası, günün en güzel anı olabilir.",
        )
        return options[date.dayOfYear % options.size]
    }

    fun weeklySummary(daysRead: Int, goal: Int): String = when {
        daysRead >= goal -> "Bu hafta $daysRead gün okudun ve hedefini tutturdun. Tebrikler!"
        daysRead > 0 -> "Bu hafta $daysRead gün okudun. Yeni hafta yeni bir başlangıç."
        else -> "Yeni hafta, yeni sayfalar. Pazartesi 1 sayfa ile başlamaya ne dersin?"
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun post(context: Context, text: String, id: Int = NOTIFICATION_ID) {
        if (!canNotify(context)) return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Okuma anı", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Seçtiğin okuma anında günde en fazla bir hatırlatma"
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
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            // İzin geri alındıysa sessizce geç.
        }
    }

    const val SUMMARY_NOTIFICATION_ID = SUMMARY_ID
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as KitapKaydirApp
        val repo = app.repository
        val settings = repo.prefs.settings.value
        val today = LocalDate.now()
        if (settings.remindersEnabled && !repo.hasReadToday()) {
            Reminders.post(applicationContext, Reminders.message(settings, today))
        }
        if (settings.weeklySummary && today.dayOfWeek == DayOfWeek.SUNDAY) {
            val days = repo.readingDaysThisWeek()
            Reminders.post(
                applicationContext,
                Reminders.weeklySummary(days, repo.prefs.weeklyGoal.value),
                Reminders.SUMMARY_NOTIFICATION_ID,
            )
        }
        Reminders.schedule(applicationContext, settings)
        return Result.success()
    }
}
