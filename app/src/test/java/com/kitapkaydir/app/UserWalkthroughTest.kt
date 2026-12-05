package com.kitapkaydir.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.AppDatabase
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.data.LibraryRepository
import com.kitapkaydir.app.data.Prefs
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.themeIds
import com.kitapkaydir.app.domain.SchoolClassics
import com.kitapkaydir.app.ui.AppViewModel
import com.kitapkaydir.app.ui.L
import com.kitapkaydir.app.ui.screens.DiscoverScreen
import com.kitapkaydir.app.ui.theme.KitapKaydirTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.pow
import kotlin.random.Random

/**
 * Kullanıcı gibi deneme (Faz 10): gerçek ekran (Keşfet → Okuduklarımı ekle → 6'lı hızlı tarama), gerçek katalog
 * ve gerçek motor. 100 kitap okumuş bir okur, ekrandaki kitaplardan okuduklarına dokunur, "sonraki 6"ya basar;
 * "bu seriden/yazardan başka hangilerini okudun?" sorusunda okuduklarını işaretler. Rapor + ekran görüntüleri.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi", application = Application::class)
class UserWalkthroughTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun save(name: String) {
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val dir = File("build/outputs/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Gerçekçi okur: 2–3 sevdiği tür ve tema, bilinen eserlere yönelim, seriyi sürdürme, okul klasikleri. */
    private fun reader(books: List<Book>, rng: Random): Set<String> {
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

    @Test
    fun `kullanici gibi hizli tarama`() {
        L.override = "tr"
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val prefs = Prefs(context)
        prefs.updateSettings { it.copy(onlineDiscovery = false, onboarded = true) }
        val repo = LibraryRepository(db, prefs)
        val catalog = CatalogInstaller.readAsset(context)!!
        runBlocking { repo.installCatalog { catalog } }
        val books = catalog.books
        val read = reader(books, Random(4242))
        val vm = AppViewModel(repo)

        val log = StringBuilder()
        var screens = 0
        var shownBooks = 0
        var viaPrompt = 0
        var prompts = 0
        val checkpoints = mutableMapOf<Int, Int>()
        val found = HashSet<String>()
        val answered = HashSet<String>()
        var failure: Throwable? = null
        try {
            compose.setContent {
                KitapKaydirTheme { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { DiscoverScreen(vm, onOpenBook = {}, onGoRead = {}) } }
            }
            compose.onNodeWithText("Okuduklarımı ekle").performClick()
            compose.waitForIdle()
    
            while (screens < 50) {
                compose.waitUntil(30_000) {
                    val gridVisible = compose.onAllNodesWithTag("grid-next").fetchSemanticsNodes().size == 1
                    val promptVisible = compose.onAllNodesWithTag("rel-done").fetchSemanticsNodes().size == 1
                    !vm.archiveBusy.value && (if (vm.related.value != null) promptVisible else gridVisible)
                }
                // Seri/yazar sorusu açıksa: okuduklarını işaretle, kaydet.
                val r = vm.related.value
                if (r != null) {
                    prompts++
                    if (prompts == 1) save("21-seri-sorusu")
                    val mine = r.books.filter { it.id in read }
                    mine.forEach {
                        compose.onNodeWithTag("rel-" + it.id).performScrollTo().performClick()
                        compose.waitForIdle()
                    }
                    compose.waitForIdle()
                    // Ekranda gerçekten işaretlenenler (dokunuş kaçtıysa sayılmaz).
                    val sel = vm.related.value?.selected.orEmpty()
                    if (sel.size != mine.size) log.appendLine("  ! soruda ${mine.size - sel.size} dokunuş kayboldu")
                    viaPrompt += sel.size
                    found += sel
                    // İşaretlenmeyenler "okumadım" kaydedilir.
                    answered += r.books.map { it.id }
                    log.appendLine("  · soru \"${r.title}\": ${mine.size}/${r.books.size} işaretlendi")
                    compose.onNodeWithTag("rel-done").performClick()
                    compose.waitForIdle()
                    continue
                }
                // Deste kaydedilen yanıtlarla yenilenene kadar bekle (kullanıcı da yeni ekranı görünce dokunur).
                try {
                    compose.waitUntil(30_000) {
                        // ViewModel akışı Compose'a yansımadan önce yeni deste görünmüş olabilir.
                        // Gerçek ekrandaki her kartın oluşmasını bekle; okur seçimi ve eşikler aynıdır.
                        // Semantik sorgu Compose/Android ana döngüsünü senkronize eder.
                        compose.onAllNodesWithTag("grid-next").fetchSemanticsNodes()
                        if (vm.archiveBusy.value) false
                        else if (vm.related.value != null) {
                            compose.onAllNodesWithTag("rel-done").fetchSemanticsNodes().size == 1
                        } else {
                            val p = vm.archivePage(vm.discover.value.deck)
                            p.isNotEmpty() && p.none { it.id in answered } &&
                                compose.onAllNodesWithTag("grid-next").fetchSemanticsNodes().size == 1 &&
                                p.all { compose.onAllNodesWithTag("grid-" + it.id).fetchSemanticsNodes().size == 1 }
                        }
                    }
                } catch (e: Throwable) {
                    val statuses = runBlocking { repo.snapshot().second }
                    val deck = vm.archivePage(vm.discover.value.deck)
                    throw AssertionError(
                        "Deste yenilenmedi. ekran=$screens mod=${vm.discover.value.mode} kayıtlı yanıt=${statuses.size} " +
                            "deste=${deck.map { it.id + ":" + (statuses[it.id]?.status ?: "-") }} cevaplanan=${answered.size}",
                        e,
                    )
                }
                // Bekleme sırasında seri/yazar sorusu açılmışsa önce o gerçek ekranı işle.
                if (vm.related.value != null) continue
                val page = vm.archivePage(vm.discover.value.deck)
                assertTrue("Görünen sayfa boş olmamalı", page.isNotEmpty())
                answered += page.map { it.id }
                val mine = page.filter { it.id in read }
                mine.forEach {
                    compose.onNodeWithTag("grid-" + it.id).performClick()
                    compose.waitForIdle()
                }
                val selected = vm.gridSelected.value
                assertTrue("Grid dokunuşları gerçek seçimlere yansımalı", selected == mine.map { it.id }.toSet())
                found += selected
                screens++
                shownBooks += page.size
                if (screens == 1) save("20-hizli-tarama")
                if (screens <= 5 || screens % 10 == 0) {
                    log.appendLine("Ekran $screens: ${page.joinToString(" | ") { (if (it.id in read) "✓ " else "") + it.title }}")
                }
                compose.onNodeWithTag("grid-next").performClick()
                compose.waitForIdle()
                if (screens in setOf(10, 25, 50)) {
                    // Related prompts after this screen are part of subsequent screens, as in the original test.
                    compose.waitUntil(30_000) {
                        compose.onAllNodesWithTag("grid-next").fetchSemanticsNodes()
                        !vm.archiveBusy.value
                    }
                    val recorded = runBlocking { repo.snapshot().second }
                    assertTrue("Ölçülen kitaplar veritabanına READ olarak yazılmalı",
                        found.all { recorded[it]?.status == ReadingStatus.READ.name })
                    checkpoints[screens] = found.size
                }
            }
            save("22-hizli-tarama-50-ekran")
            assertTrue("50 ekranda okunanların en az %55'i bulunmalı", (checkpoints[50] ?: 0) >= 55)
            assertTrue("V1 kabul: 50 ekranda en az 70/100", (checkpoints[50] ?: 0) >= 70)
        } catch (t: Throwable) {
            failure = t
            throw t
        } finally {
            val report = StringBuilder("# Kullanıcı gibi deneme: 6'lı hızlı tarama\n\n")
            report.appendLine("Durum: ${if (failure == null) "BAŞARILI" else "BAŞARISIZ"}; tamamlanan ekran: $screens/50.")
            report.appendLine("Okur: gerçekçi okur, 100 kitap okumuş.")
            report.appendLine("| Ekran | Gösterilen kitap | Bulunan okunmuş kitap |")
            report.appendLine("|---:|---:|---:|")
            for (checkpoint in listOf(10, 25, 50)) {
                val result = checkpoints[checkpoint]
                report.appendLine("| $checkpoint | ${if (result == null) "—" else (checkpoint * 6).toString()} | ${result?.let { "**$it / 100**" } ?: "ölçülemedi"} |")
            }
            report.appendLine("\nSeri/yazar sorusu: $prompts kez çıktı, $viaPrompt kitap bu sorularla eklendi.")
            if (failure != null) {
                report.appendLine("## Hata")
                report.appendLine(failure.toString())
                report.appendLine("Mod=${vm.discover.value.mode}, kaydediliyor=${vm.archiveBusy.value}, ilgili soru=${vm.related.value?.title}, deste=${vm.archivePage(vm.discover.value.deck).map { it.id }}, bulunan=${found.size}, gösterilen=$shownBooks.")
            }
            report.appendLine("## Ekranlar")
            report.append(log)
            File("build/outputs/screenshots/kullanici-denemesi.md").apply { parentFile?.mkdirs() }.writeText(report.toString())
            println(report)
        }
    }
}
