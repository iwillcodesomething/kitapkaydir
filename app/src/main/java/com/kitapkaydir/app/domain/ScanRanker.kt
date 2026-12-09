package com.kitapkaydir.app.domain

import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.data.statusEnum
import com.kitapkaydir.app.data.themeIds
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Motor v4 (V3.5): "Okuduklarımı ekle" 6'lı hızlı taramasının sıralayıcısı — kuyruk keşfi.
 *
 * Her kart bir gözlemdir (okudum / okumadım). Motor bu gözlemlerden okur başına bir olasılık modeli kurar ve kalan
 * kataloğu her ekranda yeniden sıralar:
 *
 * - **Kaynaklar** (aday üretim sinyalleri): popülerlik, tür (kategori), tema, kaynaklı okuma listeleri
 *   (`CanonLists`: okul, dizi, ödül, kanon, çok satan), dönem, kitle. Her kaynağın katsayısı **okur başına**
 *   öğrenilir (düzenlileştirilmiş lojistik model); hiçbir kaynağa sabit üstünlük yoktur. Listeler için önsel 0'dır;
 *   yalnızca popülerlik ve okul klasikleri hiç gözlem yokken başlangıç bilgisi taşır ve önseller gözlem arttıkça
 *   çekilir.
 * - **Thompson örnekleme:** her ekranda katsayılar yaklaşık sonsal dağılımdan (Laplace) örneklenir; az gözlenen
 *   kaynak/özellik doğal olarak denenir, kuruyan kaynak soğur. Tohum (gün, gözlem sayısı) ile deterministiktir.
 * - **Yazar:** okunan yazarın yalnızca tanınmış eserleri (yazar içi popülerlikte ilk 3) güçlü artı alır; yazarın art
 *   arda iki eseri okunmadıysa (son okunandan sonra) yazar soğur.
 * - **Seri:** yalnızca sıradaki cilt gösterilir (okunan son cildin bir sonrakisi ya da serinin ilk cildi); bir cilt
 *   "okumadım" ise sonraki ciltler gelmez (seri kapanır). 12'den uzun "seriler" (ör. Olağanüstü Yolculuklar)
 *   bağımsız eserlerdir, seri kuralına girmez.
 * - **Ekran çeşitliliği:** aynı yazardan ≤ 1, aynı baskın kaynaktan ≤ 3 kart; en az 1 keşif yuvası (az gözlenen
 *   türden en iyi aday).
 *
 * Profil ya da kitap kimliğine bağlı hiçbir özel kural yoktur.
 */
object ScanRanker {

    /** Seri kuralının uygulandığı en uzun seri (daha uzunu bağımsız eserler koleksiyonudur). */
    const val MAX_SEQUENTIAL_SERIES = 12

    private fun isHit(u: UserBook): Boolean = ReadPredictor.isHit(u)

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

    private fun logistic(x: Double): Double = 1.0 / (1.0 + exp(-x.coerceIn(-30.0, 30.0)))

    private fun logit(p: Double): Double {
        val q = p.coerceIn(1e-3, 0.999)
        return ln(q / (1 - q))
    }

    /** Özellik → (grup, değer). Grup = kaynak (çeşitlilik ve açıklama için). */
    private class Feat(val key: String, val group: String, val x: Double)

    private fun features(b: Book, school: Boolean): List<Feat> = buildList {
        add(Feat("pop", "pop", ln(b.popularity + 2.0) - 3.0))
        add(Feat("c:" + b.category, "tur", 1.0))
        b.themeIds.take(3).forEach { add(Feat("t:$it", "tema", 0.6)) }
        add(Feat("e:" + era(b), "donem", 0.5))
        add(Feat("a:" + (b.audience ?: "-"), "kitle", 0.7))
        if (school) add(Feat("school", "liste", 1.0))
        val lists = CanonLists.of(b.id).filter { it.kind != "kiyas" }
        lists.forEach { add(Feat("l:" + it.id, "liste", 1.0)) }
        lists.map { it.kind }.distinct().forEach { add(Feat("lk:$it", "liste", 0.7)) }
        if (lists.isEmpty() && !school) add(Feat("l:-", "liste", 0.5))
    }

