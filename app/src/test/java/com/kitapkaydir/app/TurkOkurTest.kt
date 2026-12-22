package com.kitapkaydir.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.domain.Recommender
import com.kitapkaydir.app.domain.Search
import com.kitapkaydir.app.domain.TurkTanin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Türk okur ölçütü (KARARLAR #79): soğuk başlangıçta öneri ve Keşfet destesinin Türk okurca tanınır olması.
 * Tanınır = Türkçe Vikipedi maddesi ayda ≥ 100 görüntülenen eser; "adını duymadım" = Türkçe maddesi ayda < 5 ve
 * Vikipedi dil sayısı < 10. Senaryo herkese açıktır: ilk açılışta 3 sevilen kitap (Harry Potter ve Felsefe Taşı,
 * Sefiller, Bin Dokuz Yüz Seksen Dört). Eski motor (21 Aralık 2026, 0.19.0): öneri 0,72, Keşfet 1–100 0,69,
 * Keşfet 101–300 0,48. Yeni motor (KARARLAR #81): 0,96 / 0,94 / 0,79.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TurkOkurTest {

    private fun tanınır(l: List<Book>) = l.count { (TurkTanin.monthly[it.id] ?: 0) >= 100 }.toDouble() / l.size
    private fun duymadım(l: List<Book>) = l.count { (TurkTanin.monthly[it.id] ?: 0) < 5 && it.popularity < 10 }.toDouble() / l.size

    @Test
    fun `soguk baslangicta oneriler Turk okurca taninir`() {
        val books = CatalogInstaller.readAsset(ApplicationProvider.getApplicationContext<Application>())!!.books
        assertTrue("turk_tanin.json.gz yüklenmeli", TurkTanin.monthly.size >= 1500)
        val fav = listOf("Q43361", "Q180736", "Q208460").associateWith { UserBook(it, "READ", 5, updatedAt = 0L) }
        val oneri = Recommender.recommend(books, fav, earlyHabit = false, seed = 7L, limit = 100).map { it.book }
        val kesfet = Recommender.discoverDeck(books, fav, null, false, 7L).map { it.book }
        val satir = "öneri@100 tanınır %.2f duymadım %.2f · Keşfet 1–100 tanınır %.2f · Keşfet 101–300 tanınır %.2f duymadım %.2f".format(
            tanınır(oneri), duymadım(oneri), tanınır(kesfet.take(100)), tanınır(kesfet.drop(100).take(200)), duymadım(kesfet.drop(100).take(200)))
        File("build/outputs/screenshots").mkdirs()
        File("build/outputs/screenshots/turk-okur-raporu.md").writeText("# Türk okur ölçütü\n\n$satir\n")
        println(satir)
        assertTrue("Öneri@100 tanınır ≥ 0,93: $satir", tanınır(oneri) >= 0.93)
        assertTrue("Keşfet 1–100 tanınır ≥ 0,92: $satir", tanınır(kesfet.take(100)) >= 0.92)
        assertTrue("Keşfet 101–300 tanınır ≥ 0,77: $satir", tanınır(kesfet.drop(100).take(200)) >= 0.77)
        assertTrue("Keşfet 101–300 duymadım ≤ 0,02: $satir", duymadım(kesfet.drop(100).take(200)) <= 0.02)
    }

    @Test
    fun `1984 aramasi Bin Dokuz Yuz Seksen Dort'u bulur`() {
        val books = CatalogInstaller.readAsset(ApplicationProvider.getApplicationContext<Application>())!!.books
        assertEquals("Q208460", Search.rank(books, "1984") { it }.first().id)
    }
}
