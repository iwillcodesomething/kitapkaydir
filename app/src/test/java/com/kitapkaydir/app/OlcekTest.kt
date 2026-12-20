package com.kitapkaydir.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.domain.Insights
import com.kitapkaydir.app.domain.ReadPredictor
import com.kitapkaydir.app.domain.Recommender
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/**
 * V9 ölçek testi: 5000 eser (gerçek katalog + kopyalar), 3000 kaydırma yanıtı, 500 oturum, 1000 alıntılık okur.
 * Keşfet destesi < 150 ms, "okumuş olabileceklerin" sıralaması (ReadPredictor) < 50 ms, içgörüler (V7) ortanca.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OlcekTest {

    private fun median(n: Int, f: () -> Unit): Double {
        repeat(3) { f() }
        return (0 until n).map { val t = System.nanoTime(); f(); (System.nanoTime() - t) / 1e6 }.sorted()[n / 2]
    }

    @Test
    fun `5000 eser ve 3000 kaydirmada siralama hizli`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val catalog = requireNotNull(CatalogInstaller.readAsset(app)).books
        val books = catalog + (0 until 5000 - catalog.size).map { i -> val b = catalog[i % catalog.size]; b.copy(id = "s$i", title = b.title + " $i", popularity = 0) }
        val rnd = kotlin.random.Random(9)
        val statuses = listOf(ReadingStatus.READ, ReadingStatus.NOT_READ, ReadingStatus.NOT_INTERESTED, ReadingStatus.WANT, ReadingStatus.UNSURE)
        val user = books.shuffled(rnd).take(3000).associate {
            it.id to UserBook(it.id, statuses[rnd.nextInt(statuses.size)].name, if (rnd.nextInt(4) == 0) 1 + rnd.nextInt(5) else null, null, null, null, 1L)
        }
        val deck = median(7) { Recommender.discoverDeck(books, user, null, false, 7L) }
        val recs = median(7) { Recommender.recommend(books, user, false, 7L, limit = 100) }
        val archive = median(7) { ReadPredictor.rank(books, user, 7L) }
        val quick = median(7) { ReadPredictor.rank(books, user, 7L, quickScan = true) }
        // V7 içgörüleri aynı ölçekte: 3000 okuma + 500 oturum.
        val zone = ZoneId.systemDefault()
        val info = books.associate { it.id to Insights.BookInfo(it.id, it.title, it.author, it.category, it.pages) }
        val periods = user.keys.take(3000).mapIndexed { i, id -> Insights.Period(id, 1_600_000_000_000L + i * 40_000_000L, 1_600_000_000_000L + i * 40_000_000L + 400_000_000L) }
        val sessions = (0 until 500).map { Insights.Session(1_700_000_000_000L + it * 80_000_000L, 20, 10) }
        val insights = median(7) {
            Insights.years(periods, sessions, zone).forEach { y -> Insights.year(y, periods, sessions, info, zone) }
            Insights.calendar(sessions, LocalDate.now(zone), zone)
        }
        val line = "Ölçek (5000 eser, 3000 yanıt): Keşfet destesi ortanca %.0f ms (hedef < 150), öneriler %.0f ms, okumuş olabileceklerin %.0f ms (hedef < 50), altılı tarama %.0f ms, içgörüler %.0f ms".format(deck, recs, archive, quick, insights)
        File("build/outputs/screenshots").mkdirs()
        File("build/outputs/screenshots/olcek-raporu.md").writeText("- $line\n")
        println(line)
        assertTrue(line, deck < 150.0)
        assertTrue(line, archive < 50.0)
    }
}
