package com.kitapkaydir.app.domain

import com.kitapkaydir.app.ui.L
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.Category
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.data.categoryEnum
import com.kitapkaydir.app.data.statusEnum
import com.kitapkaydir.app.data.themeIds

/**
 * Bir öneri. [terms] skoru oluşturan katkı terimleridir (toplamları = [score]); [reasonTerm] gösterilen açıklamanın
 * dayandığı terimdir. Açıklama her zaman skorun en büyük iki katkısından birinden üretilir (V2, uydurma neden yok).
 */
data class Recommendation(
    val book: Book,
    val score: Double,
    val reason: String,
    val reasonTerm: String = "",
    val terms: Map<String, Double> = emptyMap(),
)

/** Yaş bandı yardımcıları (onboarding'deki aralıklar). */
object Ages {
    /**
     * Aralığın alt sınırı (yaş uygunluğu için); bilinmiyorsa null. Bandın en küçük okuru korunur: 13–17 seçen
     * 13 yaşındaki okura `minAge` 16 olan kitap önerilmez.
     */
    fun lower(ageRange: String?): Int? = when (ageRange) {
        null -> null
        "55+" -> 55
        else -> ageRange.substringBefore("–").toIntOrNull()
    }

    /** V8 yaş bantları: 13 yaş altı, 13–17, 18+, belirtilmemiş (güvenli varsayılan = 13–17 kuralları). */
    enum class Band { CHILD, TEEN, ADULT, UNKNOWN }

    fun band(ageRange: String?): Band = when (ageRange) {
        null, "" -> Band.UNKNOWN
        "7–12" -> Band.CHILD
        "13–17" -> Band.TEEN
        else -> Band.ADULT
    }

    /** 13 yaş altı: reklam, paylaşım menüsü, internet araması ve yetişkin içerik yok. */
    fun isChild(ageRange: String?): Boolean = band(ageRange) == Band.CHILD

    /** Paylaşım menüsü (sistem paylaşım sayfası) açılabilir mi; 13 yaş altında yalnızca galeriye kaydetme. */
    fun canShare(ageRange: String?): Boolean = !isChild(ageRange)

    /** Kitap aramasında internetten (Open Library) sonuç: yaş sinyali olmadığından 13 yaş altında kapalı. */
    fun canSearchOnline(ageRange: String?): Boolean = !isChild(ageRange)

    /** Reşit olmayan (reklamda yaşa uygun içerik etiketi). */
    fun isMinor(ageRange: String?): Boolean = ageRange == "7–12" || ageRange == "13–17"

    /** Kitap bu yaş bandına uygun mu: `minAge` bandın alt sınırını aşmamalı; çocuklara yetişkin kitlesi gösterilmez. */
    fun suitable(book: Book, ageRange: String?): Boolean {
        val lower = lower(ageRange)
        if (lower != null && (book.minAge ?: 0) > lower) return false
        return ReadPredictor.allowedFor(book, ageRange)
    }
}

/**
 * Anonim eş-okuma modeli (Faz 4c). Sunucuda en az [MIN_READERS] farklı okuyucunun birlikte okuduğu
 * eser çiftlerinden üretilir; tek bir kişinin listesi hiçbir zaman çıkarılamaz. Boşsa motor eski kurallarla çalışır.
 */
object CoReadingModel {
    const val MIN_READERS = 20

    /**
     * Open Library okur listelerinden (CC0) derleme zamanında üretilen eş-okuma modelleri
     * (tools/okurveri/es_listeleme.py). Ağ gerekmez; dosya yoksa boştur.
     *  - [bundled]: öneriler ("ne okuyacağın"), EASE (KARARLAR #64, #65).
     *  - [bundledDeck]: kart destesi ("okumuş olabileceklerin"), kosinüs eş-listeleme (KARARLAR #60, #61).
     *    Deste, okunmuş kitabı tanıma işidir ve persona/gerçek kullanıcı ölçümleri bu tabloyla doğrulandı.
     */
    val bundled: Map<String, List<Pair<String, Double>>> by lazy { loadBundled("/coread_ol.json.gz") }
    val bundledDeck: Map<String, List<Pair<String, Double>>> by lazy { loadBundled("/coread_ol_kosinus.json.gz") }

