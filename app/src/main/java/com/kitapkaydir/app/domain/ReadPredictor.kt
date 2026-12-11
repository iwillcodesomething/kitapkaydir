package com.kitapkaydir.app.domain

import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.data.statusEnum
import com.kitapkaydir.app.data.themeIds
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.math.pow

/**
 * "Okumuş olabileceklerin" motoru (Faz 9).
 *
 * Kullanıcının her kaydırması bir gözlemdir: gösterilen kitap okunmuş mu, okunmamış mı. Motor bu gözlemlerden
 * okurun kendine özgü okuma olasılıklarını öğrenir ve her kaydırmadan sonra desteyi yeniden sıralar:
 *
 *  - Özellik başına gözlenen isabet oranı (beta düzeltmeli): kategori, popülerlik dilimi, dönem, okul klasiği,
 *    ilk üç tema. Örn. "bu okur bilim kurgu gösterildiğinde %40 okumuş, polisiye gösterildiğinde %2".
 *    Etki = log-odds(özelliğin oranı) − log-odds(okurun genel oranı); az gözlenen kategoriye küçük bir keşif payı.
 *  - Yapısal sinyaller: aynı yazardan okunan kitap (yazarın gösterilen kitaplarındaki isabetiyle), aynı seriden
 *    okunan kitap, anonim eş-okuma komşuları.
 *  - Önsel (hiç gözlem yokken): popülerlik, okul klasiği (yaşa göre), ilk açılışta seçilen kategoriler;
 *    gözlem arttıkça etkisi azalır.
 *
 * Ölçüm (tools/sim, gerçek katalog, 16'şar sentetik okur, okunan 100 kitap): okunanların ilk 300 kartta
 * bulunma oranı eski motorda %52–53, bu motorda %61–64; ilk 500 kartta %69–70 → %75–79.
 */
object ReadPredictor {

    private const val ALPHA = 4.0
    private const val UCB = 1.0
    /** Seri/yazar sorusunun beklenen değer katkısı (altılı tarama). */
    private const val GROUP_VALUE = 0.6
    /** Aynı sayfada aynı kategoriden ikinci kart için ceza: ilk ekranlarda türler hızlı yoklanır. */
    private const val PAGE_CATEGORY_PENALTY = 2.0
    /** Okunan kitaplara tema/yazar/tür benzerliği (komşuluk) ağırlığı. */
    private const val NEIGHBOR_WEIGHT = 1.0
    /**
     * Motor v4.1: benzer kitap grafiğinde komşusu olan eserde kNN benzerliğinin tema kısmı yerine grafik benzerliği
     * (× bu ölçek) kullanılır; grafikte olmayan eserde eski tema benzerliği kalır. Laboratuvar (sim500, kanonik 10 okur,
     * 50 kart): gerçekçi %78,1→%82,6, zevkli %77,1→%78,5; bağımsız 30 okur %84,7→%83,8 / %80,5→%81,0; gerçek
     * kullanıcı 13/19 aynı. Ölçek 1,5: 82,9/77,7; 4: 82,0/78,6. Temaya ekleme (yerine değil) 81,3/76,8 verdi.
     */
    private const val GRAPH_SCALE = 2.5
    /**
     * Çok eserli yazarın keşif değeri (V3.5 devam): hiç okunmamış yazar için "bu okur yazarı seviyor" önseli ve
     * sonsal olasılık × log(kalan eser) teriminin ağırlığı. Laboratuvar: simülasyonda kanonik 10 okurda gerçekçi
     * %77,1 → %78,1, zevkli %74,8 → %77,1; bağımsız 30 okurda %83,6 → %84,7 ve %78,7 → %80,5.
     */
    private const val AUTHOR_PRIOR = 0.35
    private const val AUTHOR_VOI = 6.0

