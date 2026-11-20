package com.kitapkaydir.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.ln

/**
 * Çevrim içi kitap verisi (Faz 4a): gömülü katalogda olmayan kitapları Open Library'den getirir.
 *
 * - Arama: kullanıcının yazdığı ad/yazar için.
 * - Keşfet: deste azaldığında kategoriye göre yeni ve popüler eserler.
 * Türkçe baskısı olan eserler tercih edilir; kapağı, adı ve yazarı olmayan sonuçlar alınmaz (kalite kapısı).
 */
object OnlineCatalog {

    private const val BASE = "https://openlibrary.org/search.json"
    private const val FIELDS =
        "key,title,author_name,cover_i,first_publish_year,number_of_pages_median,isbn,language,edition_count," +
            "editions,editions.title,editions.language,editions.cover_i,editions.isbn"

    /** Kategoriye göre Open Library konu sorguları. */
    fun subjectQuery(category: Category): String = when (category) {
        Category.TURK -> "subject:\"turkish fiction\" OR subject:\"turkish literature\""
        Category.KLASIK -> "subject:classics OR subject:\"classic literature\""
        Category.COCUK -> "subject:\"juvenile fiction\" OR subject:\"children's fiction\""
        Category.ROMAN -> "subject:fiction"
        Category.BILIMKURGU -> "subject:\"science fiction\""
        Category.FANTASTIK -> "subject:fantasy"
        Category.POLISIYE -> "subject:\"detective and mystery stories\" OR subject:\"crime fiction\""
        Category.TARIH -> "subject:history"
        Category.FELSEFE -> "subject:philosophy"
        Category.BILIM -> "subject:\"popular science\" OR subject:science"
        Category.GELISIM -> "subject:\"self-help\" OR subject:\"personal development\""
    }

    /** Kullanıcı araması; Türkçe baskılar önce gelir. */
    suspend fun search(query: String, fallbackCategory: Category = Category.ROMAN): List<Book> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        val turkish = fetch("$q language:tur", sort = null, page = 1, limit = 15)
        val any = fetch(q, sort = null, page = 1, limit = 15)
        return (turkish + any).distinctBy { it.optString("key") }
            .mapNotNull { toBook(it, fallbackCategory, requireCover = false) }
    }

    /** Keşfet için kategoriye göre yeni eserler (Türkçe baskısı olanlar, baskı sayısına göre). */
    suspend fun discover(category: Category, page: Int): List<Book> {
        val q = "(${subjectQuery(category)}) language:tur"
        return fetch(q, sort = "editions", page = page, limit = 40)
            .mapNotNull { toBook(it, category, requireCover = true) }
    }

    private suspend fun fetch(q: String, sort: String?, page: Int, limit: Int): List<JSONObject> =
        withContext(Dispatchers.IO) {
            val url = buildString {
                append(BASE).append("?q=").append(URLEncoder.encode(q, "UTF-8"))
                append("&fields=").append(URLEncoder.encode(FIELDS, "UTF-8"))
                append("&limit=").append(limit).append("&page=").append(page)
                append("&lang=tr")
                if (sort != null) append("&sort=").append(sort)
            }
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "KitapKaydir/1.0 (Android; https://github.com/iwillcodesomething/kitapkaydir)")
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (conn.responseCode != 200) return@withContext emptyList()
                parseDocs(conn.inputStream.bufferedReader().use { it.readText() })
            } finally {
                conn.disconnect()
            }
        }

    fun parseDocs(body: String): List<JSONObject> {
        val docs = JSONObject(body).optJSONArray("docs") ?: return emptyList()
        return (0 until docs.length()).map { docs.getJSONObject(it) }
    }

    /** Open Library sonucunu uygulamanın eser modeline çevirir; kalite kapısından geçmeyen null döner. */
    fun toBook(doc: JSONObject, category: Category, requireCover: Boolean): Book? {
        val key = doc.optString("key").takeIf { it.startsWith("/works/") } ?: return null
        val authors = doc.optJSONArray("author_name").strings()
        if (authors.isEmpty()) return null

        // Sorguyla eşleşen baskı (varsa) — Türkçe baskının adını ve kapağını tercih ederiz.
        val edition = doc.optJSONObject("editions")?.optJSONArray("docs")?.optJSONObject(0)
        val editionTurkish = edition?.optJSONArray("language").strings().contains("tur")
        val title = (if (editionTurkish) edition?.optString("title") else null)?.takeIf { it.isNotBlank() }
            ?: doc.optString("title").takeIf { it.isNotBlank() }
            ?: return null
        val coverId = (if (editionTurkish && edition != null && edition.has("cover_i")) edition.optLong("cover_i") else null)
            ?: if (doc.has("cover_i")) doc.optLong("cover_i") else null
        if (requireCover && coverId == null) return null

        val isbns = (edition?.optJSONArray("isbn").strings() + doc.optJSONArray("isbn").strings())
            .map { it.filter { c -> c.isDigit() || c == 'X' } }
            .filter { it.length == 10 || it.length == 13 }
            .sortedBy { !(it.startsWith("978605") || it.startsWith("978975") || it.startsWith("978625")) }
            .distinct()
            .take(5)
        val editions = doc.optInt("edition_count", 0)
        val pages = if (doc.has("number_of_pages_median")) doc.optInt("number_of_pages_median") else null

        return Book(
            id = "ol-" + key.removePrefix("/works/"),
            title = title.trim(),
            author = authors.take(2).joinToString(", "),
            year = if (doc.has("first_publish_year")) doc.optInt("first_publish_year") else null,
            category = category.id,
            pages = pages,
            description = null,
            coverId = coverId,
            series = null,
            seriesIndex = null,
            easyEntry = pages != null && pages <= 220 && category != Category.FELSEFE && category != Category.BILIM,
            isSample = false,
            // Baskı sayısını katalogdaki popülerlik ölçeğine (Vikipedi dil sayısı) yaklaşık taşırız.
            popularity = (ln(1.0 + editions) * 8).toInt(),
            isbns = isbns.takeIf { it.isNotEmpty() }?.joinToString(","),
            source = SOURCE_ONLINE,
        )
    }

    private fun JSONArray?.strings(): List<String> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotBlank() } }
}