    /** Öneri motorunun kullandığı komşular. */
    @Volatile
    var neighbors: Map<String, List<Pair<String, Double>>> = bundled

    /** Kart destesinin ([ReadPredictor]) kullandığı komşular. */
    @Volatile
    var deckNeighbors: Map<String, List<Pair<String, Double>>> = bundledDeck

    /** Eş-okuma teriminin ağırlığı; terim okur başına 0–1 normalleştirilir. 2 → 4 (#62) → 10 (EASE, #64) → 24 (baskı verisi ve yazar sınırı 5 ile doğrulamada 24–64 düzlüğü; KARARLAR #68). */
    @Volatile
    var weight: Double = 24.0

    /** Sunucudan gelen modeli uygulamayla gelenle birleştirir; puanlar toplanır, kitap başına en çok [limit] komşu. */
    fun mergeWithBundled(
        model: Map<String, List<Pair<String, Double>>>,
        bundled: Map<String, List<Pair<String, Double>>> = this.bundled,
        limit: Int = 100,
    ): Map<String, List<Pair<String, Double>>> {
        if (model.isEmpty()) return bundled
        val out = HashMap<String, List<Pair<String, Double>>>()
        for (key in bundled.keys + model.keys) {
            val m = HashMap<String, Double>()
            for ((t, v) in bundled[key].orEmpty() + model[key].orEmpty()) m[t] = (m[t] ?: 0.0) + v
            out[key] = m.entries.sortedByDescending { it.value }.take(limit).map { it.key to it.value }
        }
        return out
    }

    /** Sunucu modelini her iki tabloya da uygular. */
    fun applyServerModel(model: Map<String, List<Pair<String, Double>>>) {
        neighbors = mergeWithBundled(model, bundled)
        deckNeighbors = mergeWithBundled(model, bundledDeck, limit = 40)
    }

    internal fun loadBundled(path: String): Map<String, List<Pair<String, Double>>> = runCatching {
        val stream = CoReadingModel::class.java.getResourceAsStream(path) ?: return@runCatching emptyMap()
        val text = java.util.zip.GZIPInputStream(stream).bufferedReader(Charsets.UTF_8).use { it.readText() }
        val items = org.json.JSONObject(text).getJSONObject("items")
        val out = HashMap<String, List<Pair<String, Double>>>(items.length())
        for (key in items.keys()) {
            val arr = items.getJSONArray(key)
            out[key] = (0 until arr.length()).map { i -> arr.getJSONArray(i).let { it.getString(0) to it.getDouble(1) } }
        }
        out
    }.getOrDefault(emptyMap())
}

/**
 * İçerik benzerliği (V14, KARARLAR #101): eş-okuma verisinden bağımsız, kitabın kendi konu, tema, tür, okur kitlesi
 * ve dönem bilgisinden derleme zamanında üretilen komşular (tools/icerik/icerik_komsu.py). Eş-okuma verisi Open Library
 * liste yazarlarının (çoğu yetişkin edebiyat okuru) zevkini taşır; içerik terimi bu verinin az kapsadığı okuru
 * (Verne, Harry Potter, Dahl okuru gibi) kendi okuduklarına benzeyen kitaplara yöneltir.
 */
object IcerikModel {
    val komsular: Map<String, List<Pair<String, Double>>> by lazy { yukle("/icerik_komsu.json.gz") }

    /** Sürüm 2 (V16): kimlik listesi + [sıra, benzerlik×1000] satırları (daha küçük APK, daha hızlı yükleme). */
    internal fun yukle(path: String): Map<String, List<Pair<String, Double>>> = runCatching {
        val stream = IcerikModel::class.java.getResourceAsStream(path) ?: return@runCatching emptyMap()
        val text = java.util.zip.GZIPInputStream(stream).bufferedReader(Charsets.UTF_8).use { it.readText() }
        val o = org.json.JSONObject(text)
        if (!o.has("ids")) return@runCatching CoReadingModel.loadBundled(path)
        val ids = o.getJSONArray("ids")
        val rows = o.getJSONArray("rows")
        val idList = Array(ids.length()) { ids.getString(it) }
        val out = HashMap<String, List<Pair<String, Double>>>(idList.size * 2)
        for (i in idList.indices) {
            val r = rows.getJSONArray(i)
            if (r.length() == 0) continue
            out[idList[i]] = (0 until r.length() / 2).map { k -> idList[r.getInt(2 * k)] to r.getInt(2 * k + 1) / 1000.0 }
        }
        out
    }.getOrDefault(emptyMap())

