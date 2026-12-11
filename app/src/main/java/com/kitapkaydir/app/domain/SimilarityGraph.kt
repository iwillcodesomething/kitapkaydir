package com.kitapkaydir.app.domain

import org.json.JSONObject
import java.util.zip.GZIPInputStream

/**
 * Motor v4.1: derleme zamanında üretilen "benzer kitap" grafiği (resources/similar.json.gz). Dosyayı katalog hattı
 * üretir (`tools/catalog/benzer/similar.py`): Open Library konu etiketleri (TF-IDF) + tema/dönem/kategori; aynı yazar
 * ve aynı seri komşu sayılmaz (onların kaynağı ayrı), komşu için en az 2 ortak özgül etiket gerekir. Eser başına en
 * çok 30 komşu ve bir güven puanı (etiket sayısı × özgüllük). Çalışma zamanında ağ kullanılmaz; dosya yoksa grafik
 * boştur ve motor eski davranışına döner.
 */
object SimilarityGraph {

    /** Komşu ve kosinüs benzerliği (0–1). */
    class Neighbor(val id: String, val sim: Double)

    private class Data(val neighbors: Map<String, List<Neighbor>>, val confidence: Map<String, Double>)

    private val data: Data by lazy { load() }

    /** Eserin komşuları (yoksa boş), benzerliğe göre azalan. */
    fun of(bookId: String): List<Neighbor> = data.neighbors[bookId].orEmpty()

    /** Eserin etiket güveni (0–1; etiketi olmayan eserde 0). */
    fun confidence(bookId: String): Double = data.confidence[bookId] ?: 0.0

    /** İki eser arasındaki grafik benzerliği (her iki yönde de bakılır; komşu değilse null). */
    fun sim(a: String, b: String): Double? {
        data.neighbors[a]?.firstOrNull { it.id == b }?.let { return it.sim }
        return data.neighbors[b]?.firstOrNull { it.id == a }?.sim
    }

    fun isEmpty(): Boolean = data.neighbors.isEmpty()

    private fun load(): Data {
        val stream = SimilarityGraph::class.java.getResourceAsStream("/similar.json.gz") ?: return Data(emptyMap(), emptyMap())
        val text = GZIPInputStream(stream).bufferedReader(Charsets.UTF_8).use { it.readText() }
        val root = JSONObject(text)
        val nb = root.getJSONObject("neighbors")
        val neighbors = HashMap<String, List<Neighbor>>(nb.length() * 2)
        for (key in nb.keys()) {
            val arr = nb.getJSONArray(key)
            neighbors[key] = (0 until arr.length()).map { i ->
                val pair = arr.getJSONArray(i)
                Neighbor(pair.getString(0), pair.getDouble(1))
            }
        }
        val cf = root.getJSONObject("confidence")
        val confidence = HashMap<String, Double>(cf.length() * 2)
        for (key in cf.keys()) confidence[key] = cf.getDouble(key)
        return Data(neighbors, confidence)
    }
}
