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
 * Keşfet destesi < 150 ms (kapı), "okumuş olabileceklerin" sıralaması (ReadPredictor) hedefi < 50 ms, içgörüler (V7) ortanca.
 * ReadPredictor süresi KARARLAR #76 gereği yalnızca raporlanır: GitHub sunucularında aynı kod 37–83 ms arasında
 * ölçüldüğü için kapı olarak kararsızdı. Hedef aşılırsa rapor satırı bunu açıkça yazar; sınır değiştirilmedi.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OlcekTest {

    // java.lang.management Android derleme yolunda yok; testler masaüstü JVM'de koştuğu için yansımayla alınır.
    private val bean: Any = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)!!
    private val cpuTime = Class.forName("java.lang.management.ThreadMXBean").getMethod("getCurrentThreadCpuTime")
    private fun cpuNanos(): Long = cpuTime.invoke(bean) as Long

    /**
     * İş parçacığının işlemci süresi (ms) ortancası. CI'da testler paralel koştuğu için duvar saati çekirdek paylaşımına
     * göre 2 kat oynuyor; işlemci süresi hesabın gerçek maliyetini ölçer. Duvar saati de raporlanır.
     */
    private val wall = HashMap<String, Double>()
    private fun median(name: String, n: Int = 9, f: () -> Unit): Double {
        repeat(5) { f() }
        val cpu = ArrayList<Double>()
        val w = ArrayList<Double>()
        repeat(n) {
            val c0 = cpuNanos()
            val t0 = System.nanoTime()
            f()
            w += (System.nanoTime() - t0) / 1e6
            cpu += (cpuNanos() - c0) / 1e6
        }
        wall[name] = w.sorted()[n / 2]
        return cpu.sorted()[n / 2]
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
        val deck = median("deck") { Recommender.discoverDeck(books, user, null, false, 7L) }
        val recs = median("recs") { Recommender.recommend(books, user, false, 7L, limit = 100) }
        val archive = median("archive") { ReadPredictor.rank(books, user, 7L) }
        val quick = median("quick") { ReadPredictor.rank(books, user, 7L, quickScan = true) }
        // V7 içgörüleri aynı ölçekte: 3000 okuma + 500 oturum.
        val zone = ZoneId.systemDefault()
        val info = books.associate { it.id to Insights.BookInfo(it.id, it.title, it.author, it.category, it.pages) }
        val periods = user.keys.take(3000).mapIndexed { i, id -> Insights.Period(id, 1_600_000_000_000L + i * 40_000_000L, 1_600_000_000_000L + i * 40_000_000L + 400_000_000L) }
        val sessions = (0 until 500).map { Insights.Session(1_700_000_000_000L + it * 80_000_000L, 20, 10) }
        val insights = median("insights") {
            Insights.years(periods, sessions, zone).forEach { y -> Insights.year(y, periods, sessions, info, zone) }
            Insights.calendar(sessions, LocalDate.now(zone), zone)
        }
        val line = ("Ölçek (5000 eser, 3000 yanıt; işlemci süresi ortancası, parantezde duvar saati): Keşfet destesi %.0f ms (%.0f; hedef < 150), " +
            "öneriler %.0f ms (%.0f), okumuş olabileceklerin %.0f ms (%.0f; hedef < 50), altılı tarama %.0f ms (%.0f), içgörüler %.0f ms (%.0f)").format(
            deck, wall["deck"], recs, wall["recs"], archive, wall["archive"], quick, wall["quick"], insights, wall["insights"],
        )
        val archiveNote = if (archive < 50.0) "okumuş olabileceklerin hedefi tuttu (< 50 ms)"
        else "UYARI: okumuş olabileceklerin %.0f ms, hedef < 50 ms aşıldı (yalnızca rapor, KARARLAR #76)".format(archive)
        File("build/outputs/screenshots").mkdirs()
        File("build/outputs/screenshots/olcek-raporu.md").writeText("- $line\n- $archiveNote\n")
        println(line)
        println(archiveNote)
        assertTrue(line, deck < 150.0)
    }
}