    /** Keşfet reddi, arşivdeki açık "okumadım" yanıtı kadar kesin bir okuma geçmişi gözlemi değildir. */
    private fun evidence(u: UserBook): Double =
        if (u.statusEnum == ReadingStatus.NOT_INTERESTED) 0.3 else 1.0

    private fun logit(p: Double): Double {
        val q = p.coerceIn(1e-3, 0.999)
        return ln(q / (1 - q))
    }

    private fun popBucket(b: Book): Int = minOf(9, (ln(1.0 + b.popularity) / 0.5).toInt())

    private fun era(b: Book): String {
        val y = b.year ?: return "na"
        return when {
            y < 1800 -> "a"
            y < 1900 -> "b"
            y < 1950 -> "c"
            y < 2000 -> "d"
            else -> "e"
        }
    }

    /** Okundu sayılan yanıtlar: okudum, okuyorum, bıraktım (başlamış). */
    fun isHit(u: UserBook): Boolean = when (u.statusEnum) {
        ReadingStatus.READ, ReadingStatus.READING, ReadingStatus.DROPPED -> true
        else -> false
    }

    private data class Feat(val key: String, val weight: Double)

    private fun features(b: Book, school: Boolean, quickScan: Boolean): List<Feat> = buildList {
        // Altılı taramada seri/yazar soruları aynı popülerlik diliminden kümelenmiş gözlemler getirir.
        // Bu nedenle kişisel tür sinyaline daha fazla, dilim tekrarı sinyaline daha az ağırlık verilir.
        add(Feat("c:" + b.category, if (quickScan) 2.5 else 1.7))
        add(Feat("p:" + popBucket(b), if (quickScan) 1.0 else 1.5))
        add(Feat("e:" + era(b), 0.6))
        if (school) add(Feat("school", 1.0))
        b.themeIds.take(3).forEach { add(Feat("t:$it", 0.3)) }
        add(Feat("a:" + (b.audience ?: "-"), AUDIENCE_WEIGHT))
        // Kıyas listesi motor girdisi değildir; sadece kaynaklı haricî listeler öğrenilir.
        val lists = CanonLists.of(b.id).filter { it.kind != "kiyas" }
        lists.forEach { add(Feat("l:" + it.id, 0.3 / sqrt(lists.size.toDouble()))) }
    }
    /** Kitle (çocuk/genç/yetişkin/bilinmiyor) özelliğinin ağırlığı: kategori gibi okur başına öğrenilir. */
    private const val AUDIENCE_WEIGHT = 1.0

    /** Yaş bandına göre kitle önseli (log-odds). Yaş bilinmiyorsa yoktur. */
    fun audiencePrior(b: Book, ageRange: String?): Double {
        val a = b.audience
        return when (ageRange) {
            "7–12" -> when (a) { "cocuk" -> 1.5; "genc" -> 0.5; null -> -0.5; else -> -3.0 }
            "13–17" -> when (a) { "genc" -> 1.0; "cocuk" -> 0.3; "yetiskin" -> -0.3; else -> 0.0 }
            null -> 0.0
            else -> when (a) { "cocuk" -> -0.5; else -> 0.0 }
        }
    }

    /** 13 yaş altı okura yetişkin kitlesi/yetişkin içerik işaretli kitap hiç gösterilmez. */
    fun allowedFor(b: Book, ageRange: String?): Boolean =
        ageRange != "7–12" || (!b.adult && b.audience != "yetiskin" && (b.minAge ?: 0) < 13)


    // Tek kartta tür/popülerlik/tema birlikte öğrenilir; ayrı oranların birbirini
    // iki kez saymasını azaltmak için düzenlileştirilmiş bir olasılık modeli.
    private fun logistic(x: Double): Double = 1.0 / (1.0 + kotlin.math.exp(-x.coerceIn(-14.0, 14.0)))

