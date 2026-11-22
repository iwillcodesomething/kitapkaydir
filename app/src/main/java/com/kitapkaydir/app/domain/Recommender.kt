package com.kitapkaydir.app.domain

import com.kitapkaydir.app.ui.L
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.Category
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.data.categoryEnum
import com.kitapkaydir.app.data.statusEnum
import com.kitapkaydir.app.data.themeIds

data class Recommendation(val book: Book, val score: Double, val reason: String)

/**
 * Anonim eş-okuma modeli (Faz 4c). Sunucuda en az [MIN_READERS] farklı okuyucunun birlikte okuduğu
 * eser çiftlerinden üretilir; tek bir kişinin listesi hiçbir zaman çıkarılamaz. Boşsa motor eski kurallarla çalışır.
 */
object CoReadingModel {
    const val MIN_READERS = 20

    @Volatile
    var neighbors: Map<String, List<Pair<String, Double>>> = emptyMap()
}

/**
 * Faz 1 öneri ve "okumuş olabileceklerin" motoru. Yönerge v2, Bölüm 7.
 *
 * Cihaz üzerinde, açıklanabilir kurallarla çalışır: kategori, yazar, seri, okur profili (tema, uzunluk,
 * dönem — bkz. [Taste]), anonim eş-okuma ve popülerlik önseli.
 */
object Recommender {

    private data class Profile(
        val category: Map<String, Double>,
        val author: Map<String, Double>,
        val readAuthors: Set<String>,
        val readSeries: Map<String, Int>,
        val rejectedSeries: Map<String, Int>,
        /** Anonim eş-okuma: okuduğun eserleri okuyanların da okuduğu eserler (hedef → puan). */
        val coread: Map<String, Double>,
        /** Eş-okuma puanının en çok geldiği, okunmuş eserin adı (açıklama için). */
        val coreadSource: Map<String, String>,
        /** Tema, uzunluk ve dönem eğilimleriyle okur profili. */
        val taste: TasteProfile,
    )

    /** Ekranda gösterilen okur profili. */
    fun taste(books: List<Book>, user: Map<String, UserBook>): TasteProfile = Taste.build(books, user)

    private data class Fit(val theme: Double, val themes: List<String>, val length: Double, val era: Double, val total: Double)

    private fun fit(book: Book, t: TasteProfile): Fit {
        val (tm, ids) = Taste.themeMatch(book, t)
        val theme = tm * 2.4 * (0.4 + 0.6 * t.confidence)
        val length = Taste.lengthFit(book, t)
        val lengthAdj = if (t.pageCenter != null && book.pages != null) (length - 0.5) * 0.8 else 0.0
        val eraAdj = Taste.eraFit(book, t) * 0.6
        return Fit(tm, ids, length, eraAdj, theme + lengthAdj + eraAdj + Taste.dropAdjust(book, t))
    }

    private fun themeReason(ids: List<String>): String {
        val labels = ids.map { Themes.label(it).lowercase(L.locale) }
        return if (labels.size >= 2) {
            L.t("Sevdiğin ${labels[0]} ve ${labels[1]} temalarında", "In the ${labels[0]} and ${labels[1]} themes you love")
        } else {
            L.t("Sevdiğin ${labels[0]} temasında", "In the ${labels[0]} theme you love")
        }
    }

