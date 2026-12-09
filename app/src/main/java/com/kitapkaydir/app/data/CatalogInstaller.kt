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

    /**
     * ÖNEMLİ: Android derleyicisi (AAPT) assets içindeki ".gz" dosyalarını açıp uzantısız saklar:
     * APK'da "catalog.json.gz" değil "catalog.json" bulunur. Önceki sürümler yalnızca ".gz" adını aradığı için
     * katalog telefonda hiç kurulmuyor, uygulama 61 kitaplık örnek listeyle çalışıyordu.
     * Bu yüzden iki ad da denenir; içerik gzip ise açılır, değilse düz JSON okunur.
     */
    val ASSET_NAMES = listOf(ASSET, "catalog.json")

    data class Catalog(val version: Long, val books: List<Book>)

    fun readAsset(context: Context): Catalog? {
        for (name in ASSET_NAMES) {
            val bytes = try {
                context.assets.open(name).use { it.readBytes() }
            } catch (e: FileNotFoundException) {
                continue
            }
            return parseBytes(bytes)
        }
        return null
    }

    /** gzip ya da düz JSON kabul eder. */
    fun parseBytes(bytes: ByteArray): Catalog {
        val gz = bytes.size > 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()
        val text = if (gz) {
            GZIPInputStream(bytes.inputStream()).bufferedReader(Charsets.UTF_8).use { it.readText() }
        } else {
            String(bytes, Charsets.UTF_8)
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
                audience = o.optStringOrNull("audience"),
                minAge = o.optIntOrNull("minAge"),
                adult = o.optBoolean("adult", false),
                aliases = o.optJSONArray("aliases")?.let { a ->
                    (0 until a.length()).map { a.getString(it) }.joinToString("|").takeIf { it.isNotBlank() }
                },
                themes = o.optJSONArray("themes")?.let { a -> (0 until a.length()).joinToString("|") { a.getString(it) } },
            )
        }
        return Catalog(root.getLong("version"), books)
    }

    private fun JSONObject.optIntOrNull(key: String): Int? = if (!has(key) || isNull(key)) null else getInt(key)

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (!has(key) || isNull(key)) null else getString(key).takeIf { it.isNotBlank() }
}