    private fun modelFeatures(b: Book, school: Boolean): List<Pair<String, Double>> = buildList {
        add("bias" to 1.0)
        add("cat:" + b.category to 1.0)
        // Bir okur her türde aynı popülerlik eğilimine sahip olmayabilir.
        add("cp:" + b.category to ((ln(b.popularity + 2.0) - 3.0) * 0.5))
        add("pop" to (ln(b.popularity + 2.0) - 3.0))
        add("era:" + era(b) to 0.5)
        if (school) add("school" to 1.0)
        b.themeIds.take(3).forEach { add("theme:" + it to 0.7) }
        CanonLists.of(b.id).filter { it.kind != "kiyas" }.forEach { add("list:" + it.id to 0.3) }
    }

    private fun modelPrior(b: Book, school: Boolean): Double =
        1.3 * (ln(b.popularity + 2.0) - 3.0) + if (school) 2.5 else 0.0

    private fun fitModel(
        shown: List<Book>, user: Map<String, UserBook>, school: Map<String, Boolean>,
        authorSeen: Map<String, Int>, seriesSeen: Map<String, Int>, base: Double,
    ): Map<String, Double> {
        val rows = shown.map { b ->
            val sc = school[b.id] == true
            Triple(modelFeatures(b, sc), modelPrior(b, sc), if (isHit(user.getValue(b.id))) 1.0 else 0.0)
        }
        val weights = shown.map { b ->
            1.0 / ((authorSeen[b.author] ?: 1).toDouble().pow(0.4) *
                (seriesSeen[b.series] ?: 1).toDouble().pow(0.3)) * evidence(user.getValue(b.id))
        }
        val columns = linkedMapOf<String, MutableList<Pair<Int, Double>>>()
        rows.forEachIndexed { i, (fs, _, _) ->
            fs.forEach { (key, x) -> columns.getOrPut(key) { mutableListOf() }.add(i to x) }
        }
        val coefficients = linkedMapOf("bias" to (logit(base) - 0.6))
        val logits = DoubleArray(rows.size) { i -> rows[i].second + coefficients.getValue("bias") }
        // Küçük, sınırlandırılmış koordinat adımları: az yanıtla aşırı kesinlik üretmez.
        repeat(6) {
            for ((key, entries) in columns) {
                val w = coefficients[key] ?: 0.0
                val reg = when (key) { "bias" -> 0.1; "pop" -> 12.0; else -> 1.5 }
                var gradient = -reg * w
                var curvature = reg
                for ((i, x) in entries) {
                    val p = logistic(logits[i])
                    val weight = weights[i]
                    gradient += (rows[i].third - p) * x * weight
                    curvature += p * (1.0 - p) * x * x * weight
                }
                val delta = (gradient / curvature).coerceIn(-1.5, 1.5)
                coefficients[key] = w + delta
                entries.forEach { (i, x) -> logits[i] += delta * x }
            }
        }
        return coefficients
    }