    private fun profile(books: List<Book>, user: Map<String, UserBook>): Profile {
        val cat = HashMap<String, Double>()
        val auth = HashMap<String, Double>()
        val readAuthors = HashSet<String>()
        val readSeries = HashMap<String, Int>()
        val rejectedSeries = HashMap<String, Int>()
        for (book in books) {
            val u = user[book.id] ?: continue
            // Okur profiliyle aynı ağırlıklar (puan, bırakma, ilgi çekmeme).
            val weight = Taste.statusWeight(u)
            cat[book.category] = (cat[book.category] ?: 0.0) + weight
            auth[book.author] = (auth[book.author] ?: 0.0) + weight
            val s = book.series
            val idx = book.seriesIndex
            if (u.statusEnum == ReadingStatus.READ) {
                readAuthors += book.author
                if (s != null && idx != null) readSeries[s] = maxOf(readSeries[s] ?: 0, idx)
            }
            if ((u.statusEnum == ReadingStatus.NOT_READ || u.statusEnum == ReadingStatus.NOT_INTERESTED) && s != null && idx != null) {
                rejectedSeries[s] = minOf(rejectedSeries[s] ?: Int.MAX_VALUE, idx)
            }
        }
        val co = HashMap<String, Double>()
        val coSrc = HashMap<String, String>()
        val best = HashMap<String, Double>()
        val neighbors = CoReadingModel.neighbors
        if (neighbors.isNotEmpty()) {
            val titles = books.associate { it.id to it.title }
            for ((id, u) in user) {
                val w = when (u.statusEnum) {
                    ReadingStatus.READ -> 1.0 + ((u.rating ?: 3) - 3) * 0.25
                    ReadingStatus.READING -> 0.8
                    ReadingStatus.DROPPED -> -0.3
                    else -> continue
                }
                for ((target, score) in neighbors[id] ?: continue) {
                    co[target] = (co[target] ?: 0.0) + score * w
                    if (score * w > (best[target] ?: 0.0)) {
                        best[target] = score * w
                        titles[id]?.let { coSrc[target] = it }
                    }
                }
            }
        }
        return Profile(cat, auth, readAuthors, readSeries, rejectedSeries, co, coSrc, Taste.build(books, user))
    }

    /** Popülerlik önseli (Vikipedi dil sayısı) logaritmik ölçekte; çok bilinen eserler baskın olmasın. */
    private fun damp(w: Double): Double = kotlin.math.sign(w) * kotlin.math.ln(1.0 + kotlin.math.abs(w))

    private fun pop(book: Book): Double = kotlin.math.ln(1.0 + book.popularity)

    /** Sıralamayı günden güne hafifçe değiştiren, ama gün içinde sabit kalan küçük bir çeşitlilik değeri. */
    private fun jitter(id: String, seed: Long): Double =
        ((id.hashCode().toLong() * 31 + seed).mod(1000L)) / 1000.0 * 0.3

    /** Önerilenler: okunmamış, okuma listesinde olmayan, bırakılmamış eserler. */
    fun recommend(
        books: List<Book>,
        user: Map<String, UserBook>,
        earlyHabit: Boolean,
        seed: Long,
        limit: Int = 20,
        /** İlk açılışta seçilen kategoriler: profil zayıfken yön verir, okudukça etkisi azalır. */
        preferred: Set<String> = emptySet(),
        ageRange: String? = null,
    ): List<Recommendation> {
        val p = profile(books, user)
        val coldness = 1.0 - (p.taste.signalCount / 8.0).coerceIn(0.0, 1.0) * 0.6
        // Yetişkin okura çocuk kitapları, kendisi seçmedikçe öne çıkmaz.
        val teen = ageRange == "13–17"
        val kidsWanted = Category.COCUK.id in preferred || teen
        val excluded = setOf(ReadingStatus.READ, ReadingStatus.READING, ReadingStatus.WANT, ReadingStatus.DROPPED, ReadingStatus.NOT_INTERESTED)
        val scored = books
            .filter { user[it.id]?.statusEnum !in excluded }
            .map { book ->
                // Logaritmik ölçek: tek bir seriden okunan 6 kitap (Harry Potter) bir kategoriyi ezici biçimde
                // öne çıkarmasın; 1 → 0.69, 3 → 1.39, 6 → 1.95.
                val cat = damp(p.category[book.category] ?: 0.0)
                val author = damp(p.author[book.author] ?: 0.0)
                val nextInSeries = book.series != null && book.seriesIndex != null &&
                    (p.readSeries[book.series] ?: -1) == book.seriesIndex - 1
                val easy = if (earlyHabit && book.easyEntry) 1.2 else 0.0
                val co = p.coread[book.id] ?: 0.0
                val f = fit(book, p.taste)
                val prefPrior = if (book.category in preferred) 1.2 * coldness else 0.0
                val kidPenalty = if (book.category == Category.COCUK.id && !kidsWanted) -1.0 else 0.0
                val score = prefPrior + kidPenalty + cat * 0.8 + author * 0.8 + easy + (if (nextInSeries) 2.5 else 0.0) + co * 2.0 + f.total +
                    pop(book) * 0.12 + jitter(book.id, seed)
                val coSource = p.coreadSource[book.id]
                val reason = when {
                    nextInSeries -> L.t("Serinin devamı: ${book.series}", "Next in the series: ${book.series}")
                    co >= 0.4 && coSource != null -> L.t("$coSource okuyanlar bunu da okudu", "Readers of $coSource also read this")
                    f.theme >= 0.45 && f.themes.isNotEmpty() -> themeReason(f.themes)
                    author >= 0.69 -> L.t("${book.author} kitaplarını seviyorsun", "You enjoy ${book.author}'s books")
                    f.theme >= 0.25 && f.themes.isNotEmpty() -> themeReason(f.themes)
                    cat >= 0.69 -> L.t("${book.categoryEnum.label} okumalarına yakın", "Close to your ${book.categoryEnum.label} reads")
                    prefPrior > 0 && p.taste.signalCount < 3 ->
                        L.t("Seçtiğin ${book.categoryEnum.label} türünden", "From the ${book.categoryEnum.label} genre you picked")
                    f.length >= 0.85 && p.taste.pageRange != null && book.pages != null ->
                        L.t("Rahat bitirdiğin uzunlukta: ${book.pages} sayfa", "A length you finish comfortably: ${book.pages} pages")
                    easy > 0 -> L.t("Akıcı ve giriş kolay bir kitap", "An easy, gripping read")
                    else -> L.t("Keşfetmeye değer", "Worth discovering")
                }
                Recommendation(book, score, reason)
            }
            .sortedByDescending { it.score }
        return diversify(scored, limit)
    }