    /** Gözlem yokken başlangıç bilgisi (önsel ortalama) ve düzenlileştirme gücü (önsel kesinliği). */
    private fun priorMean(key: String, schoolPrior: Double, preferred: Set<String>): Double = when {
        key == "pop" -> 1.3
        key == "school" -> schoolPrior
        key.startsWith("c:") && key.removePrefix("c:") in preferred -> 1.0
        else -> 0.0
    }

    private fun precision(key: String): Double = when {
        key == "bias" -> 0.05
        key == "pop" -> POP_PREC
        key == "school" -> 1.0
        else -> 1.2
    }

    class Model(val mean: Map<String, Double>, val variance: Map<String, Double>, val bias: Double)

    private fun fit(
        rows: List<Pair<List<Feat>, Double>>, weights: List<Double>, offsets: DoubleArray,
        schoolPrior: Double, preferred: Set<String>, base: Double,
    ): Model {
        val columns = LinkedHashMap<String, MutableList<Pair<Int, Double>>>()
        rows.forEachIndexed { i, (fs, _) -> fs.forEach { f -> columns.getOrPut(f.key) { ArrayList() }.add(i to f.x) } }
        val w = HashMap<String, Double>()
        for (k in columns.keys) w[k] = priorMean(k, schoolPrior, preferred)
        var bias = logit(base) - 0.6
        val eta = DoubleArray(rows.size) { i -> offsets[i] + bias + rows[i].first.sumOf { (w[it.key] ?: 0.0) * it.x } }
        val curv = HashMap<String, Double>()
        repeat(8) {
            // Sabit terim
            run {
                var g = -0.05 * (bias - (logit(base) - 0.6))
                var h = 0.05
                for (i in rows.indices) {
                    val p = logistic(eta[i]); g += (rows[i].second - p) * weights[i]; h += p * (1 - p) * weights[i]
                }
                val d = (g / h).coerceIn(-1.5, 1.5)
                bias += d
                for (i in rows.indices) eta[i] += d
            }
            for ((key, entries) in columns) {
                val cur = w.getValue(key)
                val prec = precision(key)
                var g = -prec * (cur - priorMean(key, schoolPrior, preferred))
                var h = prec
                for ((i, x) in entries) {
                    val p = logistic(eta[i])
                    g += (rows[i].second - p) * x * weights[i]
                    h += p * (1 - p) * x * x * weights[i]
                }
                val d = (g / h).coerceIn(-1.5, 1.5)
                w[key] = cur + d
                curv[key] = h
                for ((i, x) in entries) eta[i] += d * x
            }
        }
        return Model(w, curv.mapValues { 1.0 / it.value }, bias)
    }

    fun rank(
        books: List<Book>,
        user: Map<String, UserBook>,
        seed: Long,
        ageRange: String? = null,
        preferred: Set<String> = emptySet(),
    ): List<Book> = scored(books, user, seed, ageRange, preferred).let { diversePage(it.first, it.second) }

