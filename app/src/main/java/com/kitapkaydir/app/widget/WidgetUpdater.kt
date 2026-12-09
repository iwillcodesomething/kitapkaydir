package com.kitapkaydir.app.widget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.kitapkaydir.app.KitapKaydirApp
import com.kitapkaydir.app.reminder.Reminders
import java.time.Clock
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/**
 * Gece yarısı işi (V3): widget'ları yeni güne göre günceller ve hatırlatmayı yeniden kurar, sonra kendini
 * bir sonraki gece yarısına kurar. Ağ kısıtı yoktur çünkü ağ kullanılmaz.
 */
class MidnightWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Widgets.refresh(applicationContext)
        (applicationContext as? KitapKaydirApp)?.let { runCatching { Reminders.schedule(applicationContext, it.repository) } }
        MidnightWorker.schedule(applicationContext)
        return Result.success()
    }

    companion object {
        private const val WORK = "gece-yarisi-widget"

        /** Bir sonraki gece yarısına (00:00:30) kalan süre. */
        fun delayToMidnight(now: LocalDateTime): Duration =
            Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay().plusSeconds(30))

        fun schedule(context: Context, clock: Clock = Clock.systemDefaultZone()) {
            val request = OneTimeWorkRequestBuilder<MidnightWorker>()
                .setInitialDelay(delayToMidnight(LocalDateTime.now(clock)).toMillis(), TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