    /**
     * "Buna benzer kitaplar" (kitap detayı): ortak temalar, aynı yazar, serinin devamı, eş-okuma ve kategori.
     * Okunmuş/bırakılmış/ilgi çekmemiş kitaplar gösterilmez; aynı yazardan en fazla 2 kitap.
     */
    fun similar(target: Book, books: List<Book>, user: Map<String, UserBook>, limit: Int = 10): List<Recommendation> {
        val hidden = setOf(ReadingStatus.READ, ReadingStatus.DROPPED, ReadingStatus.NOT_INTERESTED)
        val targetThemes = target.themeIds
        val co = CoReadingModel.neighbors[target.id].orEmpty().toMap()
        val scored = books.asSequence()
            .filter { it.id != target.id && user[it.id]?.statusEnum !in hidden }
            .mapNotNull { b ->
                val shared = b.themeIds.filter { it in targetThemes }
                // Ortak temalar, her iki kitapta da öne çıkan temalarsa daha değerlidir.
                val themeScore = shared.sumOf { t ->
                    val i = targetThemes.indexOf(t)
                    val j = b.themeIds.indexOf(t)
                    (1.0 - i * 0.12) * (1.0 - j * 0.12)
                }
                val sameAuthor = b.author == target.author
                val nextInSeries = target.series != null && b.series == target.series &&
                    target.seriesIndex != null && b.seriesIndex == target.seriesIndex + 1
                val coScore = co[b.id] ?: 0.0
                val score = themeScore * 1.4 + (if (sameAuthor) 1.2 else 0.0) + (if (nextInSeries) 3.0 else 0.0) +
                    coScore * 3.0 + (if (b.category == target.category) 0.5 else 0.0) + pop(b) * 0.05
                if (score < 1.0) return@mapNotNull null
                val reason = when {
                    nextInSeries -> L.t("Serinin devamı", "Next in the series")
                    coScore >= 0.3 -> L.t("Bunu okuyanlar onu da okudu", "Readers of this also read it")
                    shared.size >= 2 -> L.t(
                        "Ortak temalar: ${Themes.label(shared[0]).lowercase(L.locale)}, ${Themes.label(shared[1]).lowercase(L.locale)}",
                        "Shared themes: ${Themes.label(shared[0]).lowercase(L.locale)}, ${Themes.label(shared[1]).lowercase(L.locale)}",
                    )
                    shared.size == 1 && !sameAuthor -> L.t("Ortak tema: ${Themes.label(shared[0]).lowercase(L.locale)}", "Shared theme: ${Themes.label(shared[0]).lowercase(L.locale)}")
                    sameAuthor -> L.t("Aynı yazardan", "Same author")
                    else -> L.t("Benzer tür", "Similar genre")
                }
                Recommendation(b, score, reason)
            }
            .sortedByDescending { it.score }
            .toList()
        return diversify(scored, limit)
    }

