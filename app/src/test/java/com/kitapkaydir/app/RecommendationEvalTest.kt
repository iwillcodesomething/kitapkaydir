package com.kitapkaydir.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.data.themeIds
import com.kitapkaydir.app.domain.Ages
import com.kitapkaydir.app.domain.Recommender
import com.kitapkaydir.app.domain.SchoolClassics
import com.kitapkaydir.app.ui.L
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.math.pow
import kotlin.random.Random

/**
 * V2 öneri değerlendirmesi (Önerilenler):
 *  - Ölçüt 6 (hit@20): her persona için 10 okur; okuduklarının %20'si (20 kitap) gizlenir, kalan 80 kitap okundu
 *    kaydedilir; Önerilenler'in ilk 20'sinde gizlenenlerden en az biri varsa isabet. Hedef: her persona ≥ %60.
 *  - Ölçüt 8 (açıklama doğruluğu): gösterilen nedenin terimi, skorun en büyük iki katkısından biri olmalı ve
 *    terimlerin toplamı skora eşit olmalı. Hedef: %100.
 *  - Yaş uygunluğu ve "ilgimi çekmedi" soğuması için davranış denetimleri.
 * Rapor: oneri-raporu.md.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RecommendationEvalTest {

    private lateinit var books: List<Book>

    /** Gerçekçi okur (UserWalkthroughTest ile aynı kural). */
    private fun realistic(rng: Random): Set<String> {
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

    private class Eval(var hits: Int = 0, var n: Int = 0, val ranks: MutableList<Int> = mutableListOf(),
                       var explained: Int = 0, var recs: Int = 0)

    private fun evaluate(read: Set<String>, ageRange: String?, rng: Random, e: Eval) {
        val ids = read.toList().shuffled(rng)
        val hidden = ids.take(20).toSet()
        val user = ids.drop(20).associateWith { UserBook(bookId = it, status = ReadingStatus.READ.name, rating = 4, updatedAt = 0) }
        val all = Recommender.recommend(books, user, earlyHabit = false, seed = 5, limit = Int.MAX_VALUE, ageRange = ageRange)
        val top = all.take(20)
        e.n++
        if (top.any { it.book.id in hidden }) e.hits++
        val first = all.indexOfFirst { it.book.id in hidden }
        if (first >= 0) e.ranks += first + 1
        for (r in top) {
            e.recs++
            val top2 = r.terms.entries.sortedByDescending { it.value }.take(2).map { it.key }
            if (r.reasonTerm in top2 && r.reason.isNotBlank() && kotlin.math.abs(r.terms.values.sum() - r.score) < 1e-9) e.explained++
            assertTrue("Yaşa uygun olmayan öneri: ${r.book.title} ($ageRange)", Ages.suitable(r.book, ageRange))
        }
    }

    @Test
    fun `onerilenler hit20 ve aciklama dogrulugu`() {
        L.override = "tr"
        books = CatalogInstaller.readAsset(ApplicationProvider.getApplicationContext<Application>())!!.books
        val report = StringBuilder("# Önerilenler değerlendirmesi (V2)\n\n")
        report.appendLine("Her persona için 10 okur; okunanların %20'si (20 kitap) gizlenir, kalan 80 kitap okundu (4★) kaydedilir.\n")
        report.appendLine("| Okur | hit@20 | Gizlenenin ilk görüldüğü ortalama sıra | Açıklama doğruluğu |")
        report.appendLine("|---|---:|---:|---:|")
        val results = LinkedHashMap<String, Eval>()
        results["gercekci"] = Eval().also { e -> for (i in 0 until 10) evaluate(realistic(Random(4242 + i)), null, Random(77 + i), e) }
        for (p in Personas.ALL) {
            results[p.id] = Eval().also { e -> for (i in 0 until 10) evaluate(Personas.read(p, books, i), p.ageRange, Random(77 + i), e) }
        }
        for ((name, e) in results) {
            report.appendLine("| $name | **${e.hits}/${e.n}** (%${e.hits * 100 / e.n}) | ${"%.1f".format(e.ranks.average())} | ${e.explained}/${e.recs} |")
        }
        val totalRecs = results.values.sumOf { it.recs }
        val totalExplained = results.values.sumOf { it.explained }
        report.appendLine("\nAçıklama doğruluğu (V2 ölçüt 8): **$totalExplained/$totalRecs** — gösterilen neden skorun ilk 2 katkısından biri.")
        // Örnek açıklamalar
        report.appendLine("\n## Örnek öneriler (cocuk_11, okur 0)\n")
        val ids = Personas.read(Personas.COCUK_11, books).toList()
        val user = ids.associateWith { UserBook(bookId = it, status = ReadingStatus.READ.name, rating = 4, updatedAt = 0) }
        Recommender.recommend(books, user, earlyHabit = false, seed = 5, ageRange = "7–12").take(10).forEachIndexed { i, r ->
            val top2 = r.terms.entries.sortedByDescending { it.value }.take(2).joinToString { "${it.key}=${"%.2f".format(it.value)}" }
            report.appendLine("${i + 1}. ${r.book.title} — _${r.reason}_ (terim: ${r.reasonTerm}; ilk iki katkı: $top2)")
        }
        File("build/outputs/screenshots/oneri-raporu.md").apply { parentFile?.mkdirs() }.writeText(report.toString())
        println(report)
        for ((name, e) in results) assertTrue("V2 ölçüt 6: $name hit@20 ≥ %60 (${e.hits}/${e.n})", e.hits * 100 >= 60 * e.n)
        assertEquals("V2 ölçüt 8: açıklama doğruluğu %100", totalRecs, totalExplained)
    }

    @Test
    fun `yas uygunlugu ve ilgimi cekmedi sogumasi`() {
        L.override = "tr"
        books = CatalogInstaller.readAsset(ApplicationProvider.getApplicationContext<Application>())!!.books
        // 7–12: yetişkin kitlesi ya da yetişkin içerik işaretli kitap hiç önerilmez; minAge üst sınırı aşamaz.
        val recs = Recommender.recommend(books, emptyMap(), earlyHabit = false, seed = 1, limit = 200, ageRange = "7–12")
        assertTrue(recs.none { it.book.audience == "yetiskin" || it.book.adult })
        val withMin = books.first().copy(id = "test-min", minAge = 16, audience = null, adult = false)
        assertTrue(!Ages.suitable(withMin, "7–12") && !Ages.suitable(withMin, "13–17") && Ages.suitable(withMin, "18–24"))

        // Aynı temada son 7 günde 3 "ilgimi çekmedi": o tema 7 gün soğur (öneride -3 katkı).
        val now = 1_800_000_000_000L
        val theme = books.flatMap { it.themeIds.take(2) }.groupingBy { it }.eachCount().maxBy { it.value }.key
        val rejected = books.filter { it.themeIds.take(2).contains(theme) }.take(3)
        val fresh = rejected.associate { it.id to UserBook(bookId = it.id, status = ReadingStatus.NOT_INTERESTED.name, updatedAt = now - 86_400_000L) }
        assertTrue(theme in Recommender.cooledThemes(books, fresh, now))
        val cooled = Recommender.recommend(books, fresh, earlyHabit = false, seed = 1, limit = Int.MAX_VALUE, now = now)
            .first { it.book.themeIds.take(2).contains(theme) }
        assertEquals(-3.0, cooled.terms.getValue(Recommender.T_COOL), 1e-9)
        // 8 gün sonra soğuma biter.
        assertTrue(theme !in Recommender.cooledThemes(books, fresh, now + 8 * 86_400_000L))
        // Azalan ağırlık: aynı yazara ikinci ret, birinciden daha az ek ceza getirir.
        val author = books.groupBy { it.author }.filter { g -> g.value.size >= 4 && g.value.map { it.category }.distinct().size == 1 }.keys.first()
        val ab = books.filter { it.author == author }
        fun niPenalty(n: Int): Double {
            val u = ab.take(n).associate { it.id to UserBook(bookId = it.id, status = ReadingStatus.NOT_INTERESTED.name, updatedAt = 0) }
            // Ceza yazara ve kategoriye bağlıdır: yazarın reddedilmemiş herhangi bir kitabında ölçülür
            // (Önerilenler'de aynı yazardan en fazla 2 kitap kalır).
            return Recommender.recommend(books, u, earlyHabit = false, seed = 1, limit = Int.MAX_VALUE, now = now)
                .first { it.book.author == author && it.book.id !in u.keys }.terms.getValue(Recommender.T_NI)
        }
        val p1 = niPenalty(1); val p2 = niPenalty(2); val p3 = niPenalty(3)
        assertTrue("ret cezası artmalı ama azalarak: $p1 $p2 $p3", p1 < 0 && p2 < p1 && p3 < p2 && (p1 - p2) > (p2 - p3))
    }
}