    /**
     * İçerik teriminin ağırlığı; terim okur başına 0–1 normalleştirilir ve tanınırlığın karesiyle kısılır. 0 = kapalı.
     * 6: Türk gerçek okurlarda (profil-2, Ekrem'in yedeği) iyileşme, Open Library okurlarında kapı içinde (KARARLAR #101).
     */
    @Volatile var weight = 6.0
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
        /** İçerik benzerliği: sevdiğin kitaplara konu/tema/kitle olarak benzeyen eserler (hedef → 0–1). */
        val icerik: Map<String, Double>,
        val icerikSource: Map<String, String>,
        /** Tema, uzunluk ve dönem eğilimleriyle okur profili. */
        val taste: TasteProfile,
    )

    /** Ekranda gösterilen okur profili. */
    fun taste(books: List<Book>, user: Map<String, UserBook>): TasteProfile = Taste.build(books, user)

    private data class Fit(
        val theme: Double, val themes: List<String>, val length: Double, val era: Double,
        val themeScore: Double, val lengthAdj: Double, val drop: Double,
    ) {
        val total: Double get() = themeScore + lengthAdj + era + drop
    }

    private fun fit(book: Book, t: TasteProfile): Fit {
        val (tm, ids) = Taste.themeMatch(book, t)
        val theme = tm * 2.4 * (0.4 + 0.6 * t.confidence)
        val length = Taste.lengthFit(book, t)
        val lengthAdj = if (t.pageCenter != null && book.pages != null) (length - 0.5) * 0.8 else 0.0
        val eraAdj = Taste.eraFit(book, t) * 0.6
        return Fit(tm, ids, length, eraAdj, theme, lengthAdj, Taste.dropAdjust(book, t))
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
                    // Puan yönü korunur (KARARLAR #82): 1 yıldızlı kitabın eş-okurları artık öne çıkmaz, geri itilir.
                    ReadingStatus.READ -> readWeight(u.rating)
                    ReadingStatus.READING -> 0.8
                    ReadingStatus.DROPPED -> -0.3
                    // V11.1: "İlgimi çeker" (okuma listesi) eş-okuma sinyali; 0 = kullanılmaz.
                    ReadingStatus.WANT -> if (wantWeight > 0.0) wantWeight else continue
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
        // Okur başına en yüksek puana bölünür (0–1): eş-okuma terimi geçmişin uzunluğundan bağımsız kalır;
        // 1000+ kitaplık okurda ham toplam diğer sinyalleri eziyordu (KARARLAR #64).
        val coMax = co.values.maxOrNull() ?: 0.0
        if (coMax > 0) for (k in co.keys.toList()) co[k] = co.getValue(k) / coMax
        val (ic, icSrc) = icerikProfili(books, user)
        return Profile(cat, auth, readAuthors, readSeries, rejectedSeries, co, coSrc, ic, icSrc, Taste.build(books, user))
    }

    /** İçerik komşuları (V14): okunan, okunmakta olan ve okumak istenen kitapların benzerleri artı; bırakılan ve "ilgimi çekmedi" eksi. */
    private fun icerikProfili(books: List<Book>, user: Map<String, UserBook>): Pair<Map<String, Double>, Map<String, String>> {
        if (IcerikModel.weight == 0.0) return emptyMap<String, Double>() to emptyMap()
        val komsu = IcerikModel.komsular
        if (komsu.isEmpty()) return emptyMap<String, Double>() to emptyMap()
        val titles = books.associate { it.id to it.title }
        val ic = HashMap<String, Double>(); val src = HashMap<String, String>(); val best = HashMap<String, Double>()
        for ((id, u) in user) {
            val w = when (u.statusEnum) {
                ReadingStatus.READ -> readWeight(u.rating)
                ReadingStatus.READING -> 0.8
                ReadingStatus.WANT -> wantWeight
                ReadingStatus.DROPPED -> -0.3
                ReadingStatus.NOT_INTERESTED -> if (ZevkGeriBildirimi.yalnizKitap(u.dropReason)) 0.0 else icerikRed
                else -> 0.0
            }
            if (w == 0.0) continue
            for ((target, s) in komsu[id] ?: continue) {
                ic[target] = (ic[target] ?: 0.0) + s * w
                if (s * w > (best[target] ?: 0.0)) { best[target] = s * w; titles[id]?.let { src[target] = it } }
            }
        }
        val mx = ic.values.maxOrNull() ?: 0.0
        if (mx > 0) for (k in ic.keys.toList()) ic[k] = ic.getValue(k) / mx
        return ic to src
    }

    /**
     * İçerik benzerliği tanınırlığa göre kısılır: konu benzerliği az bilinen kitapları da yakalar (Ermenice çevriyazı
     * kopyaları, yerel baskılar); okur bu kitapları tanımadığında öneri "alakasız" görünür (KARARLAR #100).
     */
    @Volatile var icerikTaninTaban = 0.0
    @Volatile var icerikTaninUs = 2.0
    private fun icerikTanin(book: Book): Double =
        if (icerikTaninTaban >= 1.0) 1.0 else icerikTaninTaban + (1.0 - icerikTaninTaban) * Math.pow(TurkTanin.capped(book), icerikTaninUs)

    /** İçerik teriminde "ilgimi çekmedi" kitabın ağırlığı (V14). */
    @Volatile var icerikRed = -0.3

    /** V11.1: okuma listesindeki ("İlgimi çeker") kitabın eş-okuma ağırlığı (KARARLAR #92). */
    @Volatile var wantWeight = 0.8

    /** Eş-okuma teriminde okunan kitabın ağırlığı; null = puansız. Önceden 1 yıldız bile +0,5 sayılıyordu. */
    @Volatile var ratingWeights = doubleArrayOf(-0.6, 0.0, 0.8, 1.2, 1.5)

    fun readWeight(rating: Int?): Double = if (rating == null || rating !in 1..5) 1.0 else ratingWeights[rating - 1]

    /** Popülerlik önseli (Vikipedi dil sayısı) logaritmik ölçekte; çok bilinen eserler baskın olmasın. */
    private fun damp(w: Double): Double = kotlin.math.sign(w) * kotlin.math.ln(1.0 + kotlin.math.abs(w))

    @Volatile var popWeight = 0.5

    /** Profille ilişkisiz eserde tanınırlık teriminin payı (KARARLAR #81). */
    @Volatile var trUnrelated = 0.2

    /**
     * V12.1: Türk okur önselinin okura göre ölçeği. Okuduğu (ya da okuduğu/okumak istediği) kitapların çoğu Türkiye'de
     * az bilinen eserlerse önsel küçülür; az sinyalli (soğuk) okurda ve Türkiye'de bilinen eserleri okuyan okurda tam
     * kalır. [trOkurEsik] altındaki tanınır payında 0, [trOkurTam] ve üstünde 1, arası doğrusal (KARARLAR #96).
     */
    @Volatile var trOkurEsik = 0.5
    @Volatile var trOkurTam = 0.9
    @Volatile var trOkurEnAz = 5

    fun trOkurOlcegi(books: List<Book>, user: Map<String, UserBook>): Double {
        if (trOkurEsik < 0.0) return 1.0
        var n = 0; var tanir = 0
        for (b in books) {
            val s = user[b.id]?.statusEnum ?: continue
            if (s != ReadingStatus.READ && s != ReadingStatus.READING) continue
            n++
            if (TurkTanin.score(b) >= TurkTanin.TANINIR) tanir++
        }
        if (n < trOkurEnAz) return 1.0
        val pay = tanir.toDouble() / n
        return ((pay - trOkurEsik) / (trOkurTam - trOkurEsik).coerceAtLeast(1e-6)).coerceIn(0.0, 1.0)
    }

    /**
     * Tanınırlığın artı katkısı profille ilişkili eserlerde tam, ilişkisizlerde [trUnrelated] oranındadır (az bilinen
     * esere eksi katkı her zaman tamdır): ünlü ama okurun
     * zevkine uzak kitaplar (Türk edebiyatı okuruna Gazap Üzümleri) öneriyi doldurmaz; ilişkili adaylar arasında ise
     * Türk okurun tanıdığı öne geçer. Hiç sinyal yokken (ilk açılış, tercih yok) her eser ilişkili sayılır.
     */
    private fun trGate(book: Book, p: Profile, f: Fit, preferred: Set<String>): Double {
        val anySignal = preferred.isNotEmpty() || p.category.values.any { it > 0 } || p.coread.isNotEmpty()
        if (!anySignal) return 1.0
        val related = book.category in preferred || (p.category[book.category] ?: 0.0) > 0.0 ||
            (p.author[book.author] ?: 0.0) > 0.0 || (p.coread[book.id] ?: 0.0) > 0.05 || f.theme > 0.2
        return if (related) 1.0 else trUnrelated
    }

    private fun pop(book: Book): Double = kotlin.math.ln(1.0 + book.popularity)

    /** Sıralamayı günden güne hafifçe değiştiren, ama gün içinde sabit kalan küçük bir çeşitlilik değeri. */
    private fun jitter(id: String, seed: Long): Double =
        ((id.hashCode().toLong() * 31 + seed).mod(1000L)) / 1000.0 * 0.3

    /** "İlgimi çekmedi" soğuması: son 7 günde aynı temada 3 ret, o temayı 7 gün geri iter. */
    const val COOLDOWN_DAYS = 7L
    const val COOLDOWN_REJECTS = 3

    /** Son [COOLDOWN_DAYS] günde en az [COOLDOWN_REJECTS] kez "ilgimi çekmedi" denen temalar. */
    fun cooledThemes(books: List<Book>, user: Map<String, UserBook>, now: Long): Set<String> {
        val since = now - COOLDOWN_DAYS * 86_400_000L
        val count = HashMap<String, Int>()
        for (b in books) {
            val u = user[b.id] ?: continue
            if (u.statusEnum != ReadingStatus.NOT_INTERESTED || u.updatedAt < since || ZevkGeriBildirimi.yalnizKitap(u.dropReason)) continue
            b.themeIds.take(2).forEach { count[it] = (count[it] ?: 0) + 1 }
        }
        return count.filterValues { it >= COOLDOWN_REJECTS }.keys
    }

    /** Önerilenler: okunmamış, okuma listesinde olmayan, bırakılmamış eserler. Aynı eserin kayıtları tek eser sayılır ([Works]). */
    fun recommend(
        books: List<Book>,
        user: Map<String, UserBook>,
        earlyHabit: Boolean,
        seed: Long,
        limit: Int = 20,
        /** İlk açılışta seçilen kategoriler: profil zayıfken yön verir, okudukça etkisi azalır. */
        preferred: Set<String> = emptySet(),
        ageRange: String? = null,
        now: Long = System.currentTimeMillis(),
    ): List<Recommendation> {
        IsIzleyici.bildir("oneriler")
        val (b, u) = Works.collapse(books, user)
        return recommendWorks(b, u, earlyHabit, seed, limit, preferred, ageRange, now)
    }

    private fun recommendWorks(
        books: List<Book>,
        user: Map<String, UserBook>,
        earlyHabit: Boolean,
        seed: Long,
        limit: Int,
        preferred: Set<String>,
        ageRange: String?,
        now: Long,
    ): List<Recommendation> {
        val p = profile(books, user)
        val coldness = 1.0 - (p.taste.signalCount / 8.0).coerceIn(0.0, 1.0) * 0.6
        // Yetişkin okura çocuk kitapları, kendisi seçmedikçe öne çıkmaz.
        val young = Ages.isMinor(ageRange)
        val kidsWanted = Category.COCUK.id in preferred || young
        val excluded = setOf(ReadingStatus.READ, ReadingStatus.READING, ReadingStatus.WANT, ReadingStatus.DROPPED, ReadingStatus.NOT_INTERESTED)
        // "İlgimi çekmedi" öğrenmesi: aynı yazar/kategoriye her ret biraz daha az ekler (azalan ağırlık).
        val niAuthor = HashMap<String, Int>()
        val niCat = HashMap<String, Int>()
        for (b in books) {
            val ni = user[b.id] ?: continue
            if (ni.statusEnum != ReadingStatus.NOT_INTERESTED) continue
            // V9.2: "yalnızca bu kitap" ve öneri denetimindeki "alakasız" yanıtı genellenmez, yalnızca o kitabı gizler
            // (nedenli yanıtların cezası ZevkGeriBildirimi'nde).
            if (ZevkGeriBildirimi.yalnizKitap(ni.dropReason)) continue
            niAuthor[b.author] = (niAuthor[b.author] ?: 0) + 1
            niCat[b.category] = (niCat[b.category] ?: 0) + 1
        }
        val cooled = cooledThemes(books, user, now)
        // V9.2 zevk geri bildirimi: "bana göre değil" nedenleri (yazar dışlanır, tür/konu cezalandırılır; KARARLAR #86).
        val ceza = ZevkGeriBildirimi.kur(books, user)
        val trOlcek = trOkurOlcegi(books, user)
        val scored = books
            .filter { user[it.id]?.statusEnum !in excluded && Ages.suitable(it, ageRange) && !ceza.dislanir(it) }
            .map { book ->
                // Logaritmik ölçek: tek bir seriden okunan 6 kitap (Harry Potter) bir kategoriyi ezici biçimde
                // öne çıkarmasın; 1 → 0.69, 3 → 1.39, 6 → 1.95.
                val cat = damp(p.category[book.category] ?: 0.0)
                val author = damp(p.author[book.author] ?: 0.0)
                val nextInSeries = book.series != null && book.seriesIndex != null &&
                    (p.readSeries[book.series] ?: -1) == book.seriesIndex - 1
                val f = fit(book, p.taste)
                val nA = niAuthor[book.author] ?: 0
                val nC = niCat[book.category] ?: 0
                val coolHit = book.themeIds.take(2).any { it in cooled }
                val terms = linkedMapOf(
                    T_PREF to if (book.category in preferred) 1.2 * coldness else 0.0,
                    T_KID to if (book.category == Category.COCUK.id && !kidsWanted) -1.0 else 0.0,
                    T_AGE to if (young) ReadPredictor.audiencePrior(book, ageRange) * 0.5 else 0.0,
                    T_CAT to cat * 0.8,
                    T_AUTHOR to author * 0.8,
                    T_EASY to if (earlyHabit && book.easyEntry) 1.2 else 0.0,
                    T_SERIES to if (nextInSeries) 2.5 else 0.0,
                    T_CO to (p.coread[book.id] ?: 0.0) * CoReadingModel.weight,
                    T_ICERIK to (p.icerik[book.id] ?: 0.0) * IcerikModel.weight * icerikTanin(book),
                    T_THEME to f.themeScore,
                    T_LENGTH to f.lengthAdj,
                    T_ERA to f.era,
                    T_DROP to f.drop,
                    T_NI to -(1.2 * (1.0 - 0.5.pow(nA)) + 0.6 * (1.0 - 0.5.pow(nC))),
                    T_COOL to if (coolHit) -3.0 else 0.0,
                    T_FB to ceza.puan(book),
                    T_POP to pop(book) * popWeight,
                    // Merkezlenmiş (−0,5): sıralamayı değiştirmez, ama açıklama seçiminde diğer terimleri ezmez.
                    T_TR to (TurkTanin.capped(book) - 0.5).let { d -> d * TurkTanin.recWeight * trOlcek * (if (d > 0) trGate(book, p, f, preferred) else 1.0) },
                    T_JITTER to jitter(book.id, seed),
                )
                val score = terms.values.sum()
                val (term, reason) = explain(book, terms, f, p)
                Recommendation(book, score, reason, term, terms)
            }
            .sortedByDescending { it.score }
        return diversify(scored, limit)
    }

    const val T_PREF = "pref"; const val T_KID = "kid"; const val T_AGE = "age"; const val T_CAT = "category"
    const val T_AUTHOR = "author"; const val T_EASY = "easy"; const val T_SERIES = "series"; const val T_CO = "coread"
    const val T_THEME = "theme"; const val T_LENGTH = "length"; const val T_ERA = "era"; const val T_DROP = "drop"
    const val T_NI = "notInterested"; const val T_COOL = "cooldown"; const val T_POP = "popularity"; const val T_TR = "turkReaders"; const val T_JITTER = "explore"
    const val T_FB = "feedback"; const val T_ICERIK = "content"

    private val REASON_PRIORITY = listOf(
        T_SERIES, T_CO, T_ICERIK, T_THEME, T_AUTHOR, T_CAT, T_PREF, T_LENGTH, T_ERA, T_EASY, T_AGE, T_POP, T_TR, T_JITTER,
    )

    private fun Double.pow(n: Int): Double = Math.pow(this, n.toDouble())

    /**
     * Açıklama: skorun en büyük iki pozitif katkısından metni olan ilki. Böylece gösterilen neden her zaman
     * motorun gerçekten en çok tarttığı terimlerden biridir.
     */
    private fun explain(book: Book, terms: Map<String, Double>, f: Fit, p: Profile): Pair<String, String> {
        // İlk iki katkı içinden daha özgül olan neden seçilir (seri > eş-okuma > tema > yazar > tür > …).
        val top = terms.entries.filter { it.value > 0.0 }.sortedByDescending { it.value }.take(2)
            .sortedBy { REASON_PRIORITY.indexOf(it.key).let { i -> if (i < 0) Int.MAX_VALUE else i } }
        for ((key, _) in top) {
            val text = reasonText(key, book, f, p) ?: continue
            return key to text
        }
        // Pozitif katkı yoksa (ya da metni yoksa) en büyük katkı açıklanır; keşif terimi her zaman metinlidir.
        val best = terms.entries.maxBy { it.value }.key
        return best to (reasonText(best, book, f, p) ?: L.t("Keşfetmeye değer", "Worth discovering"))
    }

    private fun reasonText(key: String, book: Book, f: Fit, p: Profile): String? = when (key) {
        T_SERIES -> L.t("Serinin devamı: ${book.series}", "Next in the series: ${book.series}")
        T_CO -> p.coreadSource[book.id]?.let { L.t("$it okuyanlar bunu da okudu", "Readers of $it also read this") }
        T_ICERIK -> p.icerikSource[book.id]?.let { L.t("$it kitabına benziyor", "Similar to $it") }
        T_THEME -> if (f.themes.isNotEmpty()) themeReason(f.themes) else null
        T_AUTHOR -> L.t("${book.author} kitaplarını seviyorsun", "You enjoy ${book.author}'s books")
        T_CAT -> L.t("${book.categoryEnum.label} okumalarına yakın", "Close to your ${book.categoryEnum.label} reads")
        T_PREF -> L.t("Seçtiğin ${book.categoryEnum.label} türünden", "From the ${book.categoryEnum.label} genre you picked")
        T_LENGTH -> if (book.pages != null) L.t("Rahat bitirdiğin uzunlukta: ${book.pages} sayfa", "A length you finish comfortably: ${book.pages} pages") else null
        T_ERA -> L.t("Sevdiğin dönemden bir eser", "From an era you enjoy")
        T_EASY -> L.t("Akıcı ve giriş kolay bir kitap", "An easy, gripping read")
        T_AGE -> L.t("Yaşına uygun bir kitap", "A good fit for your age")
        T_POP -> L.t("Çok okunan bir eser", "A widely read book")
        T_TR -> L.t("Türkiye'de çok okunan bir eser", "Widely read in Türkiye")
        T_JITTER -> L.t("Keşfetmeye değer", "Worth discovering")
        else -> null
    }

    /**
     * "Buna benzer kitaplar" (kitap detayı): ortak temalar, aynı yazar, serinin devamı, eş-okuma ve kategori.
     * Okunmuş/bırakılmış/ilgi çekmemiş kitaplar gösterilmez; her 20 öneride aynı yazardan en çok [authorCap] kitap.
     */
    fun similar(target: Book, books: List<Book>, user: Map<String, UserBook>, limit: Int = 10, ageRange: String? = null): List<Recommendation> {
        IsIzleyici.bildir("benzer-kitaplar")
        val canon = Works.canonical(books)
        val (b, u) = Works.collapse(books, user)
        val t = canon[target.id]?.let { id -> b.firstOrNull { it.id == id } } ?: target
        return similarWorks(t, b, u, limit, ageRange)
    }

    private fun similarWorks(target: Book, books: List<Book>, user: Map<String, UserBook>, limit: Int, ageRange: String?): List<Recommendation> {
        val hidden = setOf(ReadingStatus.READ, ReadingStatus.DROPPED, ReadingStatus.NOT_INTERESTED)
        val targetThemes = target.themeIds
        val co = CoReadingModel.neighbors[target.id].orEmpty().toMap()
        // V14: konu/tema/kitle benzerliği (eş-okuma verisi olmayan kitaplarda da çalışır).
        val ic = if (IcerikModel.weight > 0.0) IcerikModel.komsular[target.id].orEmpty().toMap() else emptyMap()
        val ceza = ZevkGeriBildirimi.kur(books, user)
        val scored = books.asSequence()
            .filter { it.id != target.id && user[it.id]?.statusEnum !in hidden && Ages.suitable(it, ageRange) && !ceza.dislanir(it) }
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
                val icScore = ic[b.id] ?: 0.0
                val score = themeScore * 1.4 + (if (sameAuthor) 1.2 else 0.0) + (if (nextInSeries) 3.0 else 0.0) +
                    coScore * 3.0 + icScore * 2.0 + (if (b.category == target.category) 0.5 else 0.0) + pop(b) * 0.05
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
                    icScore >= 0.3 -> L.t("Konusu benzer", "Similar subject")
                    else -> L.t("Benzer tür", "Similar genre")
                }
                Recommendation(b, score, reason)
            }
            .sortedByDescending { it.score }
            .toList()
        return diversify(scored, limit)
    }

    /**
     * Önerilerde aynı yazardan en çok kaç eser (çeşitlilik). 2 → 3 (KARARLAR #63) → 5 (KARARLAR #67, Ekrem'in
     * kararları): gerçek okurlar bir yazarı ya da seriyi üst üste okuyor.
     */
    @Volatile
    var authorCap: Int = 5

    /** Her 20'lik dilimde aynı türden en çok kaç eser (tek türe çöküşü önler). */
    @Volatile
    var categoryCap: Int = Int.MAX_VALUE

    /** Yazar sınırının uygulandığı dilim uzunluğu (her 20 öneride en çok [authorCap]; KARARLAR #70). */
    const val AUTHOR_WINDOW = 20

    /**
     * Çeşitlilik: sıra [AUTHOR_WINDOW]'lik dilimlerle doldurulur; her dilimde aynı yazardan en çok [authorCap] eser.
     * Dilime sığmayan eser sırasını korur ve sonraki dilime geçer (KARARLAR #70, Ekrem: "Her 20'de 5 olsun").
     */
    private fun diversify(list: List<Recommendation>, limit: Int): List<Recommendation> {
        val result = ArrayList<Recommendation>()
        val remaining = ArrayList(list)
        while (remaining.isNotEmpty() && result.size < limit) {
            val perAuthor = HashMap<String, Int>()
            val perCategory = HashMap<String, Int>()
            val slice = ArrayList<Recommendation>()
            val iter = remaining.iterator()
            while (iter.hasNext() && slice.size < AUTHOR_WINDOW && result.size + slice.size < limit) {
                val r = iter.next()
                val c = perAuthor[r.book.author] ?: 0
                if (c >= authorCap) continue
                val cc = perCategory[r.book.category] ?: 0
                if (cc >= categoryCap) continue
                perAuthor[r.book.author] = c + 1
                perCategory[r.book.category] = cc + 1
                slice += r
                iter.remove()
            }
            if (slice.isEmpty()) break
            result += slice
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
        val kidsWanted = Category.COCUK.id in preferred || Ages.isMinor(ageRange)
        val p = if (user.isEmpty()) null else Taste.build(books, user)
        return books.filter { Ages.suitable(it, ageRange) }.filter { it.easyEntry && user[it.id]?.statusEnum.let { s -> s == null || s == ReadingStatus.NOT_READ || s == ReadingStatus.UNSURE } }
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
        IsIzleyici.bildir("kesfet-destesi")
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
    fun archiveDeck(
        books: List<Book>,
        user: Map<String, UserBook>,
        seed: Long,
        ageRange: String? = null,
        preferred: Set<String> = emptySet(),
        quickScan: Boolean = false,
    ): List<Book> {
        IsIzleyici.bildir("arsiv-destesi")
        return ReadPredictor.rank(books, user, seed, ageRange, preferred, quickScan)
    }
}
