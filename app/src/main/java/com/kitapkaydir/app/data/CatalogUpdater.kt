package com.kitapkaydir.app.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.kitapkaydir.app.BuildConfig
import com.kitapkaydir.app.KitapKaydirApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

/**
 * Haftalık katalog güncellemesi (Faz 4b).
 *
 * Sunucuda (Firebase Hosting) iki dosya durur:
 *   <CATALOG_URL>/version.json   → {"version": 202611200900, "count": 1695, "file": "catalog.json.gz"}
 *   <CATALOG_URL>/catalog.json.gz
 * Uygulama yalnızca Wi‑Fi'deyken ve haftada bir kez sürüme bakar; daha yeni ve kalite kapısından geçen
 * katalog varsa indirip kurar. Kullanıcı verisi gönderilmez. CATALOG_URL boşsa özellik kapalıdır.
 */
object CatalogUpdater {

    private const val WORK = "katalog-guncelleme"
    private const val LOCAL_FILE = "catalog-remote.json.gz"

    /** Kalite kapısı: bundan az eserli bir katalog bozuk sayılır ve kurulmaz. */
    const val MIN_BOOKS = 500

    val enabled: Boolean get() = BuildConfig.CATALOG_URL.isNotBlank()

    sealed interface Result {
        data object Disabled : Result
        data object UpToDate : Result
        data class Installed(val version: Long, val count: Int) : Result
        data class Failed(val reason: String) : Result
    }

    fun schedule(context: Context) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) {
            wm.cancelUniqueWork(WORK)
            return
        }
        val request = PeriodicWorkRequestBuilder<CatalogUpdateWorker>(7, TimeUnit.DAYS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.UNMETERED)
                    .setRequiresBatteryNotLow(true)
                    .build(),
            )
            .setInitialDelay(1, TimeUnit.HOURS)
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** Daha önce indirilmiş katalog (gömülü olandan yeniyse açılışta bu kurulur). */
    fun readDownloaded(context: Context): CatalogInstaller.Catalog? {
        val f = File(context.filesDir, LOCAL_FILE)
        if (!f.exists()) return null
        return runCatching { parseBytes(f.readBytes()) }.getOrNull()
    }

    /** Gömülü ve indirilmiş kataloglardan sürümü yüksek olanı seçer. */
    fun newest(vararg catalogs: CatalogInstaller.Catalog?): CatalogInstaller.Catalog? =
        catalogs.filterNotNull().filter { it.books.isNotEmpty() }.maxByOrNull { it.version }

    suspend fun check(context: Context, repo: LibraryRepository, baseUrl: String = BuildConfig.CATALOG_URL): Result =
        withContext(Dispatchers.IO) {
            if (baseUrl.isBlank()) return@withContext Result.Disabled
            val base = baseUrl.trimEnd('/')
            runCatching {
                val manifest = JSONObject(String(get("$base/version.json"), Charsets.UTF_8))
                val remoteVersion = manifest.getLong("version")
                if (remoteVersion <= repo.prefs.catalogVersion) return@runCatching Result.UpToDate
                val bytes = get("$base/" + manifest.optString("file", "catalog.json.gz"))
                val catalog = parseBytes(bytes)
                when {
                    catalog.version != remoteVersion -> Result.Failed("sürüm uyuşmuyor")
                    catalog.books.size < MIN_BOOKS -> Result.Failed("katalog çok küçük (${catalog.books.size})")
                    else -> {
                        val tmp = File(context.filesDir, "$LOCAL_FILE.tmp")
                        tmp.writeBytes(bytes)
                        tmp.renameTo(File(context.filesDir, LOCAL_FILE))
                        repo.installCatalog { catalog }
                        Result.Installed(catalog.version, catalog.books.size)
                    }
                }
            }.getOrElse { Result.Failed(it.message ?: it.javaClass.simpleName) }
        }

    /** gzip ya da düz JSON kabul eder. */
    fun parseBytes(bytes: ByteArray): CatalogInstaller.Catalog {
        val gz = bytes.size > 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()
        val text = if (gz) {
            GZIPInputStream(ByteArrayInputStream(bytes)).bufferedReader(Charsets.UTF_8).use { it.readText() }
        } else {
            String(bytes, Charsets.UTF_8)
        }
        return CatalogInstaller.parse(text)
    }

    private fun get(url: String): ByteArray {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 60_000
            setRequestProperty("Accept-Encoding", "identity")
            setRequestProperty("User-Agent", "KitapKaydir/${BuildConfig.VERSION_NAME}")
        }
        try {
            check(conn.responseCode == 200) { "HTTP ${conn.responseCode}" }
            return conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }
}

class CatalogUpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): androidx.work.ListenableWorker.Result {
        val app = applicationContext as KitapKaydirApp
        // Haftalık işte eş-okuma modeli indirilir ve anonim katkı (onay varsa) tazelenir.
        runCatching { com.kitapkaydir.app.cloud.CoReading.download(app) }
        runCatching { com.kitapkaydir.app.cloud.CoReading.sync(app, app.repository) }
        return when (CatalogUpdater.check(app, app.repository)) {
            is CatalogUpdater.Result.Failed ->
                if (runAttemptCount < 3) androidx.work.ListenableWorker.Result.retry() else androidx.work.ListenableWorker.Result.success()
            else -> androidx.work.ListenableWorker.Result.success()
        }
    }
}
