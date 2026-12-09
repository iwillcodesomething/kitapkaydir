package com.kitapkaydir.app

import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.themeIds
import com.kitapkaydir.app.domain.CanonLists
import com.kitapkaydir.app.domain.SchoolClassics
import kotlin.math.pow
import kotlin.random.Random

/**
 * V2 personaları: `docs/yol-haritasi/personalar.md` kurallarının birebir uygulaması. SABİT — motor ayarı
 * sırasında değiştirilmez. Yalnızca kataloğun açık alanlarını kullanır.
 */
object Personas {

    data class Persona(val id: String, val seed: Int, val ageRange: String?)

    val COCUK_11 = Persona("cocuk_11", 1101, "7–12")
    val GENC_16 = Persona("genc_16", 1601, "13–17")
    val YETISKIN_35 = Persona("yetiskin_35", 3501, "35–44")
    val ALL = listOf(COCUK_11, GENC_16, YETISKIN_35)

    // V3.5 personaları (personalar.md "V3.5 personaları"; motor ayarından önce donduruldu).
    val KANON_OKURU = Persona("kanon_okuru", 3551, "35–44")
    val KUYRUK_OKURU = Persona("kuyruk_okuru", 3552, "25–34")
    val TURSEVER = Persona("tursever", 3553, "25–34")
    val V35 = listOf(KANON_OKURU, KUYRUK_OKURU, TURSEVER)

    private const val SIZE = 100

    private fun pop(b: Book) = (b.popularity + 2.0).pow(1.5)

    private class Draw(val books: List<Book>, val rng: Random) {
        val read = LinkedHashSet<String>()
        private val bySeries = books.filter { it.series != null }.groupBy { it.series!! }
        private val byAuthor = books.groupBy { it.author }

        /** Ağırlıklı, yerine koymadan; ardından seri ve yazar genişlemesi (izinli havuz içinde). */
        fun run(pool: List<Book>, weight: (Book) -> Double, allowed: (Book) -> Boolean, stop: () -> Boolean) {
            val cand = pool.filter { it.id !in read }.toMutableList()
            val w = cand.map(weight).toMutableList()
            while (!stop() && cand.isNotEmpty() && read.size < SIZE) {
                var r = rng.nextDouble() * w.sum()
                var k = cand.lastIndex
                for (i in cand.indices) {
                    r -= w[i]
                    if (r <= 0) { k = i; break }
                }
                val b = cand.removeAt(k)
                w.removeAt(k)
                if (b.id in read) continue
                read += b.id
                val s = b.series
                if (s != null && rng.nextDouble() < 0.85) {
                    bySeries[s].orEmpty().sortedBy { it.seriesIndex ?: 0 }.forEach {
                        if (read.size < SIZE && !stop() && allowed(it) && rng.nextDouble() < 0.8) read += it.id
                    }
                }
                if (rng.nextDouble() < 0.35) {
                    byAuthor[b.author].orEmpty().forEach {
                        if (read.size < SIZE && !stop() && allowed(it) && rng.nextDouble() < 0.5) read += it.id
                    }
                }
                // Genişlemeyle okunanlar adaylardan düşülür.
                var i = 0
                while (i < cand.size) {
                    if (cand[i].id in read) { cand.removeAt(i); w.removeAt(i) } else i++
                }
            }
        }
    }

    private fun themesOf(pool: List<Book>) = pool.flatMap { it.themeIds }.distinct().sorted()
    private fun themeHit(b: Book, liked: Collection<String>) = b.themeIds.take(3).any { it in liked }

    fun read(p: Persona, books: List<Book>, seedOffset: Int = 0): Set<String> {
        val rng = Random(p.seed + seedOffset)
        return when (p.id) {
            "cocuk_11" -> cocuk(books, rng)
            "genc_16" -> genc(books, rng)
            "yetiskin_35" -> yetiskin(books, rng)
            "kanon_okuru" -> kanon(books, rng)
            "kuyruk_okuru" -> kuyruk(books, rng)
            "tursever" -> tursever(books, rng)
            else -> error(p.id)
        }
    }