    /** Sıralı adaylar (kitap, puan, baskın kaynak) ve gözlem sayısı. */
    private fun scored(
        books: List<Book>, user: Map<String, UserBook>, seed: Long, ageRange: String?, preferred: Set<String>,
    ): Pair<List<Triple<Book, Double, String>>, Map<String, Int>> {
        val young = ageRange == "13–17" || ageRange == "18–24"
        val schoolPrior = if (young) 1.8 else 1.2
        val school = HashMap<String, Boolean>(books.size)
        books.forEach { school[it.id] = SchoolClassics.contains(it) }
        val byId = books.associateBy { it.id }
        val shown = user.keys.mapNotNull { byId[it] }
        val hits = shown.filter { isHit(user.getValue(it.id)) }
        val n = shown.size
        val base = (hits.size + 1.0) / (n + 12.0)

        // Yazar ve seri kümeleri korelasyonludur: aynı kaynaktan gelen çok sayıda yanıt bağımsız kanıt sayılmaz.
        val authorSeen = shown.groupingBy { it.author }.eachCount()
        val seriesSeen = shown.mapNotNull { it.series }.groupingBy { it }.eachCount()
        val rows = shown.map { b -> features(b, school[b.id] == true) to (if (isHit(user.getValue(b.id))) 1.0 else 0.0) }
        val weights = shown.map { b ->
            1.0 / (Math.pow((authorSeen[b.author] ?: 1).toDouble(), 0.4) * Math.pow((seriesSeen[b.series] ?: 1).toDouble(), 0.3))
        }
        val offsets = DoubleArray(shown.size) { i -> ReadPredictor.audiencePrior(shown[i], ageRange) }
        val model = fit(rows, weights, offsets, schoolPrior, preferred, base)

        // Thompson örnekleme: katsayılar yaklaşık sonsaldan; tohum gün + gözlem sayısı.
        val rng = Random(seed * 31 + n)
        val sampled = HashMap<String, Double>()
        fun coef(key: String): Double = sampled.getOrPut(key) {
            val m = model.mean[key] ?: priorMean(key, schoolPrior, preferred)
            val v = model.variance[key] ?: (1.0 / precision(key))
            m + sqrt(v) * gaussian(rng) * THOMPSON_SCALE
        }

        // Yazar: okunan / okunmayan; son okunandan sonra art arda okunmayan sayısı (gösterim sırasıyla).
        val authorHit = hits.groupingBy { it.author }.eachCount()
        val missStreak = HashMap<String, Int>()
        for (b in shown) {
            missStreak[b.author] = if (isHit(user.getValue(b.id))) 0 else (missStreak[b.author] ?: 0) + 1
        }
        val authorRank = HashMap<String, Int>()
        books.groupBy { it.author }.forEach { (_, ws) ->
            ws.sortedByDescending { it.popularity }.forEachIndexed { i, b -> authorRank[b.id] = i }
        }

        // Seri: sıradaki cilt kuralı.
        val seriesSize = books.mapNotNull { it.series }.groupingBy { it }.eachCount()
        val seriesState = HashMap<String, Pair<Int, Int>>() // seri → (okunan en büyük sıra, reddedilen en küçük sıra)
        for (b in shown) {
            val s = b.series ?: continue
            val i = b.seriesIndex ?: continue
            val (r, x) = seriesState[s] ?: (0 to Int.MAX_VALUE)
            seriesState[s] = if (isHit(user.getValue(b.id))) maxOf(r, i) to x else r to minOf(x, i)
        }
        // Okur seriyi izliyorken (önceki bir cilt okunmuş) bir cilt "okumadım" dendiyse seri orada kapanır.
        val closedAt = HashMap<String, Int>()
        for (b in shown) {
            val s = b.series ?: continue
            val i = b.seriesIndex ?: continue
            if (isHit(user.getValue(b.id))) continue
            val readBefore = shown.any { it.series == s && (it.seriesIndex ?: Int.MAX_VALUE) < i && isHit(user.getValue(it.id)) }
            if (readBefore) closedAt[s] = minOf(closedAt[s] ?: Int.MAX_VALUE, i)
        }
        val unanswered = books.filter { user[it.id] == null }
        val nextVolume = HashMap<String, Int>() // seri → gösterilebilecek tek cilt sırası
        unanswered.filter { it.series != null && it.seriesIndex != null && (seriesSize[it.series] ?: 0) <= MAX_SEQUENTIAL_SERIES }
            .groupBy { it.series!! }
            .forEach { (s, vs) ->
                val (r, x) = seriesState[s] ?: (0 to Int.MAX_VALUE)
                val cand = vs.mapNotNull { it.seriesIndex }.filter { it > r }.minOrNull()
                if (cand != null && cand < x) nextVolume[s] = cand
            }
        val seriesHit = hits.mapNotNull { it.series }.groupingBy { it }.eachCount()
        // Liste komşuluğu: okurun okuduğu listede (≥ 2 okunan) listenin tanınmış okunmamış üyeleri öne gelir.
        val listHit = HashMap<String, Int>()
        val listSeen = HashMap<String, Int>()
        for (b in shown) for (l in CanonLists.of(b.id)) {
            if (l.kind == "kiyas") continue
            listSeen[l.id] = (listSeen[l.id] ?: 0) + 1
            if (isHit(user.getValue(b.id))) listHit[l.id] = (listHit[l.id] ?: 0) + 1
        }
        val listRank = HashMap<Pair<String, String>, Int>() // (liste, kitap) → liste içi okunmamış popülerlik sırası
        val unansweredIds = HashSet<String>()
        books.forEach { if (user[it.id] == null && Ages.suitable(it, ageRange)) unansweredIds += it.id }
        for (lid in listHit.keys) {
            val l = CanonLists.all.firstOrNull { it.id == lid } ?: continue
            l.members.filter { it in unansweredIds }.mapNotNull { byId[it] }.sortedByDescending { it.popularity }
                .forEachIndexed { i, b -> listRank[lid to b.id] = i }
        }
        val authorSizes = books.groupingBy { it.author }.eachCount()

        // Özellik başına gözlenen isabet oranı (beta düzeltmeli): kişisel sinyali hızlı yakalar (V3 motorundaki gibi).
        val rHit = HashMap<String, Double>()
        val rSeen = HashMap<String, Double>()
        for (b in shown) {
            val h = isHit(user.getValue(b.id))
            // Aynı yazar/seriden gelen yanıtlar korelasyonlu: oran istatistiğinde küme ağırlığıyla sayılır.
            val cw = 1.0 / Math.pow((authorSeen[b.author] ?: 1).toDouble() * (seriesSeen[b.series] ?: 1).toDouble(), RATE_CLUSTER)
            for ((k, wt) in rateFeatures(b, school[b.id] == true)) {
                rSeen[k] = (rSeen[k] ?: 0.0) + cw
                if (h) rHit[k] = (rHit[k] ?: 0.0) + cw
            }
        }
        val lb = logit(base)
        // Popülerlik önseli ekran ilerledikçe azalır; kişisel popülerlik eğilimi (oran ve model) yerini alır.
        val priorScale = maxOf(PRIOR_FLOOR, 1.0 - n / PRIOR_N)

        val coread = HashMap<String, Double>()
        for (h in hits) CoReadingModel.neighbors[h.id]?.forEach { (t, sc) -> coread[t] = (coread[t] ?: 0.0) + sc }

        val out = ArrayList<Triple<Book, Double, String>>(unanswered.size)
        for (b in unanswered) {
            if (!Ages.suitable(b, ageRange)) continue
            val s = b.series
            val sequential = s != null && b.seriesIndex != null && (seriesSize[s] ?: 0) <= MAX_SEQUENTIAL_SERIES
            if (sequential && GATE && nextVolume[s] != b.seriesIndex) continue
            // Seri kapanması: okunmadığı söylenen cildin sonrakiler gelmez.
            if (CLOSE && sequential && closedAt[s]?.let { it < b.seriesIndex!! } == true) continue
            val fs = features(b, school[b.id] == true)
            val contrib = HashMap<String, Double>()
            var learned = model.bias + ReadPredictor.audiencePrior(b, ageRange) - lb
            for (f in fs) {
                val c = coef(f.key) * f.x
                learned += c
                contrib[f.group] = (contrib[f.group] ?: 0.0) + c * MODEL_MIX
            }
            val isSchool = school[b.id] == true
            var rate = (0.9 * (ln(1.0 + b.popularity) - 2.5) + (if (isSchool) schoolPrior else 0.0) +
                (if (b.category in preferred) 1.0 else 0.0) + ReadPredictor.audiencePrior(b, ageRange)) * priorScale
            contrib["pop"] = (contrib["pop"] ?: 0.0) + (1 - MODEL_MIX) * 0.9 * (ln(1.0 + b.popularity) - 2.5) * priorScale
            for ((k, wt) in rateFeatures(b, isSchool)) {
                val sh = rSeen[k] ?: continue
                var r = ((rHit[k] ?: 0.0) + ALPHA * base) / (sh + ALPHA)
                if (k.startsWith("c:")) r += UCB * sqrt(r * (1 - r) / (sh + ALPHA))
                val c = wt * (logit(r) - lb)
                rate += c
                val g = groupOf(k)
                contrib[g] = (contrib[g] ?: 0.0) + (1 - MODEL_MIX) * c
            }
            var score = (1 - MODEL_MIX) * rate + MODEL_MIX * learned
            // Yazar
            val ah = authorHit[b.author] ?: 0
            val streak = missStreak[b.author] ?: 0
            val rankInAuthor = authorRank[b.id] ?: 0
            val asn = authorSeen[b.author] ?: 0
            var authorTerm = 0.0
            if (ah > 0) {
                val strength = 1.2 + 2.5 * (ah + 1.0) / (asn + 2.0)
                authorTerm = strength * (if (rankInAuthor < 3) 1.0 else 0.35)
            }
            // Yazar doygunluğu: son okunandan sonra art arda 2+ okunmayan eser → yazar soğur; soğuma yazarın bu
            // okurdaki okunma oranı düştükçe güçlenir (çok okunan yazarda tek tük "okumadım" yazarı kapatmaz).
            if (streak >= 2) authorTerm -= SATURATION * (streak - 1) * (1.0 - (ah + 0.5) / (asn + 1.0))
            score += authorTerm
            contrib["yazar"] = authorTerm
            // Liste komşuluğu
            var listTerm = 0.0
            for (l in CanonLists.of(b.id)) {
                val lh = listHit[l.id] ?: 0
                if (lh < 2) continue
                val strength = LIST_HOOD * (lh + 1.0) / ((listSeen[l.id] ?: 0) + 2.0)
                val rk = listRank[l.id to b.id] ?: continue
                listTerm = maxOf(listTerm, strength * (if (rk < 3) 1.0 else 0.25))
            }
            score += listTerm
            contrib["liste"] = (contrib["liste"] ?: 0.0) + listTerm
            // Seri: okunan serinin sıradaki cildi
            var seriesTerm = 0.0
            if (sequential && (seriesHit[s] ?: 0) > 0) seriesTerm = 4.0
            score += seriesTerm
            contrib["seri"] = seriesTerm
            // Soru değeri: okunursa açılan seri/yazar sorusundaki kitaplar da tek dokunuşla kaydedilir.
            val g = if (sequential) (seriesSize[s] ?: 1) - 1 else minOf(GROUP_CAP, (authorSizes[b.author] ?: 1) - 1)
            if (sequential || g >= 2) score += GROUP_VALUE * ln(1.0 + minOf(g, 12))
            val co = (coread[b.id] ?: 0.0) * 6.0
            score += co
            contrib["es"] = co
            score += ((b.id.hashCode().toLong() * 31 + seed).mod(1000L)) / 1000.0 * 0.05
            val dominant = contrib.maxByOrNull { it.value }?.key ?: "pop"
            out += Triple(b, score, dominant)
        }
        out.sortByDescending { it.second }
        val catSeen = shown.groupingBy { it.category }.eachCount()
        return out to catSeen
    }