    /** Aynı yazardan en fazla 2 öneri. */
    private fun diversify(list: List<Recommendation>, limit: Int): List<Recommendation> {
        val perAuthor = HashMap<String, Int>()
        val result = ArrayList<Recommendation>()
        for (r in list) {
            val c = perAuthor[r.book.author] ?: 0
            if (c >= 2) continue
            perAuthor[r.book.author] = c + 1
            result += r
            if (result.size >= limit) break
        }
        return result
    }

    /** Başlangıç için: giriş kolaylığı yüksek, henüz ilişki kurulmamış eserler. */
    fun starters(
        books: List<Book>,
        user: Map<String, UserBook>,
        seed: Long,
        limit: Int = 10,
        preferred: Set<String> = emptySet(),
        ageRange: String? = null,
    ): List<Recommendation> {
        val kidsWanted = Category.COCUK.id in preferred || ageRange == "13–17"
        val p = if (user.isEmpty()) null else Taste.build(books, user)
        return books.filter { it.easyEntry && user[it.id]?.statusEnum.let { s -> s == null || s == ReadingStatus.NOT_READ || s == ReadingStatus.UNSURE } }
            .filter { kidsWanted || it.category != Category.COCUK.id }
            .sortedByDescending {
                pop(it) * 0.4 + jitter(it.id, seed) * 3 +
                    (if (it.category in preferred) 1.5 else 0.0) +
                    (p?.let { t -> Taste.themeMatch(it, t).first * 1.5 } ?: 0.0)
            }
            .take(limit)
            .map { Recommendation(it, 1.0, L.t("Kısa sürede içine çeken bir başlangıç", "A start that pulls you in quickly")) }
    }

    /**
     * Keşfet destesi: hiç kaydırılmamış eserler, okur profiline göre puanlanmış (gerekçeleriyle).
     * Profil, adayların değil tüm kitapların (okunanların) üzerinden kurulur.
     */
    fun discoverDeck(
        books: List<Book>,
        user: Map<String, UserBook>,
        category: Category?,
        earlyHabit: Boolean,
        seed: Long,
        preferred: Set<String> = emptySet(),
        ageRange: String? = null,
    ): List<Recommendation> {
        val signal = books.filter { user[it.id] != null }
        val candidates = books.filter { user[it.id] == null && (category == null || it.category == category.id) }
        // recommend() profili kendisine verilen listeden kurar: okunanlar + adaylar birlikte verilir, adaylar süzülür.
        val ids = candidates.map { it.id }.toHashSet()
        return recommend(signal + candidates, user, earlyHabit, seed, limit = Int.MAX_VALUE, preferred = preferred, ageRange = ageRange)
            .filter { it.book.id in ids }
            // İnternetten yeni gelen eserler, profile uyuyorlarsa destede biraz öne alınır (taze içerik).
            .map { if (it.book.source == com.kitapkaydir.app.data.SOURCE_ONLINE) it.copy(score = it.score + 0.5) else it }
            .sortedByDescending { it.score }
            .let { diversifyDeck(it, Taste.build(books, user).likedThemes.map { t -> t.first }) }
    }