    private fun cocuk(books: List<Book>, rng: Random): Set<String> {
        val d = Draw(books, rng)
        val c = books.filter { it.audience == "cocuk" }
        val cIds = c.map { it.id }.toHashSet()
        val g = books.filter { it.audience == "genc" || (it.audience == null && (it.category == "cocuk" || it.category == "fantastik")) }
        val gIds = g.map { it.id }.toHashSet()
        val liked = themesOf(c).shuffled(rng).take(2)
        d.run(c, { b -> pop(b) * (if (themeHit(b, liked)) 3.0 else 1.0) }, { it.id in cIds }) { d.read.count { it in cIds } >= 72 }
        val cg = c + g
        d.run(cg, { b -> pop(b) * (if (b.id in gIds) 2.0 else 1.0) * (if (themeHit(b, liked)) 2.0 else 1.0) },
            { it.id in cIds || it.id in gIds }) { false }
        return d.read
    }

    private fun genc(books: List<Book>, rng: Random): Set<String> {
        val d = Draw(books, rng)
        books.filter { SchoolClassics.contains(it) }.shuffled(rng).take(15 + rng.nextInt(11)).forEach { d.read += it.id }
        val cats = listOf("bilimkurgu", "fantastik", "polisiye", "roman", "turk").shuffled(rng).take(2)
        val liked = themesOf(books).shuffled(rng).take(2)
        val nonFiction = setOf("felsefe", "bilim", "tarih", "gelisim")
        d.run(books, { b ->
            pop(b) * (when (b.audience) { "genc" -> 8.0; "cocuk" -> 3.0; else -> 1.0 }) *
                (if (b.category in nonFiction) 0.3 else 1.0) * (if (b.category in cats) 3.0 else 1.0) *
                (if (themeHit(b, liked)) 2.0 else 1.0)
        }, { true }) { false }
        return d.read
    }

    private fun yetiskin(books: List<Book>, rng: Random): Set<String> {
        val d = Draw(books, rng)
        books.filter { SchoolClassics.contains(it) }.shuffled(rng).take(5 + rng.nextInt(9)).forEach { d.read += it.id }
        val fiction = listOf("bilimkurgu", "fantastik", "klasik", "polisiye", "roman", "turk").shuffled(rng).take(2)
        val nf = listOf("bilim", "felsefe", "gelisim", "tarih").shuffled(rng).take(if (rng.nextBoolean()) 2 else 1)
        val cats = (fiction + nf).toSet()
        val liked = themesOf(books).shuffled(rng).take(3)
        d.run(books, { b ->
            pop(b) * (if (b.category in cats) 5.0 else 1.0) * (if (themeHit(b, liked)) 2.0 else 1.0) *
                (if (b.audience == "cocuk") 0.2 else 1.0)
        }, { true }) { false }
        return d.read
    }

    /** Kanon listesi üyesi: kaynaklı listelerden en az birinde (projenin kendi kıyas listesi sayılmaz). */
    fun canonCount(b: Book): Int = CanonLists.of(b.id).count { it.kind != "kiyas" }

    /** Okul listesi kökenli: okul klasikleri ya da MEB listesi. */
    fun schoolOrigin(b: Book): Boolean = SchoolClassics.contains(b) || CanonLists.isSchoolList(b.id)

    /** Popülerliğin alt yarısı: popülerlik (eşitlikte kimlik) sırasıyla kataloğun alt %50'si. */
    fun lowerHalf(books: List<Book>): Set<String> =
        books.sortedWith(compareBy<Book>({ it.popularity }, { it.id })).take(books.size / 2).map { it.id }.toHashSet()

    private fun kanon(books: List<Book>, rng: Random): Set<String> {
        val d = Draw(books, rng)
        val l = books.filter { canonCount(it) > 0 && it.audience != "cocuk" }
        val lIds = l.map { it.id }.toHashSet()
        d.run(l, { b -> pop(b) * (1.0 + minOf(3, canonCount(b))) }, { it.id in lIds }) { d.read.count { it in lIds } >= 75 }
        d.run(books, { b -> pop(b) * (if (b.audience == "cocuk") 0.2 else 1.0) }, { true }) { false }
        return d.read
    }