    var THOMPSON_SCALE = 0.0
    var MODEL_MIX = 0.6
    var PRIOR_FLOOR = 0.8
    var PRIOR_N = 200.0
    var POP_PREC = 2.0
    var GROUP_VALUE = 0.8
    var GROUP_CAP = 12
    var EXPLORE = false
    var PER_AUTHOR = 1
    var ALPHA = 4.0
    var UCB = 1.0
    var CAT_RATE = 2.5
    var LIST_RATE = 1.0
    var LIST_HOOD = 0.0
    var RATE_CLUSTER = 0.5

    private fun popBucket(b: Book): Int = minOf(9, (ln(1.0 + b.popularity) / 0.5).toInt())

    private fun groupOf(k: String): String = when {
        k.startsWith("c:") -> "tur"
        k.startsWith("p:") -> "pop"
        k.startsWith("t:") -> "tema"
        k.startsWith("l:") || k.startsWith("lk:") || k == "school" -> "liste"
        k.startsWith("e:") -> "donem"
        else -> "kitle"
    }

    /** Oran özellikleri ve ağırlıkları. */
    private fun rateFeatures(b: Book, school: Boolean): List<Pair<String, Double>> = buildList {
        add("c:" + b.category to CAT_RATE)
        add("p:" + popBucket(b) to 1.0)
        add("e:" + era(b) to 0.6)
        if (school) add("school" to 1.0)
        b.themeIds.take(3).forEach { add("t:$it" to 0.3) }
        add("a:" + (b.audience ?: "-") to 1.0)
        CanonLists.of(b.id).filter { it.kind != "kiyas" }.forEach { add("l:" + it.id to LIST_RATE / 2) }
        CanonLists.of(b.id).filter { it.kind != "kiyas" }.map { it.kind }.distinct().forEach { add("lk:$it" to LIST_RATE / 2) }
    }
    var GATE = false
    var SATURATION = 1.5
    var CLOSE = true
    var DIVERSE = true