    /**
     * Destede çeşitlilik: en yüksek puanlıları sırayla alırken son kartlarla aynı kategori, aynı ana tema ve aynı
     * yazar için ceza uygulanır (gerçek kullanıcı testinde ilk 15 kartın tamamı "fantastik" çıkmıştı; sevilen
     * distopya kitapları hiç görünmüyordu). Tüm deste değil, en iyi 300 aday yeniden sıralanır.
     */
    private fun diversifyDeck(list: List<Recommendation>, liked: List<String> = emptyList()): List<Recommendation> {
        val window = list.take(300).toMutableList()
        val out = ArrayList<Recommendation>(list.size)
        // Sevilen ilk 3 temanın her biri ilk kartlarda en az bir kez temsil edilsin.
        val uncovered = liked.take(3).toMutableSet()
        while (window.isNotEmpty()) {
            val recent = out.takeLast(5)
            var best = 0
            var bestScore = Double.NEGATIVE_INFINITY
            for (k in 0 until minOf(40, window.size)) {
                val r = window[k]
                val sameCat = recent.count { it.book.category == r.book.category }
                val theme = r.book.themeIds.firstOrNull()
                val sameTheme = if (theme == null) 0 else recent.count { it.book.themeIds.firstOrNull() == theme }
                val sameAuthor = out.takeLast(3).any { it.book.author == r.book.author }
                val covers = r.book.themeIds.take(2).any { it in uncovered }
                val adj = r.score - 0.8 * sameCat - 0.4 * sameTheme - (if (sameAuthor) 1.5 else 0.0) + (if (covers) 0.9 else 0.0)
                if (adj > bestScore) { bestScore = adj; best = k }
            }
            val picked = window.removeAt(best)
            uncovered.removeAll(picked.book.themeIds.take(2).toSet())
            out += picked
        }
        return out + list.drop(300)
    }

    /**
     * "Okumuş olabileceklerin" sıralaması (arşiv modu). Yönerge v2, Bölüm 7.2.
     * Okunan serinin devamı ve okunan yazarlar öne alınır; reddedilen serinin devamı gösterilmez.
     */
    fun archiveDeck(books: List<Book>, user: Map<String, UserBook>, seed: Long, ageRange: String? = null): List<Book> {
        // Genç okurlar okul kitaplarını daha yakın zamanda okumuştur.
        val young = ageRange == "13–17" || ageRange == "18–24"
        val schoolBoost = if (young) 2.2 else 1.6
        val p = profile(books, user)
        val authorCounts = books.filter { user[it.id]?.statusEnum == ReadingStatus.READ }.groupingBy { it.author }.eachCount()
        return books
            .filter { user[it.id] == null }
            .filterNot { b ->
                val s = b.series
                val i = b.seriesIndex
                s != null && i != null && (p.rejectedSeries[s] ?: Int.MAX_VALUE) < i
            }
            .map { b ->
                val s = b.series
                val i = b.seriesIndex
                var score = 0.0
                if (s != null && i != null) {
                    val readUpTo = p.readSeries[s] ?: 0
                    score += when {
                        // Serinin daha sonraki bir kitabı okunduysa öncekiler neredeyse kesin okunmuştur
                        // (eskiden bu durumda -1 alıyordu: HP 6 okunmuşken HP 2 sona düşüyordu).
                        readUpTo >= i -> 4.0
                        readUpTo == i - 1 && i > 1 -> 3.0
                        i == 1 -> 0.5
                        else -> -0.5
                    }
                }
                val authorReads = authorCounts[b.author] ?: 0
                if (authorReads > 0) score += 1.0 + 0.3 * minOf(authorReads, 3)
                if (b.easyEntry) score += 0.3
                // Okul yıllarında sık okunan eserler büyük olasılıkla okunmuştur.
                if (SchoolClassics.contains(b)) score += schoolBoost
                score += (p.category[b.category] ?: 0.0) * 0.3
                // Okuduklarına tematik olarak yakın eserleri okumuş olma olasılığı da daha yüksektir.
                score += Taste.themeMatch(b, p.taste).first * 2.0
                // Okuduklarını okuyanların da okuduğu eserler büyük olasılıkla okunmuştur.
                score += (p.coread[b.id] ?: 0.0) * 3.0
                // Okumuş olma olasılığının önseli: çok okunan eserler daha olası.
                score += pop(b) * 0.6
                b to score + jitter(b.id, seed)
            }
            .sortedByDescending { it.second }
            .map { it.first }
    }
}
