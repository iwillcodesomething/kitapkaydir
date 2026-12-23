package com.kitapkaydir.app.domain

import com.kitapkaydir.app.data.Book
import kotlin.math.log10

/**
 * Türk okur tanınırlığı (KARARLAR #77). Derleme zamanında Türkçe Vikipedi madde görüntülenmelerinden (CC0, son 12 ay)
 * üretilen `turk_tanin.json.gz` okunur; ağ gerekmez.
 *
 * Puan 0–1: log10(1 + aylık görüntülenme) / 3,5 (ayda ~3.000 görüntülenme = 1). Türkçe maddesi bulunmayan eser
 * genel bilinirlikten (Vikipedi dil sayısı) en çok 0,6 alır; Wikidata kaydı olmayanlar (Open Library kaynaklı) en az [UNKNOWN].
 */
object TurkTanin {
    /** Wikidata kaydı olmayan eser için varsayılan tanınırlık (az bilinen Türkçe baskıların çoğu bu gruptadır). */
    @Volatile var UNKNOWN = 0.2

    /** Türkiye'de tanınır sayılan puan: ayda ≥ 100 Türkçe Vikipedi görüntülenmesi (log10(101) / 3,5). */
    const val TANINIR = 0.573

    /** Öneri motorunda tanınırlık teriminin ağırlığı. */
    @Volatile var recWeight = 8.0

    /** "Okumuş olabileceklerin" destesinde tanınırlık önselinin ağırlığı (log-odds). */
    @Volatile var deckWeight = 4.0

    /** Bu değerin üstündeki tanınırlık ek puan getirmez: terim az bilineni iter, ünlüyü kişisel sinyallerin önüne geçirmez. */
    @Volatile var cap = 1.0

    /** Motorların kullandığı, [cap] ile kırpılmış puan. */
    fun capped(b: Book): Double = minOf(score(b), cap)

    val monthly: Map<String, Int> by lazy { load() }

    fun score(b: Book): Double {
        val m = monthly[b.id]
        if (m != null) return (log10(1.0 + m) / 3.5).coerceIn(0.0, 1.0)
        // Türkçe maddesi bu Wikidata kaydına bağlı değil (madde çoğu zaman film ya da karakter kaydındadır: Peter Pan,
        // Altın Pusula): genel bilinirlikten temkinli bir tahmin. Wikidata kaydı olmayanlar en az [UNKNOWN].
        val fallback = 0.6 * minOf(1.0, kotlin.math.ln(1.0 + b.popularity) / 5.0)
        return if (b.id.startsWith("Q")) fallback else maxOf(UNKNOWN, fallback)
    }

    private fun load(): Map<String, Int> = runCatching {
        val stream = TurkTanin::class.java.getResourceAsStream("/turk_tanin.json.gz") ?: return@runCatching emptyMap()
        val text = java.util.zip.GZIPInputStream(stream).bufferedReader(Charsets.UTF_8).use { it.readText() }
        val o = org.json.JSONObject(text).getJSONObject("aylik")
        val out = HashMap<String, Int>(o.length())
        for (k in o.keys()) out[k] = o.getInt(k)
        out
    }.getOrDefault(emptyMap())
}
