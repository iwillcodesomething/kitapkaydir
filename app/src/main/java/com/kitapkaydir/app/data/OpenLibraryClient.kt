package com.kitapkaydir.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Katalogda bulunmayan bir kitap için tek bir ISBN sorgusu (Yönerge v2, 6.5).
 * Kullanıcı sonucu onaylamadan hiçbir şey kaydedilmez.
 */
object OpenLibraryClient {

    data class IsbnResult(
        val title: String,
        val author: String?,
        val year: Int?,
        val pages: Int?,
        val coverId: Long?,
    )

    fun normalizeIsbn(raw: String): String? {
        val digits = raw.filter { it.isDigit() || it == 'X' || it == 'x' }.uppercase()
        return digits.takeIf { it.length == 10 || it.length == 13 }
    }

    suspend fun lookup(isbn: String): IsbnResult? = withContext(Dispatchers.IO) {
        val url = URL(
            "https://openlibrary.org/search.json?q=isbn:$isbn" +
                "&fields=title,author_name,cover_i,number_of_pages_median,first_publish_year&limit=1",
        )
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", "KitapKaydir/1.0 (Android)")
            setRequestProperty("Accept", "application/json")
        }
        try {
            if (conn.responseCode != 200) return@withContext null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            parse(body)
        } finally {
            conn.disconnect()
        }
    }

    fun parse(body: String): IsbnResult? {
        val docs = JSONObject(body).optJSONArray("docs") ?: return null
        if (docs.length() == 0) return null
        val d = docs.getJSONObject(0)
        val title = d.optString("title").takeIf { it.isNotBlank() } ?: return null
        val authors = d.optJSONArray("author_name")
        return IsbnResult(
            title = title,
            author = authors?.optString(0)?.takeIf { it.isNotBlank() },
            year = if (d.has("first_publish_year")) d.optInt("first_publish_year") else null,
            pages = if (d.has("number_of_pages_median")) d.optInt("number_of_pages_median") else null,
            coverId = if (d.has("cover_i")) d.optLong("cover_i") else null,
        )
    }
}
