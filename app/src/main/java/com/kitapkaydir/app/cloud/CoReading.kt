package com.kitapkaydir.app.cloud

import android.content.Context
import com.google.firebase.firestore.FieldValue
import com.kitapkaydir.app.BuildConfig
import com.kitapkaydir.app.data.LibraryRepository
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.SOURCE_CATALOG
import com.kitapkaydir.app.data.statusEnum
import com.kitapkaydir.app.domain.CoReadingModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Anonim eş-okuma (Faz 4c).
 *
 * Yükleme: kullanıcı onay verdiyse yalnızca katalogdaki (Wikidata kimlikli) okunmuş eserlerin kimlik listesi,
 * adsız Firebase kimliğiyle `coread/{uid}` belgesine yazılır. Not, puan, tarih, yaş, ad gönderilmez.
 * Onay kapatılırsa belge silinir.
 *
 * Toplama sunucuda değil, haftalık iş akışında yapılır (tools/coread/aggregate.py): en az 20 farklı okuyucunun
 * birlikte okuduğu çiftler `coread.json` olarak katalogla birlikte yayınlanır; uygulama onu indirir.
 */
object CoReading {

    private const val COLLECTION = "coread"
    private const val LOCAL_FILE = "coread.json"
    private const val MIN_BOOKS = 3
    private const val MAX_BOOKS = 600

    /** Onaya göre yükler ya da siler. */
    suspend fun sync(context: Context, repo: LibraryRepository) {
        if (!Cloud.available(context)) return
        // V8: 13 yaş altında onay verilmiş olsa da okuma listesi yüklenmez (varsa silinir).
        val st = repo.prefs.settings.value
        if (!st.dataConsent || com.kitapkaydir.app.domain.Ages.isChild(st.ageRange)) {
            Cloud.currentUid()?.let { runCatching { delete(it) } }
            return
        }
        val ids = repo.allBooksWithStatus()
            .filter { (book, ub) -> book.source == SOURCE_CATALOG && ub.statusEnum == ReadingStatus.READ }
            .map { it.first.id }
            .distinct()
            .take(MAX_BOOKS)
        if (ids.size < MIN_BOOKS) return
        val uid = Cloud.uid()
        Cloud.db.collection(COLLECTION).document(uid)
            .set(mapOf("books" to ids.sorted(), "v" to 1, "updatedAt" to FieldValue.serverTimestamp()))
            .await()
    }

    suspend fun delete(uid: String) {
        Cloud.db.collection(COLLECTION).document(uid).delete().await()
    }

    /** Daha önce indirilmiş modeli belleğe yükler. */
    fun loadLocal(context: Context) {
        val f = File(context.filesDir, LOCAL_FILE)
        if (!f.exists()) return
        runCatching { CoReadingModel.applyServerModel(parse(f.readText())) }
    }

    /** Katalog adresindeki coread.json'u indirir (katalog güncellemesiyle birlikte, haftada bir). */
    suspend fun download(context: Context, baseUrl: String = BuildConfig.CATALOG_URL) = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank()) return@withContext
        runCatching {
            val conn = (URL(baseUrl.trimEnd('/') + "/" + LOCAL_FILE).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 60_000
            }
            try {
                if (conn.responseCode != 200) return@runCatching
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                val model = parse(text)
                File(context.filesDir, LOCAL_FILE).writeText(text)
                CoReadingModel.applyServerModel(model)
            } finally {
                conn.disconnect()
            }
        }
    }

    /** {"version":..., "minReaders":20, "items":{"Q1":[["Q2",0.42],...]}} */
    fun parse(text: String): Map<String, List<Pair<String, Double>>> {
        val root = JSONObject(text)
        // Sunucu eşiği uygulamanın beklediğinden düşükse model kullanılmaz.
        if (root.optInt("minReaders", 0) < CoReadingModel.MIN_READERS) return emptyMap()
        val items = root.optJSONObject("items") ?: return emptyMap()
        val out = HashMap<String, List<Pair<String, Double>>>(items.length())
        for (key in items.keys()) {
            val arr = items.getJSONArray(key)
            out[key] = (0 until arr.length()).map { i ->
                val pair = arr.getJSONArray(i)
                pair.getString(0) to pair.getDouble(1)
            }
        }
        return out
    }
}
