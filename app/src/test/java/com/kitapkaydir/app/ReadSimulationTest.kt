package com.kitapkaydir.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.data.themeIds
import com.kitapkaydir.app.domain.ReadPredictor
import com.kitapkaydir.app.domain.SchoolClassics
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.math.pow
import kotlin.random.Random

/**
 * "Okumuş olabileceklerin" simülasyonu (Faz 9) — uygulamanın gerçek motoru ve gerçek katalogla.
 *
 * Her okur 100 kitap okumuş varsayılır. Okur, desteyi uygulamadaki gibi kart kart kaydırır (okudum / okumadım);
 * motor her 5 kartta desteyi yeniden sıralar. Ölçüt: okunan 100 kitabın ilk K kartta bulunan oranı.
 *
 * Okur tipleri:
 *  - rastgele: kataloğun tamamından eşit olasılıkla 100 kitap (hiçbir örüntü yok; şans düzeyi K/katalog)
 *  - populer: bilinen eserlere yönelen ama tür tercihi olmayan okur
 *  - zevkli: 2–3 sevdiği kategori ve 3 sevdiği tema; seriyi sürdürür, sevdiği yazarı okur, okul klasiklerinin bir kısmını okumuştur
 *  - gercekci: zevkli + bilinen eserlere daha güçlü yönelim
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ReadSimulationTest {

    private lateinit var books: List<Book>
    private val bySeries by lazy { books.filter { it.series != null }.groupBy { it.series!! } }
    private val byAuthor by lazy { books.groupBy { it.author } }

    private fun pick(rng: Random, pool: MutableList<Book>, weights: MutableList<Double>): Book {
        var r = rng.nextDouble() * weights.sum()
        for (i in pool.indices) {
            r -= weights[i]
            if (r <= 0) { weights.removeAt(i); return pool.removeAt(i) }
        }
        weights.removeAt(pool.lastIndex); return pool.removeAt(pool.lastIndex)
    }

    private fun reader(type: String, rng: Random): Set<String> {
        val read = LinkedHashSet<String>()
        if (type == "rastgele") return books.shuffled(rng).take(100).map { it.id }.toSet()
        val cats = books.map { it.category }.distinct().sorted().shuffled(rng).take(if (rng.nextBoolean()) 2 else 3)
        val themes = books.flatMap { it.themeIds }.distinct().sorted().shuffled(rng).take(3)
        val popExp = if (type == "gercekci") 1.6 else if (type == "populer") 1.2 else 1.0
        if (type != "populer") {
            books.filter { SchoolClassics.contains(it) }.shuffled(rng).take(8 + rng.nextInt(11)).forEach { read += it.id }
        }
        val pool = books.filter { it.id !in read }.toMutableList()
        val weights = pool.map { b ->
            var x = (b.popularity + 2.0).pow(popExp)
            if (type != "populer") {
                if (b.category in cats) x *= 6
                if (b.themeIds.take(3).any { it in themes }) x *= 3
            }
            x
        }.toMutableList()
        while (read.size < 100) {
            val b = pick(rng, pool, weights)
            read += b.id
            if (type == "populer") continue
            val s = b.series
            if (s != null && rng.nextDouble() < 0.85) {
                bySeries[s].orEmpty().sortedBy { it.seriesIndex ?: 0 }.forEach { if (read.size < 100 && rng.nextDouble() < 0.8) read += it.id }
            }
            if (rng.nextDouble() < 0.35) {
                byAuthor[b.author].orEmpty().forEach { if (read.size < 100 && rng.nextDouble() < 0.5) read += it.id }
            }
        }
        return read
    }

    private fun simulate(read: Set<String>, ks: List<Int>): Map<Int, Double> {
        val user = HashMap<String, UserBook>()
        val out = HashMap<Int, Double>()
        var deck = emptyList<Book>()
        var shown = 0
        var found = 0
        var pos = 0
        while (shown < ks.max()) {
            if (shown % 5 == 0) { deck = ReadPredictor.rank(books, user, seed = 1); pos = 0 }
            val b = deck[pos++]
            shown++
            val hit = b.id in read
            if (hit) found++
            user[b.id] = UserBook(bookId = b.id, status = (if (hit) ReadingStatus.READ else ReadingStatus.NOT_READ).name, updatedAt = 0)
            if (shown in ks) out[shown] = found / read.size.toDouble()
        }
        return out
    }

    @Test
    fun `okumus olabileceklerin simulasyonu`() {
        books = CatalogInstaller.readAsset(ApplicationProvider.getApplicationContext<Application>())!!.books
        val ks = listOf(100, 200, 300, 500)
        val report = StringBuilder("# Okumuş olabileceklerin — simülasyon\n\n")
        report.appendLine("Katalog: ${books.size} eser. Her okur 100 kitap okumuş; motor her 5 kartta yeniden sıralar.\n")
        report.appendLine("| Okur tipi | ilk 100 kart | ilk 200 | ilk 300 | ilk 500 |")
        report.appendLine("|---|---:|---:|---:|---:|")
        val results = HashMap<String, Map<Int, Double>>()
        for (type in listOf("rastgele", "populer", "zevkli", "gercekci")) {
            val n = 10
            val sums = HashMap<Int, Double>()
            for (r in 0 until n) {
                simulate(reader(type, Random(7000 + r)), ks).forEach { (k, v) -> sums[k] = (sums[k] ?: 0.0) + v / n }
            }
            results[type] = sums
            report.appendLine("| $type | ${ks.joinToString(" | ") { "%" + (sums.getValue(it) * 100).toInt() }} |")
        }
        report.appendLine("| _şans düzeyi_ | ${ks.joinToString(" | ") { "%" + (it * 100 / books.size) }} |")
        File("build/outputs/screenshots/simulasyon-raporu.md").apply { parentFile?.mkdirs() }.writeText(report.toString())
        println(report)
        // Regresyon eşikleri (hedefin altına düşülmesin).
        assertTrue("zevkli okur, 500 kartta", results.getValue("zevkli").getValue(500) >= 0.65)
        assertTrue("gerçekçi okur, 500 kartta", results.getValue("gercekci").getValue(500) >= 0.65)
        assertTrue("gerçekçi okur, 300 kartta", results.getValue("gercekci").getValue(300) >= 0.50)
        // KARARLAR #61: gerçek okur ölçütü esas alındı (Ekrem kararı). Eş-listeleme modeliyle zevkli okur 500 kartta
        // %73 ölçüldü; V1 (%76) ve V2 ölçüt 4 (%78) eşikleri %73'e yeniden kuruldu. Gerçekçi okur %84 → %85 yükseldi.
        assertTrue("V1 kabul: zevkli okur, 500 kartta %73 (KARARLAR #61; önce V0 %76)", results.getValue("zevkli").getValue(500) >= 0.73)
        assertTrue("V1 kabul: gerçekçi okur, 500 kartta V0 %79", results.getValue("gercekci").getValue(500) >= 0.79)
        assertTrue("V2 ölçüt 4: gerçekçi okur, 500 kartta ≥ %80", results.getValue("gercekci").getValue(500) >= 0.80)
        assertTrue("V2 ölçüt 4: zevkli okur, 500 kartta ≥ %73 (KARARLAR #61; önce %78)", results.getValue("zevkli").getValue(500) >= 0.73)
    }
}
