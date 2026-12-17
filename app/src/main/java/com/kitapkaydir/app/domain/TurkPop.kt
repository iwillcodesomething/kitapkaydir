package com.kitapkaydir.app.domain

import com.kitapkaydir.app.data.Book
import org.json.JSONObject
import kotlin.math.ln
import java.util.zip.GZIPInputStream

/**
 * Türk okur popülerliği (resources/turk_pop.json.gz): eserin Türkçe Vikipedi maddesinin son 12 ayda aldığı kullanıcı
 * görüntülenmesinden üretilen puan, `round(10 · log10(1 + aylık ortalama))` (ayda 10 → 10, 100 → 20, 1.000 → 30).
 * Dosyayı katalog hattı derleme zamanında üretir (tools/catalog/turk/); kaynak, dönem ve erişim tarihi dosyadadır.
 * Türkçe maddesi olmayan eserin puanı yoktur (null), uydurulmaz. Çalışma zamanında ağ kullanılmaz.
 */
object TurkPop {

    /** Kaynak bilgisi (rapor/ölçüm için). */
    data class Info(val source: String, val accessed: String, val period: String, val count: Int)

    private val data: Pair<Info, Map<String, Int>> by lazy { load() }

    val info: Info get() = data.first

    /** Eserin Türk okur puanı; Türkçe maddesi yoksa null. */
    fun of(bookId: String): Int? = data.second[bookId]

    private var fitBooks: List<Book>? = null
    private var fitA = 0.0
    private var fitB = 0.0

    /**
     * Türk okur fazlası: puanın, eserin genel popülerliğinden (ln(popülerlik + 2)) katalog üzerinde doğrusal
     * regresyonla beklenen değerden farkı. Genel popülerlik motorda zaten ayrı bir sinyal olduğu için motor yalnızca
     * bu farkı görür (ör. Kürk Mantolu Madonna: genel popülerlik düşük, Türk puanı yüksek). Maddesi yoksa null.
     */
    @Synchronized
    fun excess(b: Book, books: List<Book>): Double? {
        val tp = of(b.id) ?: return null
        if (fitBooks !== books) {
            val xs = ArrayList<Double>(); val ys = ArrayList<Double>()
            for (c in books) of(c.id)?.let { xs += ln(c.popularity + 2.0); ys += it.toDouble() }
            val mx = xs.average(); val my = ys.average()
            var sxy = 0.0; var sxx = 0.0
            for (i in xs.indices) { sxy += (xs[i] - mx) * (ys[i] - my); sxx += (xs[i] - mx) * (xs[i] - mx) }
            fitB = if (sxx > 0) sxy / sxx else 0.0
            fitA = if (xs.isEmpty()) 0.0 else my - fitB * mx
            fitBooks = books
        }
        return tp - (fitA + fitB * ln(b.popularity + 2.0))
    }

    private fun load(): Pair<Info, Map<String, Int>> {
        val stream = TurkPop::class.java.getResourceAsStream("/turk_pop.json.gz")
            ?: return Info("", "", "", 0) to emptyMap()
        val text = GZIPInputStream(stream).bufferedReader(Charsets.UTF_8).use { it.readText() }
        val o = JSONObject(text)
        val p = o.getJSONObject("puan")
        val m = HashMap<String, Int>(p.length() * 2)
        for (k in p.keys()) m[k] = p.getInt(k)
        val d = o.optJSONArray("donem")
        val period = if (d != null && d.length() == 2) d.getString(0) + "–" + d.getString(1) else ""
        return Info(o.optString("kaynak"), o.optString("erisim"), period, m.size) to m
    }
}
