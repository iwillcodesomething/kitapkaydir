package com.kitapkaydir.app.domain

import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.data.statusEnum
import com.kitapkaydir.app.data.themeIds
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Motor v4 (V3.5): "Okuduklarımı ekle" 6'lı hızlı taramasının sıralayıcısı — kuyruk keşfi.
 *
 * Her kart bir gözlemdir (okudum / okumadım). Motor bu gözlemlerden okur başına bir model kurar ve kalan kataloğu
 * her ekranda yeniden sıralar:
 *
 * - **Kaynaklar:** popülerlik, tür, tema, dönem, kitle, okul klasikleri ve kaynaklı okuma listeleri (`CanonLists`:
 *   okul, dizi, ödül, kanon, çok satan). Her kaynağın ağırlığı **okur başına** öğrenilir: düzenlileştirilmiş
 *   lojistik model + kaynak başına gözlenen isabet oranı (beta düzeltmeli; aynı yazar/seriden gelen yanıtlar küme
 *   ağırlığıyla sayılır). Listeler için önsel 0'dır; yalnızca popülerlik ve okul klasikleri başlangıç bilgisi taşır
 *   ve popülerlik önseli gözlem arttıkça azalır. Hiçbir kaynağa sabit üstünlük yoktur.
 * - **Yazar:** okunan yazarın tanınmış eserleri (yazar içi popülerlikte ilk 3) tam artı alır, diğerleri azaltılmış;
 *   son okunandan sonra art arda ≥ 2 eseri okunmadıysa yazar, okunma oranıyla orantılı soğur.
 * - **Liste komşuluğu:** okurun ≥ 4 eserini okuduğu listenin tanınmış (okunmamışlar içinde ilk 3) üyeleri öne gelir.
 * - **Seri:** okurun izlediği seride (önceki bir cilt okunmuş) bir cilt "okumadım" ise sonraki ciltler gelmez.
 *   Seri sorusu yalnızca sıradaki cildi sorar (`ScanSession`).
 * - **Soru değeri:** okunursa açılan seri/yazar sorusu tek dokunuşla ek kitap kaydettirir.
 * - **Ekran çeşitliliği:** ilk 5 yuvada aynı yazardan ≤ 1, aynı kaynaktan ≤ 3 kart, aynı türden her ek karta ceza;
 *   son yuva kısıtsız en yüksek puan.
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

    private fun features(b: Book, school: Boolean, adaptive: Boolean): List<Feat> = buildList {
        add(Feat("pop", "pop", ln(b.popularity + 2.0) - 3.0))
        add(Feat("c:" + b.category, "tur", 1.0))
        // Tür tercihi ile tür içindeki popülerlik eğilimi birlikte öğrenilir.
        if (adaptive) add(Feat("cp:" + b.category, "tur", (ln(b.popularity + 2.0) - 3.0) * 0.5))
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

    /** Geçmiş cevaplar üzerinden eşit önselle kaynak isabeti öğrenilir.
     * Bir kaynağa kredi vermek için o karttan ÖNCEki gözlemlerle adaylık oluşmuş olmalı.
     * Birden fazla kaynak aynı kartı önerdiyse kanıt bölünür. Kartın sonucu önceki adaylığı değiştiremez.
     */
    fun sourceWeights(books: List<Book>, user: Map<String, UserBook>): Map<String, Double> {
        val sources = listOf("liste", "yazar", "seri", "tur", "tema", "pop")
        val evidence = sources.associateWith { doubleArrayOf(2.0, 2.0) }
        val byId = books.associateBy { it.id }
        val popMedian = books.map { it.popularity }.sorted().let { it.getOrElse(it.size / 2) { 0 } }
        val authors = HashSet<String>()
        val series = HashSet<String>()
        val lists = HashMap<String, Int>()
        val categories = HashMap<String, Int>()
        val themes = HashMap<String, Int>()
        val ordered = user.values.sortedBy { it.updatedAt }
        for (u in ordered) {
            val b = byId[u.bookId] ?: continue
            val memberships = CanonLists.of(b.id).filter { it.kind != "kiyas" }
            val ts = b.themeIds.take(3)
            val active = buildList {
                if (memberships.any { (lists[it.id] ?: 0) >= 2 }) add("liste")
                if (b.author in authors) add("yazar")
                if (b.series in series && b.seriesIndex != null) add("seri")
                if ((categories[b.category] ?: 0) >= 2) add("tur")
                if (ts.any { (themes[it] ?: 0) >= 2 }) add("tema")
                if (b.popularity > popMedian) add("pop")
            }
            val hit = isHit(u)
            for (key in active) evidence.getValue(key)[if (hit) 0 else 1] += 1.0 / active.size
            if (hit) {
                authors += b.author
                b.series?.let { series += it }
                memberships.forEach { lists[it.id] = (lists[it.id] ?: 0) + 1 }
                categories[b.category] = (categories[b.category] ?: 0) + 1
                ts.forEach { themes[it] = (themes[it] ?: 0) + 1 }
            }
        }
        // Oran tek başına çok az gözlenen kaynağı gereğinden fazla ödüllendirebilir.
        // Her kaynağa aynı Beta(2,2) önseli ve aynı destek düzenlemesi uygulanır.
        val means = evidence.mapValues { (_, v) ->
            val seen = v[0] + v[1] - 4.0
            v[0] / (v[0] + v[1]) * Math.pow(1.0 + seen, 0.8)
        }
        val mean = means.values.average().coerceAtLeast(0.01)
        // Aynı normalizasyon tüm kaynaklar için; üstünlük yalnızca gözlenen isabetten gelir.
        // Az yanıt varken kişiselleştirmenin ikinci katmanını devreye sokma.
        val trust = (ordered.size - 60.0).coerceAtLeast(0.0) / (ordered.size + 40.0)
        return means.mapValues { (_, v) -> 1.0 + ((v / mean).coerceIn(0.4, 2.0) - 1.0) * 0.30 * trust }
    }

    fun rank(
        books: List<Book>,
        user: Map<String, UserBook>,
        seed: Long,
        ageRange: String? = null,
        preferred: Set<String> = emptySet(),
    ): List<Book> = diversePage(scored(books, user, seed, ageRange, preferred))

    /** Ölçüm için: her adayı öneren baskın kaynak(lar) (virgülle). Sıralamayı değiştirmez. */
    fun sources(
        books: List<Book>, user: Map<String, UserBook>, seed: Long, ageRange: String? = null,
        preferred: Set<String> = emptySet(),
    ): Map<String, String> = scored(books, user, seed, ageRange, preferred).associate { it.first.id to it.third }

    /** Sıralı adaylar (kitap, puan, baskın kaynak) ve gözlem sayısı. */
    private fun scored(
        books: List<Book>, user: Map<String, UserBook>, seed: Long, ageRange: String?, preferred: Set<String>,
    ): List<Triple<Book, Double, String>> {
        val young = ageRange == "13–17" || ageRange == "18–24"
        val schoolPrior = if (young) 1.8 else 1.2
        val school = HashMap<String, Boolean>(books.size)
        books.forEach { school[it.id] = SchoolClassics.contains(it) }
        val byId = books.associateBy { it.id }
        val shown = user.keys.mapNotNull { byId[it] }
        val hits = shown.filter { isHit(user.getValue(it.id)) }
        val n = shown.size
        val base = (hits.size + 1.0) / (n + 12.0)
        val chronological = shown.sortedBy { user.getValue(it.id).updatedAt }
        val hitCategories = hits.groupingBy { it.category }.eachCount()
        val dominance = (hitCategories.values.maxOrNull() ?: 0).toDouble() / maxOf(1, hits.size)
        // Yeni ve güçlü liste kanıtı, eski tür çıkarımından bağımsız olarak işlenir.
        val recentLists = HashMap<String, Int>()
        for (b in chronological.takeLast(8).filter { isHit(user.getValue(it.id)) }) {
            for (l in CanonLists.of(b.id).filter { it.kind != "kiyas" }) {
                recentLists[l.id] = (recentLists[l.id] ?: 0) + 1
            }
        }
        // Henüz az sayıda isabet alınmış, belirli bir türe yoğunlaşan okurun kuyruğunu keşfet.
        // Eser, okur, tür kimliğine özel bir kural değildir; yalnızca gözlenen yanıtlar kullanılır.
        val adaptive = recentLists.values.none { it >= 4 } &&
            n >= 30 && hits.size <= 55 && base <= 0.35 && dominance >= 0.52

        // Yazar ve seri kümeleri korelasyonludur: aynı kaynaktan gelen çok sayıda yanıt bağımsız kanıt sayılmaz.
        val authorSeen = shown.groupingBy { it.author }.eachCount()
        val seriesSeen = shown.mapNotNull { it.series }.groupingBy { it }.eachCount()
        val rows = shown.map { b -> features(b, school[b.id] == true, adaptive) to (if (isHit(user.getValue(b.id))) 1.0 else 0.0) }
        val weights = shown.map { b ->
            1.0 / (Math.pow((authorSeen[b.author] ?: 1).toDouble(), 0.4) * Math.pow((seriesSeen[b.series] ?: 1).toDouble(), 0.3))
        }
        val offsets = DoubleArray(shown.size) { i -> ReadPredictor.audiencePrior(shown[i], ageRange) }
        val model = fit(rows, weights, offsets, schoolPrior, preferred, base)

        // Kaynak katsayıları: sonsal ortalama (Thompson örneklemesi denendi; tohuma duyarlılığı artırdı, ortalamayı
        // yükseltmedi — ilerleme notu).
        fun coef(key: String): Double = model.mean[key] ?: priorMean(key, schoolPrior, preferred)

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
        for (lid in listHit.filterValues { it >= LIST_MIN }.keys) {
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
            val cw = 1.0 / Math.pow(maxOf(authorSeen[b.author] ?: 1, seriesSeen[b.series] ?: 1).toDouble(), RATE_CLUSTER)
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

        val sourceWeight = sourceWeights(books, user)
        val dry = chronological.asReversed().takeWhile { !isHit(user.getValue(it.id)) }.size
        val catHits = hits.groupingBy { it.category }.eachCount()
        val catSeen = shown.groupingBy { it.category }.eachCount()
        val bucketSeen = shown.groupingBy { it.category + ":" + popBucket(it) }.eachCount()
        val median = books.map { it.popularity }.sorted().let { it.getOrElse(it.size / 2) { 0 } }
        val lowHits = hits.count { it.popularity <= median }
        val lowSeen = shown.count { it.popularity <= median }
        val highHits = hits.size - lowHits
        val highSeen = n - lowSeen
        val lowRatio = (lowHits + 1.0) / (lowSeen + 8.0)
        val highRatio = (highHits + 1.0) / (highSeen + 8.0)
        val warm = (n - 60.0).coerceAtLeast(0.0) / (n + 40.0)
        val out = ArrayList<Triple<Book, Double, String>>(unanswered.size)
        for (b in unanswered) {
            if (!Ages.suitable(b, ageRange)) continue
            val s = b.series
            val sequential = s != null && b.seriesIndex != null && (seriesSize[s] ?: 0) <= MAX_SEQUENTIAL_SERIES
            // Seri kapanması: okunmadığı söylenen cildin sonrakiler gelmez.
            if (s != null && b.seriesIndex != null && closedAt[s]?.let { it < b.seriesIndex } == true) continue
            val fs = features(b, school[b.id] == true, adaptive)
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
                if (lh < LIST_MIN) continue
                val strength = LIST_HOOD * (lh + 1.0) / ((listSeen[l.id] ?: 0) + 2.0)
                val rk = listRank[l.id to b.id] ?: continue
                // Bir listeden yeni tekrarlanan isabetler geldiyse en tanınır okunmamış üye
                // güçlü adaydır. Yükseliş listenin kişisel isabet oranıyla ölçeklenir.
                val anchor = if (rk == 0 && (recentLists[l.id] ?: 0) >= 4)
                    4.0 * ((lh + 1.0) / ((listSeen[l.id] ?: 0) + 2.0)) else 0.0
                listTerm = maxOf(listTerm, strength * (if (rk < 3) 1.0 else 0.25) + anchor)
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
            if (sequential || g >= 2) score += (if (adaptive) 1.25 else GROUP_VALUE) * ln(1.0 + minOf(g, 12))
            if (adaptive) {
                // Gözlenmemiş tür-popülerlik dilimlerinin belirsizliği için azalan keşif payı.
                val cats = catSeen[b.category] ?: 0
                val ch = catHits[b.category] ?: 0
                val categoryRate = (ch + 8.0 * base) / (cats + 8.0)
                val bs = bucketSeen[b.category + ":" + popBucket(b)] ?: 0
                val uncertainty = 2.0 * sqrt(categoryRate * (1 - categoryRate) / (bs + 2.0))
                score += uncertainty * warm
                if (b.popularity <= median) {
                    // Az bilinen eserleri, düşük/yüksek dilimlerin gözlenen oranlarına göre dene.
                    score += 3.0 * warm * (1.0 + (dry / 30.0).coerceAtMost(1.0)) *
                        (0.5 + lowRatio / (highRatio + 0.02)).coerceAtMost(3.0)
                }
            }
            val co = (coread[b.id] ?: 0.0) * 6.0
            score += co
            contrib["es"] = co
            score += ((b.id.hashCode().toLong() * 31 + seed).mod(1000L)) / 1000.0 * 0.05
            // Öğrenilmiş kaynak güveni, kartın kaynak katkılarının büyüklüğünü değiştirir.
            for ((source, weight) in sourceWeight) {
                val contribution = contrib[source] ?: continue
                val adjusted = if (contribution > 0.0) contribution * weight else contribution
                score += adjusted - contribution
                contrib[source] = adjusted
            }
            // Kitabı öneren kaynaklar: en güçlü katkının en az yarısını veren kaynaklar (çok kaynaklı aday).
            val top = contrib.values.maxOrNull() ?: 0.0
            val sources = contrib.entries.filter { it.value > 0.3 && it.value >= top * SOURCE_SHARE }
                .sortedByDescending { it.value }.joinToString(",") { it.key }.ifEmpty { "pop" }
            out += Triple(b, score, sources)
        }
        out.sortByDescending { it.second }
        return out
    }

    // Ayar sabitleri (laboratuvar taraması, ilerleme notu): oran/model karışımı, önsel azalması, soru değeri…
    private const val MODEL_MIX = 0.8
    private const val PRIOR_FLOOR = 0.8
    private const val PRIOR_N = 200.0
    private const val POP_PREC = 2.0
    private const val GROUP_VALUE = 0.8
    private const val GROUP_CAP = 12
    private const val PER_AUTHOR = 1
    private const val PER_SOURCE = 3
    private const val ALPHA = 4.0
    private const val UCB = 0.3
    private const val CAT_RATE = 2.5
    private const val LIST_RATE = 1.0
    private const val LIST_HOOD = 4.0
    private const val LIST_MIN = 4
    private const val RATE_CLUSTER = 0.5
    private const val CAT_PEN = 1.0
    private const val SOURCE_SHARE = 0.5
    private const val SATURATION = 1.5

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
    /**
     * Ekran: puan sırasıyla; aynı yazardan ≤ [PER_AUTHOR], aynı kaynaktan ≤ [PER_SOURCE] kart (kitabı birden çok kaynak
     * öneriyorsa kotası dolmamış olanına sayılır), aynı türden her ek karta [CAT_PEN] ceza ilk 5 yuvada uygulanır.
     * Son yuva kısıtsız en yüksek puanlı adaydır: okurun en güçlü kaynağı (çoğu zaman okunan yazarın sıradaki tanınmış
     * eseri) ekranda her zaman yer bulur. Bu yüzden bir ekranda aynı yazardan en çok 2 kart olabilir; son yuvayı da
     * yazar kuralına bağlamak yetiskin_35'i 83'ten 50'ye düşürdü (ilerleme notu).
     */
    private fun diversePage(sorted: List<Triple<Book, Double, String>>): List<Book> {
        if (sorted.size <= 6) return sorted.map { it.first }
        val window = sorted.take(120).toMutableList()
        val page = ArrayList<Triple<Book, Double, String>>(6)
        val quota = HashMap<String, Int>() // kaynak → bu ekranda o kaynağa sayılan kart
        fun freeSource(src: String): String? = src.split(',').firstOrNull { (quota[it] ?: 0) < PER_SOURCE }
        while (page.size < 5 && window.isNotEmpty()) {
            var best = -1
            var bestScore = Double.NEGATIVE_INFINITY
            for (k in window.indices) {
                val (b, sc, src) = window[k]
                if (page.count { it.first.author == b.author } >= PER_AUTHOR) continue
                if (freeSource(src) == null) continue
                val adj = sc - CAT_PEN * page.count { it.first.category == b.category }
                if (adj > bestScore) { bestScore = adj; best = k }
            }
            if (best < 0) break
            val pick = window.removeAt(best)
            freeSource(pick.third)?.let { quota[it] = (quota[it] ?: 0) + 1 }
            page += pick
        }
        // Son yuva: kısıtsız en yüksek puanlı aday.
        while (page.size < 6 && window.isNotEmpty()) page += window.removeAt(0)
        val ids = page.map { it.first.id }.toHashSet()
        return page.map { it.first } + sorted.asSequence().map { it.first }.filter { it.id !in ids }
    }
}