    private fun kuyruk(books: List<Book>, rng: Random): Set<String> {
        val d = Draw(books, rng)
        val low = lowerHalf(books)
        val cats = listOf("bilim", "felsefe", "fantastik", "klasik", "polisiye", "roman", "tarih", "turk").shuffled(rng).take(2)
        val liked = themesOf(books).shuffled(rng).take(3)
        val pool = books.filter { it.id in low && it.audience != "cocuk" }
        val pIds = pool.map { it.id }.toHashSet()
        d.run(pool, { b -> (b.popularity + 2.0).pow(0.5) * (if (b.category in cats) 5.0 else 1.0) * (if (themeHit(b, liked)) 2.0 else 1.0) },
            { it.id in pIds }) { d.read.count { it in low } >= 55 }
        d.run(books, { b -> pop(b) * (if (b.category in cats) 5.0 else 1.0) * (if (b.audience == "cocuk") 0.2 else 1.0) }, { true }) { false }
        return d.read
    }

    private fun tursever(books: List<Book>, rng: Random): Set<String> {
        val d = Draw(books, rng)
        books.filter { SchoolClassics.contains(it) }.shuffled(rng).take(3 + rng.nextInt(6)).forEach { d.read += it.id }
        val genre = listOf("bilimkurgu", "fantastik").shuffled(rng).first()
        val liked = themesOf(books.filter { it.category == genre }).shuffled(rng).take(2)
        val g = books.filter { it.category == genre && it.audience != "cocuk" && !schoolOrigin(it) }
        val gIds = g.map { it.id }.toHashSet()
        // Tür içinde geniş popülerlik yayılımı: ağırlık (pop + 2)^0,5.
        d.run(g, { b -> (b.popularity + 2.0).pow(0.5) * (if (themeHit(b, liked)) 2.0 else 1.0) }, { it.id in gIds }) {
            d.read.count { it in gIds } >= 65
        }
        d.run(books, { b -> pop(b) * (if (b.audience == "cocuk") 0.2 else 1.0) }, { !schoolOrigin(it) }) { false }
        return d.read
    }

    /** Kullanıcı denemesindeki gerçekçi okur (V1'den beri aynı kurallar; tohum 4242). */
    fun realistic(books: List<Book>, rng: Random): Set<String> {
        val read = LinkedHashSet<String>()
        val cats = books.map { it.category }.distinct().sorted().shuffled(rng).take(if (rng.nextBoolean()) 2 else 3)
        val themes = books.flatMap { it.themeIds }.distinct().sorted().shuffled(rng).take(3)
        books.filter { SchoolClassics.contains(it) }.shuffled(rng).take(8 + rng.nextInt(11)).forEach { read += it.id }
        val pool = books.filter { it.id !in read }.toMutableList()
        val w = pool.map { b ->
            var x = (b.popularity + 2.0).pow(1.6)
            if (b.category in cats) x *= 6
            if (b.themeIds.take(3).any { it in themes }) x *= 3
            x
        }.toMutableList()
        val bySeries = books.filter { it.series != null }.groupBy { it.series!! }
        val byAuthor = books.groupBy { it.author }
        while (read.size < 100) {
            var r = rng.nextDouble() * w.sum()
            var k = 0
            while (k < pool.size - 1 && r > w[k]) { r -= w[k]; k++ }
            val b = pool.removeAt(k); w.removeAt(k)
            read += b.id
            b.series?.let { s -> if (rng.nextDouble() < 0.85) bySeries[s].orEmpty().sortedBy { it.seriesIndex ?: 0 }.forEach { if (read.size < 100 && rng.nextDouble() < 0.8) read += it.id } }
            if (rng.nextDouble() < 0.35) byAuthor[b.author].orEmpty().forEach { if (read.size < 100 && rng.nextDouble() < 0.5) read += it.id }
        }
        return read
    }

    /** Yetişkin kart tanımı (V2 ölçüt 7). */
    fun isAdultCard(b: Book): Boolean = b.audience == "yetiskin" || (b.minAge ?: 0) >= 16 || b.adult
}
