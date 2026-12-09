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
import org.junit.Assert.assertEquals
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
 * V2: Ölçüm testlerinin günlük çeşitlilik tohumu sabittir (aksi hâlde sonuç test gününe bağlıdır).
 * 20793 = V1 CI çalışmasının günü (2026-12-06); V1 taban ölçümleri bu tohumla birebir yeniden üretilir.
 */
const val MEASURE_SEED = 20793L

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
    /** Gerçekçi okur (tohum 4242): kurallar `Personas.realistic` içinde, değişmedi (V3.5'te tekrar oynatmayla ortak). */
    private fun reader(books: List<Book>, rng: Random): Set<String> = Personas.realistic(books, rng)

    @Test
    fun `kullanici gibi hizli tarama`() {
        val r = walk("gercekci", null, "kullanici-denemesi.md", shots = true) { reader(it, Random(4242)) }
        assertReplayMatches(r, null) { reader(it, Random(4242)) }
        assertTrue("50 ekranda okunanların en az %55'i bulunmalı", (r.checkpoints[50] ?: 0) >= 55)
        assertTrue("V1 kabul: 50 ekranda en az 70/100", (r.checkpoints[50] ?: 0) >= 70)
        assertTrue("V2 ölçüt 1: gerçekçi okur 50 ekranda en az 80/100", (r.checkpoints[50] ?: 0) >= 80)
        assertTrue("V2 ölçüt 2: gerçekçi okur 10 ekranda en az 32/100", (r.checkpoints[10] ?: 0) >= 32)
    }

    @Test
    fun `persona cocuk_11 hizli tarama`() = personaWalk(Personas.COCUK_11)

    @Test
    fun `persona genc_16 hizli tarama`() = personaWalk(Personas.GENC_16)

    @Test
    fun `persona yetiskin_35 hizli tarama`() = personaWalk(Personas.YETISKIN_35)

    private fun personaWalk(p: Personas.Persona) {
        val r = walk(p.id, p.ageRange, "kullanici-denemesi-${p.id}.md", shots = false) { Personas.read(p, it) }
        assertReplayMatches(r, p.ageRange) { Personas.read(p, it) }
        assertTrue("V2 ölçüt 3: ${p.id} 50 ekranda en az 70/100 (ölçülen ${r.checkpoints[50]})", (r.checkpoints[50] ?: 0) >= 70)
        if (p == Personas.COCUK_11) {
            val first300 = r.shown.take(300)
            val adult = first300.count { Personas.isAdultCard(it) }
            assertTrue("V2 ölçüt 7: 12 yaş personada ilk 300 kartta yetişkin kart oranı ≤ %5 ($adult/${first300.size})",
                first300.size == 300 && adult * 100 <= 5 * first300.size)
        }
    }

    /**
     * V3.5: ekransız tekrar oynatma (`ScanReplay`, profil-2 ve genel kural ölçümleri) ekrandaki akışla birebir aynı
     * sonucu vermeli; aksi hâlde tekrar oynatma ölçümleri ekranı temsil etmez.
     */
    private fun assertReplayMatches(r: WalkResult, ageRange: String?, makeReader: (List<Book>) -> Set<String>) {
        val books = CatalogInstaller.readAsset(ApplicationProvider.getApplicationContext<Application>())!!.books
        val replay = ScanReplay.run(books, makeReader(books), Int.MAX_VALUE, ageRange, maxScreens = 50)
        for (k in listOf(10, 25, 50)) {
            assertEquals("V3.5: tekrar oynatma $k. ekranda ekranla aynı olmalı", r.checkpoints[k], replay.foundAtScreen(k))
        }
    }

    class WalkResult(val checkpoints: Map<Int, Int>, val shown: List<Book>, val lostTouches: Int, val coverageErrors: Map<Int, Int>)

    private fun walk(readerName: String, ageRange: String?, reportName: String, shots: Boolean, makeReader: (List<Book>) -> Set<String>): WalkResult {
        L.override = "tr"
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val prefs = Prefs(context)
        prefs.updateSettings { it.copy(onlineDiscovery = false, onboarded = true, ageRange = ageRange) }
        val repo = LibraryRepository(db, prefs)
        val catalog = CatalogInstaller.readAsset(context)!!
        runBlocking { repo.installCatalog { catalog } }
        val books = catalog.books
        val read = makeReader(books)
        val vm = AppViewModel(repo, fixedSeed = MEASURE_SEED)
        val shownCards = ArrayList<Book>()
        var lostTouches = 0
        val coverage = mutableMapOf<Int, Pair<Int?, Int>>()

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
                    if (prompts == 1 && shots) save("21-seri-sorusu")
                    val mine = r.books.filter { it.id in read }
                    mine.forEach {
                        compose.onNodeWithTag("rel-" + it.id).performScrollTo().performClick()
                        compose.waitForIdle()
                    }
                    compose.waitForIdle()
                    // Ekranda gerçekten işaretlenenler (dokunuş kaçtıysa sayılmaz).
                    val sel = vm.related.value?.selected.orEmpty()
                    if (sel.size != mine.size) {
                        lostTouches += mine.size - sel.size
                        log.appendLine("  ! soruda ${mine.size - sel.size} dokunuş kayboldu")
                    }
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
                shownCards += page
                screens++
                shownBooks += page.size
                if (screens == 1 && shots) save("20-hizli-tarama")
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
                    // Kapsam göstergesi: ekrandaki "≈ %X bulundu" ile gerçek oran (bulunan / 100) karşılaştırılır.
                    coverage[screens] = vm.scanProgress.value.coveragePercent to (found.size * 100 / read.size)
                }
            }
            if (shots) save("22-hizli-tarama-50-ekran")
            assertEquals("V2 ölçüt 10: soru ekranında dokunuş kaybı 0 olmalı", 0, lostTouches)
            for ((k, v) in coverage) {
                val est = v.first
                assertTrue("V2 ölçüt 9: $k. ekranda kapsam göstergesi olmalı", est != null)
                assertTrue("V2 ölçüt 9: $k. ekranda kapsam hatası ≤ ±15 puan (gösterilen %$est, gerçek %${v.second})",
                    kotlin.math.abs(est!! - v.second) <= 15)
            }
        } catch (t: Throwable) {
            failure = t
            throw t
        } finally {
            val report = StringBuilder("# Kullanıcı gibi deneme: 6'lı hızlı tarama\n\n")
            report.appendLine("Durum: ${if (failure == null) "BAŞARILI" else "BAŞARISIZ"}; tamamlanan ekran: $screens/50.")
            report.appendLine("Okur: $readerName (yaş aralığı: ${ageRange ?: "belirtilmedi"}), ${read.size} kitap okumuş. Tohum: $MEASURE_SEED.")
            report.appendLine("| Ekran | Gösterilen kitap | Bulunan okunmuş kitap |")
            report.appendLine("|---:|---:|---:|")
            for (checkpoint in listOf(10, 25, 50)) {
                val result = checkpoints[checkpoint]
                report.appendLine("| $checkpoint | ${if (result == null) "—" else (checkpoint * 6).toString()} | ${result?.let { "**$it / 100**" } ?: "ölçülemedi"} |")
            }
            report.appendLine("\nSeri/yazar sorusu: $prompts kez çıktı, $viaPrompt kitap bu sorularla eklendi.")
            report.appendLine("Soru ekranında kaybolan dokunuş: **$lostTouches** (V2 ölçüt 10: 0).")
            report.appendLine("\n## Kapsam göstergesi (V2 ölçüt 9: hata ≤ ±15 puan)\n")
            report.appendLine("| Ekran | Gösterilen | Gerçek | Hata |")
            report.appendLine("|---:|---:|---:|---:|")
            for ((k, v) in coverage.toSortedMap()) {
                report.appendLine("| $k | ${v.first?.let { "%$it" } ?: "—"} | %${v.second} | ${v.first?.let { kotlin.math.abs(it - v.second) } ?: "—"} |")
            }
            if (ageRange == "7–12") {
                val first300 = shownCards.take(300)
                report.appendLine("\nİlk ${first300.size} kartta yetişkin kart (audience=yetiskin ya da minAge≥16 ya da adult): " +
                    "**${first300.count { Personas.isAdultCard(it) }}** (V2 ölçüt 7: ≤ %5).")
            }
            if (failure != null) {
                report.appendLine("## Hata")
                report.appendLine(failure.toString())
                report.appendLine("Mod=${vm.discover.value.mode}, kaydediliyor=${vm.archiveBusy.value}, ilgili soru=${vm.related.value?.title}, deste=${vm.archivePage(vm.discover.value.deck).map { it.id }}, bulunan=${found.size}, gösterilen=$shownBooks.")
            }
            report.appendLine("## Ekranlar")
            report.append(log)
            File("build/outputs/screenshots/$reportName").apply { parentFile?.mkdirs() }.writeText(report.toString())
            println(report)
        }
        return WalkResult(checkpoints, shownCards, lostTouches, coverage.mapValues { (_, v) -> (v.first ?: -100) - v.second })
    }
}