    fun rank(
        books: List<Book>,
        user: Map<String, UserBook>,
        seed: Long,
        ageRange: String? = null,
        preferred: Set<String> = emptySet(),
        quickScan: Boolean = false,
    ): List<Book> {
        // V3.5: 6'lı hızlı tarama Motor v4 ile sıralanır (kuyruk keşfi); ayrıntılı sıralama bu motorda kalır.
        if (quickScan) return ScanRanker.rank(books, user, seed, ageRange, preferred)
        val young = ageRange == "13–17" || ageRange == "18–24"
        val schoolPrior = if (young) 1.8 else 1.2
        val school = HashMap<String, Boolean>(books.size)
        books.forEach { school[it.id] = SchoolClassics.contains(it) }

        // Gözlemler
        val byId = books.associateBy { it.id }
        val shown = user.keys.mapNotNull { byId[it] }
        val hits = shown.filter { isHit(user.getValue(it.id)) }
        val n = shown.size
        val base = (hits.size + 1.0) / (shown.sumOf { evidence(user.getValue(it.id)) } + 12.0)
        val lb = logit(base)

        val hit = HashMap<String, Double>()
        val seen = HashMap<String, Double>()
        val authorSeen = shown.groupingBy { it.author }.eachCount()
        val seriesSeen = shown.mapNotNull { it.series }.groupingBy { it }.eachCount()
        for (b in shown) {
            val h = isHit(user.getValue(b.id))
            // Yazar ve seri kümeleri korelasyonludur: aynı kaynaktan gelen çok sayıda yanıt,
            // okurun genel tür/popülerlik zevkinin bağımsız kanıtları gibi sayılmamalıdır.
            val w = if (quickScan) 1.0 else kotlin.math.exp(
                -0.4 * ln((authorSeen[b.author] ?: 1).toDouble()) -
                0.3 * ln((seriesSeen[b.series] ?: 1).toDouble())
            )
            for (f in features(b, school[b.id] == true, quickScan)) {
                seen[f.key] = (seen[f.key] ?: 0.0) + w * evidence(user.getValue(b.id))
                if (h) hit[f.key] = (hit[f.key] ?: 0.0) + w
            }
        }
        val authorSizes = books.groupingBy { it.author }.eachCount()
        val seriesSizes = books.mapNotNull { it.series }.groupingBy { it }.eachCount()
        val authorHit = hits.groupingBy { it.author }.eachCount()
        val seriesHit = hits.mapNotNull { it.series }.groupingBy { it }.eachCount()
        // Okunmadığı söylenen serinin sonraki kitapları gösterilmez.
        val rejectedSeries = HashMap<String, Int>()
        for (b in shown) {
            val s = b.series ?: continue
            val i = b.seriesIndex ?: continue
            val st = user.getValue(b.id).statusEnum
            if (st == ReadingStatus.NOT_READ || st == ReadingStatus.NOT_INTERESTED) {
                rejectedSeries[s] = minOf(rejectedSeries[s] ?: Int.MAX_VALUE, i)
            }
        }
        // Komşuluk: aday, okunan kitaplara tema/yazar/tür bakımından ne kadar benziyor (okunmayanlara göre).
        val misses = shown.filter { !isHit(user.getValue(it.id)) }
        // Aynı karşılaştırmada temalar ve en iyi beş komşu tekrar tekrar ayrıştırılıp sıralanmaz.
        val shownThemes = shown.associateWith { it.themeIds.take(4) }
        val themeCache = HashMap<String, List<String>>()
        fun sim(a: Book, h: Book): Double {
            val ta = themeCache.getOrPut(a.id) { a.themeIds.take(4) }; val th = shownThemes.getValue(h)
            var x = 0.0
            if (SimilarityGraph.of(a.id).isNotEmpty()) {
                // v4.1: konu etiketi grafiği tema yerine (aynı yazar/seri komşu değildir; onlar aşağıda ayrıca sayılır).
                x = (SimilarityGraph.sim(a.id, h.id) ?: 0.0) * GRAPH_SCALE
            } else {
                for ((i, t) in ta.withIndex()) { val j = th.indexOf(t); if (j >= 0) x += (1.0 - 0.15 * i) * (1.0 - 0.15 * j) }
                if (ta.isNotEmpty() && th.isNotEmpty()) x /= sqrt(ta.size.toDouble() * th.size)
            }
            if (a.author == h.author) x += 0.6
            if (a.category == h.category) x += 0.15
            return x
        }
        fun knn(b: Book): Double {
            if (hits.isEmpty()) return 0.0
            fun top5(others: List<Book>): Double {
                val top = DoubleArray(5)
                for (other in others) {
                    val x = sim(b, other) * evidence(user.getValue(other.id))
                    if (x <= top[4]) continue
                    var i = 4
                    while (i > 0 && x > top[i - 1]) { top[i] = top[i - 1]; i-- }
                    top[i] = x
                }
                return top.sum() / 5.0
            }
            val hs = top5(hits)
            val ms = top5(misses)
            return hs - 0.5 * ms
        }
        val coread = HashMap<String, Double>()
        for (h in hits) CoReadingModel.neighbors[h.id]?.forEach { (t, sc) -> coread[t] = (coread[t] ?: 0.0) + sc }
        // Geniş katalogda az sayıdaki yanıtla önsel bilinirliği kaybetme; kişisel sinyal birikirken
        // tür ve popülerlik dilimi gözlemlerini ayrı ağırlıklandır.
        val priorScale = maxOf(0.8, 1.0 - n / 200.0)

        val coefficients = fitModel(shown, user, school, authorSeen, seriesSeen, base)
        return books.asSequence()
            .filter { user[it.id] == null && Ages.suitable(it, ageRange) }
            .filterNot { b ->
                val s = b.series
                val i = b.seriesIndex
                // Daha önce reddedilmiş bir serinin devamı arşiv destesine geri dönmez.
                s != null && i != null && (rejectedSeries[s] ?: Int.MAX_VALUE) < i && (seriesHit[s] ?: 0) == 0
            }
            .map { b ->
                val isSchool = school[b.id] == true
                var s = 0.9 * (ln(1.0 + b.popularity) - 2.5) + (if (isSchool) schoolPrior else 0.0) +
                    (if (b.category in preferred) 1.0 else 0.0)
                s += audiencePrior(b, ageRange)
                s *= priorScale
                for (f in features(b, isSchool, quickScan)) {
                    val sh = seen[f.key] ?: continue
                    var rate = ((hit[f.key] ?: 0.0) + ALPHA * base) / (sh + ALPHA)
                    if (f.key.startsWith("c:")) rate += UCB * sqrt(rate * (1 - rate) / (sh + ALPHA))
                    s += f.weight * (logit(rate) - lb)
                }
                // Düzenlileştirilmiş lojistik model (tür, popülerlik, dönem, okul, tema) her iki kipte de karışır.
                val learned = modelPrior(b, isSchool) + modelFeatures(b, isSchool).sumOf { (key, x) ->
                    (coefficients[key] ?: 0.0) * x
                } - lb
                s = (1.0 - 0.6) * s + 0.6 * learned
                val ah = authorHit[b.author] ?: 0
                val asn = authorSeen[b.author] ?: 0
                // Yazarın az bilinen eserleri (Kafka'nın kısa öyküleri, Shakespeare'in az okunan oyunları) aynı
                // yazardan bir kitap okundu diye öne fırlamasın: etki eserin bilinirliğiyle ölçeklenir.
                val known = 0.4 + 0.6 * minOf(1.0, ln(1.0 + b.popularity) / 3.5)
                if (ah > 0) {
                    // Tek bir okunan eser tüm yazarı kanıtlamaz; en az iki isabet daha güçlü kanıttır.
                    val strength = if (ah >= 2) 1.5 else 0.75
                    val familiarity = if (ah >= 2) 1.0 - 0.25 * (1.0 - known) else known
                    s += strength * (1.5 + 3.0 * (ah + 1.0) / (asn + 2.0)) * familiarity
                } else if (asn >= 2) {
                    s -= 0.8
                    if (!quickScan) {
                        // Çok eserli yazar: birkaç "okumadım" yazarın tamamını kapatmaz. Yazarı seven okurun eserlerin
                        // yaklaşık yarısını okuduğu varsayımıyla sonsal "seviyor" olasılığı × kalan eser sayısının logu.
                        val liked = AUTHOR_PRIOR * Math.pow(0.5, asn.toDouble())
                        val post = liked / (liked + 1.0 - AUTHOR_PRIOR)
                        s += AUTHOR_VOI * post * ln(1.0 + ((authorSizes[b.author] ?: 1) - asn).coerceAtLeast(0))
                    }
                }
                val ser = b.series
                if (ser != null && (seriesHit[ser] ?: 0) > 0) {
                    s += 4.0
                    // Okunan kitabın hemen devamı ya da öncesi en olası olandır.
                    val idx = b.seriesIndex
                    if (idx != null && hits.any { it.series == ser && it.seriesIndex != null && kotlin.math.abs(it.seriesIndex - idx) == 1 }) s += 1.0
                }
                if (!quickScan) {
                    // Geniş katalogda az bilinen aynı yazarın eserleri popülerlik önseli nedeniyle
                    // gereksiz yere görünmez kalmasın. Yazarın gerçek yanıt oranını örneklem
                    // büyüklüğüne göre genel okur oranına doğru küçültüp alt sınır olarak kullan.
                    if (ah > 0) {
                        val authorRate = (0.95 * (ah + 2.0 * base) / (asn + 2.0)).coerceIn(0.001, 0.95)
                        s = maxOf(s, logit(authorRate) - lb)
                    }
                    if (ser != null && (seriesHit[ser] ?: 0) > 0) {
                        s = maxOf(s, logit(0.7) - lb)
                    }
                    // Henüz az örneklenmiş türler için azalan keşif payı; tek tek eser/okur
                    // kimliklerine bağlı hiçbir özel ağırlık yoktur.
                    s += 4.0 / sqrt((seen["c:" + b.category] ?: 0.0) + 1.0)
                }
                // Henüz örneklenmemiş bir yazara ait bir yanıt, birden çok aday
                // hakkında bilgi verebilir. Sinyal iki gözlemden sonra yerini gerçek yanıtlara bırakır.
                if (!quickScan && asn < 2) {
                    s += 0.4 * ln((authorSizes[b.author] ?: 1).toDouble()) / sqrt(1.0 + asn)
                }
                if (quickScan) {
                    // Altılı taramada okunan bir kitap seri/yazar sorusunu açar: o sorudaki kitaplar da tek
                    // dokunuşla kaydedilir. Kartın beklenen değeri = isabet olasılığı × (1 + sorudaki kitaplar).
                    val ser2 = b.series
                    val g = if (ser2 != null) (seriesSizes[ser2] ?: 1) - 1 else (authorSizes[b.author] ?: 1) - 1
                    if (ser2 != null || g >= 2) s += GROUP_VALUE * ln(1.0 + minOf(g, 12))
                }
                s += (coread[b.id] ?: 0.0) * 6.0
                // Gün içinde sabit, çok küçük bir çeşitlilik.
                s += ((b.id.hashCode().toLong() * 31 + seed).mod(1000L)) / 1000.0 * 0.05
                b to s
            }
            .sortedByDescending { it.second }
            .toList()
            .let { l ->
                // Komşuluk yalnızca ayrıntılı sıralamada ve en iyi 400 adayda uygulanır (hız).
                if (quickScan) l else (l.take(400).map { (b, sc) -> b to sc + NEIGHBOR_WEIGHT * knn(b) } + l.drop(400)).sortedByDescending { it.second }
            }
            .let { if (quickScan) diversePage(it) else it.map { p -> p.first } }
    }

    /** Altılı taramanın ilk sayfası: puan sırasıyla, aynı kategoriden kartlar cezalandırılarak seçilir. */
    private fun diversePage(sorted: List<Pair<Book, Double>>): List<Book> {
        if (sorted.size <= 6) return sorted.map { it.first }
        val window = sorted.take(80).toMutableList()
        val page = ArrayList<Book>(6)
        while (page.size < 6 && window.isNotEmpty()) {
            var best = 0
            var bestScore = Double.NEGATIVE_INFINITY
            for (k in window.indices) {
                val (b, sc) = window[k]
                val adj = sc - PAGE_CATEGORY_PENALTY * page.count { it.category == b.category }
                if (adj > bestScore) { bestScore = adj; best = k }
            }
            page += window.removeAt(best).first
        }
        val used = page.map { it.id }.toHashSet()
        return page + sorted.asSequence().map { it.first }.filter { it.id !in used }
    }
}
