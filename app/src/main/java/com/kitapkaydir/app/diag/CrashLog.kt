package com.kitapkaydir.app.diag

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * V9: yerel çökme günlüğü. Yakalanmamış istisna cihazda `files/cokmeler/` altına yazılır (son [KEEP] çökme),
 * sonra sistemin varsayılan işleyicisine devredilir. Hiçbir yere gönderilmez; kullanıcı isterse Ayarlar →
 * "Geri bildirim gönder" e-posta taslağına ekler (`mailto:`, API yok).
 */
object CrashLog {
    const val KEEP = 5
    private const val DIR = "cokmeler"
    private const val MAX_CHARS = 6000

    fun dir(context: Context) = File(context.filesDir, DIR)

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { record(app, error, thread.name) }
            previous?.uncaughtException(thread, error)
        }
    }

    fun record(context: Context, error: Throwable, thread: String = Thread.currentThread().name, now: Long = System.currentTimeMillis()): File {
        val d = dir(context).apply { mkdirs() }
        val sw = StringWriter()
        error.printStackTrace(PrintWriter(sw))
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date(now))
        val f = File(d, "cokme-$now.txt")
        f.writeText("Zaman: $stamp\nİş parçacığı: $thread\n\n" + sw.toString().take(MAX_CHARS))
        d.listFiles { x -> x.name.startsWith("cokme-") }?.sortedByDescending { it.name }?.drop(KEEP)?.forEach { it.delete() }
        return f
    }

    /** En yeni önce. */
    fun entries(context: Context): List<File> =
        dir(context).listFiles { x -> x.name.startsWith("cokme-") }?.sortedByDescending { it.name }.orEmpty()

    fun clear(context: Context) {
        dir(context).deleteRecursively()
    }

    fun deviceInfo(versionName: String): String =
        "Uygulama: KitapKaydır $versionName\nCihaz: ${Build.MANUFACTURER} ${Build.MODEL}\nAndroid: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

    /** Geri bildirim e-posta taslağı. Alıcı boşsa kullanıcı e-posta uygulamasında yazar. */
    fun feedbackIntent(context: Context, to: String, versionName: String, includeCrashes: Boolean): Intent {
        val body = buildString {
            // V9.5: kapalı test için kısa yönlendirme; kullanıcı istediği gibi siler ya da doldurur.
            append(com.kitapkaydir.app.ui.L.t("Ne oldu?\n\n\nNe bekliyordun?\n\n\nHangi ekrandaydın?\n", "What happened?\n\n\nWhat did you expect?\n\n\nWhich screen were you on?\n"))
            append("\n\n\n---\n")
            append(deviceInfo(versionName))
            if (includeCrashes) {
                entries(context).take(2).forEach { append("\n\n").append(it.readText().take(2500)) }
            }
        }
        return Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + Uri.encode(to)))
            .putExtra(Intent.EXTRA_SUBJECT, "KitapKaydır geri bildirim ($versionName)")
            .putExtra(Intent.EXTRA_TEXT, body)
    }
}
