package com.kitapkaydir.app.data

import android.content.Context
import org.json.JSONObject
import java.io.FileNotFoundException
import java.util.zip.GZIPInputStream

/**
 * Uygulamaya gömülü kataloğu (assets/catalog.json.gz) veritabanına kurar. Yönerge v2, 6.1 ve 6.3.
 *
 * Katalog `tools/catalog/build_catalog.py` ile geliştirme zamanında üretilir. Kurulum yalnızca
 * katalog sürümü değiştiğinde yapılır; kullanıcının okuma durumları ve kendi eklediği kitaplar korunur.
 */
object CatalogInstaller {

    const val ASSET = "catalog.json.gz"

    data class Catalog(val version: Long, val books: List<Book>)

    fun readAsset(context: Context): Catalog? {
        val text = try {
            GZIPInputStream(context.assets.open(ASSET)).bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (e: FileNotFoundException) {
            return null
        }
        return parse(text)
    }

    fun parse(json: String): Catalog {
        val root = JSONObject(json)
        val arr = root.getJSONArray("books")
        val books = ArrayList<Book>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val isbns = o.optJSONArray("isbns")
            val isbnList = if (isbns == null) emptyList() else (0 until isbns.length()).map { isbns.getString(it) }
            books += Book(
                id = o.getString("id"),
                title = o.getString("title"),
                author = o.getString("author"),
                year = o.optIntOrNull("year"),
                category = o.getString("category"),
                pages = o.optIntOrNull("pages"),
                description = o.optStringOrNull("description"),
                coverId = if (o.isNull("coverId") || !o.has("coverId")) null else o.getLong("coverId"),
                series = o.optStringOrNull("series"),
                seriesIndex = o.optIntOrNull("seriesIndex"),
                easyEntry = o.optBoolean("easy", false),
                isSample = false,
                popularity = o.optInt("popularity", 0),
                isbns = isbnList.takeIf { it.isNotEmpty() }?.joinToString(","),
                source = SOURCE_CATALOG,
                themes = o.optJSONArray("themes")?.let { a -> (0 until a.length()).joinToString("|") { a.getString(it) } },
            )
        }
        return Catalog(root.getLong("version"), books)
    }

    private fun JSONObject.optIntOrNull(key: String): Int? = if (!has(key) || isNull(key)) null else getInt(key)

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (!has(key) || isNull(key)) null else getString(key).takeIf { it.isNotBlank() }
}