    private fun gaussian(rng: Random): Double {
        // Box–Muller
        val u1 = rng.nextDouble().coerceAtLeast(1e-12)
        val u2 = rng.nextDouble()
        return sqrt(-2.0 * ln(u1)) * kotlin.math.cos(2 * Math.PI * u2)
    }

    /**
     * Ekran: puan sırasıyla; aynı yazardan ≤ 1, aynı baskın kaynaktan ≤ 3, aynı türden ikinci karta ceza; son yuva
     * keşif: en az gözlenen türlerden en iyi aday.
     */
    private fun diversePage(sorted: List<Triple<Book, Double, String>>, catSeen: Map<String, Int>): List<Book> {
        if (sorted.size <= 6) return sorted.map { it.first }
        val window = sorted.take(120).toMutableList()
        val page = ArrayList<Triple<Book, Double, String>>(6)
        while (page.size < 5 && window.isNotEmpty()) {
            var best = -1
            var bestScore = Double.NEGATIVE_INFINITY
            for (k in window.indices) {
                val (b, sc, src) = window[k]
                if (page.count { it.first.author == b.author } >= PER_AUTHOR) continue
                if (page.count { it.third == src } >= 3) continue
                val adj = sc - 1.0 * page.count { it.first.category == b.category }
                if (adj > bestScore) { bestScore = adj; best = k }
            }
            if (best < 0) break
            page += window.removeAt(best)
        }
        // Keşif yuvası: sayfadaki türler dışında, en az gözlenmiş türlerden en iyi aday.
        val used = page.map { it.first.category }.toSet()
        val explore = if (!EXPLORE) null else window.filter { it.first.category !in used && page.none { p -> p.first.author == it.first.author } }
            .minWithOrNull(compareBy<Triple<Book, Double, String>>({ catSeen[it.first.category] ?: 0 }, { -it.second }))
        if (explore != null) { page += explore; window.remove(explore) }
        while (page.size < 6 && window.isNotEmpty()) page += window.removeAt(0)
        val ids = page.map { it.first.id }.toHashSet()
        return page.map { it.first } + sorted.asSequence().map { it.first }.filter { it.id !in ids }
    }
}
