package com.kitapkaydir.app

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.ads.mediation.admob.AdMobAdapter
import com.google.android.gms.ads.RequestConfiguration
import com.kitapkaydir.app.ads.Ads
import com.kitapkaydir.app.data.AppDatabase
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.data.LibraryRepository
import com.kitapkaydir.app.data.Prefs
import com.kitapkaydir.app.data.ReadingPeriod
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.domain.AdPolicy
import com.kitapkaydir.app.domain.Ages
import com.kitapkaydir.app.domain.ParentGate
import com.kitapkaydir.app.domain.Recommender
import com.kitapkaydir.app.ui.AppViewModel
import com.kitapkaydir.app.ui.L
import com.kitapkaydir.app.ui.screens.BookDetailScreen
import com.kitapkaydir.app.ui.screens.LibraryScreen
import com.kitapkaydir.app.ui.screens.SettingsScreen
import com.kitapkaydir.app.ui.screens.YearScreen
import com.kitapkaydir.app.ui.theme.KitapKaydirTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/** V8 — çocuk güvenliği ve gizlilik kabul ölçütleri (docs/yol-haritasi/V8.md, arsiv/eski-V6.md). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi", application = Application::class)
class CocukGuvenligiTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val root: File = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }

    @After
    fun tearDown() {
        L.override = null
    }

    private fun rapor(satir: String) {
        File("build/outputs/screenshots").mkdirs()
        File("build/outputs/screenshots/cocuk-guvenligi-raporu.md").appendText("- $satir\n")
    }

    private fun unsafeForChild(b: Book) = b.adult || (b.minAge ?: 0) > 12 || b.audience == "yetiskin"

    @Test
    fun `13 yas altinda 1000+ kart, oneri ve arama sonucunda yetiskin icerik yok`() {
        val catalog = requireNotNull(CatalogInstaller.readAsset(context)).books
        val age = "7–12"
        val shown = ArrayList<Book>()
        // Boş profil ve birkaç çocuk kitabı okumuş profil; farklı tohumlar.
        val reader = catalog.filter { it.audience == "cocuk" }.take(8).associate { it.id to UserBook(it.id, "READ", 5, null, null, null, 1L) }
        for (user in listOf(emptyMap(), reader)) {
            for (seed in 1L..4L) {
                shown += Recommender.archiveDeck(catalog, user, seed, ageRange = age).take(120)
                shown += Recommender.discoverDeck(catalog, user, null, earlyHabit = false, seed = seed, ageRange = age).take(60).map { it.book }
                shown += Recommender.recommend(catalog, user, false, seed, limit = 40, ageRange = age).map { it.book }
                shown += Recommender.starters(catalog, user, seed, ageRange = age).map { it.book }
            }
        }
        // "Buna benzer": yetişkin kitapların ayrıntısından bile çocuğa yetişkin öneri gelmez.
        catalog.filter { it.adult || it.audience == "yetiskin" }.take(30).forEach { t ->
            shown += Recommender.similar(t, catalog, emptyMap(), ageRange = age).map { it.book }
        }
        // Arama: kitap ekleme ekranındaki süzgeç (durumu olmayan katalog eseri yalnız uygunsa görünür).
        val searchable = catalog.filter { Ages.suitable(it, age) }
        listOf("a", "e", "aşk", "savaş", "ölüm", "kan", "seks", "katil", "gece", "kız").forEach { q ->
            shown += com.kitapkaydir.app.domain.Search.rank(searchable, q) { it }.take(40)
        }
        val bad = shown.filter(::unsafeForChild)
        rapor("13 yaş altı: ${shown.size} kart/öneri/arama sonucu (${shown.map { it.id }.toSet().size} farklı eser) içinde yetişkin içerik ya da kitle: ${bad.size}; beyaz listede ${searchable.size}/${catalog.size} eser")
        assertTrue("en az 1000 sonuç gerekir (${shown.size})", shown.size >= 1000)
        assertEquals(bad.take(10).joinToString { it.title }, 0, bad.size)
        // Yaş belirtilmemiş ve 13–17: yetişkin içerik işaretli eser gösterilmez.
        for (a in listOf<String?>(null, "13–17")) {
            val r = Recommender.archiveDeck(catalog, emptyMap(), 3L, ageRange = a).take(400) +
                Recommender.recommend(catalog, emptyMap(), false, 3L, limit = 200, ageRange = a).map { it.book }
            assertEquals("$a bandında yetişkin içerik", 0, r.count { it.adult })
        }
        rapor("Yaş belirtilmemiş ve 13–17: 600'er sonuçta yetişkin içerik işaretli eser 0")
    }

    @Test
    fun `reklam yapilandirmasi yas bandina uyar`() {
        val bands = listOf("7–12", null, "13–17", "18–24", "55+")
        val rows = bands.map { a ->
            val c = AdPolicy.forAge(a)
            val rc = Ads.requestConfiguration(c)
            val npa = Ads.adRequest(c).getNetworkExtrasBundle(AdMobAdapter::class.java)?.getString("npa")
            Triple(a, c, Pair(rc, npa))
        }
        for ((a, c, p) in rows) {
            val (rc, npa) = p
            when (Ages.band(a)) {
                Ages.Band.CHILD -> {
                    assertFalse("13 yaş altında SDK başlamaz", c.startSdk)
                    assertEquals(RequestConfiguration.TAG_FOR_CHILD_DIRECTED_TREATMENT_TRUE, rc.tagForChildDirectedTreatment)
                }
                Ages.Band.UNKNOWN -> {
                    assertEquals(RequestConfiguration.TAG_FOR_CHILD_DIRECTED_TREATMENT_TRUE, rc.tagForChildDirectedTreatment)
                    assertEquals(RequestConfiguration.MAX_AD_CONTENT_RATING_G, rc.maxAdContentRating)
                    assertEquals("1", npa)
                }
                Ages.Band.TEEN -> {
                    assertEquals(RequestConfiguration.TAG_FOR_UNDER_AGE_OF_CONSENT_TRUE, rc.tagForUnderAgeOfConsent)
                    assertEquals(RequestConfiguration.MAX_AD_CONTENT_RATING_PG, rc.maxAdContentRating)
                    assertEquals("1", npa)
                }
                Ages.Band.ADULT -> {
                    assertEquals(RequestConfiguration.MAX_AD_CONTENT_RATING_PG, rc.maxAdContentRating)
                    assertEquals(null, npa) // kişiselleştirme UMP onayına bağlı; onay yoksa SDK hiç başlamaz
                }
            }
        }
        rapor("Reklam: 13 yaş altı SDK başlamaz (istek 0) ve çocuk bayrağı açık; belirtilmemiş çocuk bayrağı + G + kişiselleştirme yok; 13–17 reşit olmayan etiketi + PG + kişiselleştirme yok; 18+ PG, kişiselleştirme yalnız UMP onayıyla")
        // Onay yokken istek yok: SDK yalnızca UMP canRequestAds() sonrasında başlatılır.
        val src = File(root, "app/src/main/java/com/kitapkaydir/app/ads/Ads.kt").readText()
        assertEquals(3, Regex("if \\(info\\.canRequestAds\\(\\)\\) init\\(").findAll(src).count())
        assertEquals(1, Regex("MobileAds\\.initialize").findAll(src).count())
        rapor("Onay yokken reklam isteği: 0 (SDK yalnızca UMP canRequestAds() sonrasında başlar; 3/3 çağrı koşullu)")
    }

    @Test
    fun `ebeveyn kapisi korumayi gevseten degisikligi ister`() {
        assertTrue(ParentGate.needed("7–12", "18–24"))
        assertTrue(ParentGate.needed("7–12", null))
        assertTrue(ParentGate.needed(null, "25–34"))
        assertTrue(ParentGate.needed("13–17", "18–24"))
        assertFalse(ParentGate.needed("18–24", "7–12"))
        assertFalse(ParentGate.needed(null, "13–17"))
        assertTrue(ParentGate.neededForRestart("7–12"))
        assertTrue(ParentGate.neededForRestart(null))
        assertFalse(ParentGate.neededForRestart("35–44"))
        val q = ParentGate.question(42)
        assertTrue(ParentGate.check(q, " ${q.a * q.b} "))
        assertFalse(ParentGate.check(q, "${q.a * q.b + 1}"))
        assertTrue(q.a * q.b >= 72)
        rapor("Ebeveyn kapısı: yaş bandını büyütmek ve rehberi yeniden başlatmak çarpma sorusu ister; küçültmek serbest")
    }

    @Test
    fun `13 yas altinda paylasim ve dis baglanti yok`() {
        L.override = "tr"
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().setQueryExecutor { it.run() }.build()
        val prefs = Prefs(context)
        prefs.updateSettings { it.copy(onlineDiscovery = false, ageRange = "7–12", onboarded = true) }
        val repo = LibraryRepository(db, prefs)
        val year = LocalDate.now().year
        runBlocking {
            repo.seedIfEmpty()
            db.userBookDao().upsert(UserBook(bookId = "kucuk-prens", status = ReadingStatus.READ.name, rating = 5, updatedAt = 1L))
            repo.addQuote("kucuk-prens", "Asıl görülmesi gereken gözle görülmez.", 72)
            val start = LocalDate.of(year, 1, 5).atTime(20, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            db.libraryDao().insertPeriod(ReadingPeriod(bookId = "kucuk-prens", startedAt = start, finishedAt = start + 4 * 86_400_000L))
        }
        val vm = AppViewModel(repo)
        data class Ekran(val ad: String, val bekle: String)
        val ekranlar = listOf(
            Ekran("Kitap ayrıntısı", "Alıntılar"),
            Ekran("Yılım", "kitap bitirdin"),
            Ekran("Kütüphanem", "Kütüphanem"),
            Ekran("Ayarlar", "Yaş aralığı"),
        )
        var sira by mutableIntStateOf(0)
        compose.setContent {
            KitapKaydirTheme(darkTheme = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    when (sira) {
                        0 -> BookDetailScreen(vm, bookId = "kucuk-prens", onBack = {}, onStartSession = {})
                        1 -> YearScreen(vm, year = year, onBack = {})
                        2 -> LibraryScreen(vm, onOpenBook = {}, onAddBook = {})
                        else -> SettingsScreen(vm, onBack = {}, onRestartOnboarding = {})
                    }
                }
            }
        }
        val share = Regex("(?i)(^|\\s)(paylaş|share|davet et|satın al|buy)(\\s|$)")
        val bulunan = mutableListOf<String>()
        var denetlenen = 0
        var galeri = 0
        ekranlar.forEachIndexed { i, e ->
            compose.runOnIdle { sira = i }
            compose.waitUntil(10_000) { compose.onAllNodesWithText(e.bekle, substring = true).fetchSemanticsNodes().isNotEmpty() }
            compose.waitForIdle()
            for (n in compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()) {
                denetlenen++
                val label = etiket(n).orEmpty()
                if (share.containsMatchIn(label)) bulunan += "${e.ad}: '$label'"
                if (label.contains("galeriye kaydet", ignoreCase = true)) galeri++
            }
        }
        rapor("13 yaş altı arayüz: 4 ekranda $denetlenen tıklanabilir öğe; paylaş/davet/satın al öğesi ${bulunan.size}; galeriye kaydet öğesi $galeri")
        assertTrue(bulunan.joinToString("\n"), bulunan.isEmpty())
        assertTrue("alıntı ve Yılım için galeriye kaydet görünmeli ($galeri)", galeri >= 2)
        db.close()

        // Dış bağlantı: uygulama kodunda web adresi açan bir çağrı yok.
        val main = File(root, "app/src/main/java").walkTopDown().filter { it.extension == "kt" }.toList()
        val links = main.filter { f -> f.readText().let { "ACTION_VIEW" in it || "LocalUriHandler" in it || "openUri(" in it || "CustomTabs" in it } }
        rapor("Dış web bağlantısı açan kod: ${links.size} dosya")
        assertEquals(links.joinToString { it.name }, 0, links.size)
    }

    private fun etiket(n: SemanticsNode): String? {
        val parts = buildList {
            n.config.getOrNull(SemanticsProperties.ContentDescription)?.let { addAll(it) }
            n.config.getOrNull(SemanticsProperties.Text)?.let { t -> addAll(t.map { it.text }) }
            n.children.forEach { c ->
                c.config.getOrNull(SemanticsProperties.ContentDescription)?.let { addAll(it) }
                c.config.getOrNull(SemanticsProperties.Text)?.let { t -> addAll(t.map { it.text }) }
            }
        }
        return parts.joinToString(" ").ifBlank { null }
    }

    @Test
    fun `gruplar yalnizca davet koduyla, yabanci kesfi yok`() {
        val src = File(root, "app/src/main/java/com/kitapkaydir/app/cloud/Groups.kt").readText()
        val queries = Regex("groups\\.where\\w+\\(\"(\\w+)\"").findAll(src).map { it.groupValues[1] }.toList()
        assertTrue(queries.isNotEmpty())
        assertTrue("grup sorguları yalnız üyelik: $queries", queries.all { it == "memberUids" })
        assertFalse("tüm grupları listeleyen sorgu", Regex("groups\\.(get|addSnapshotListener)\\(").containsMatchIn(src))
        val coread = File(root, "app/src/main/java/com/kitapkaydir/app/cloud/CoReading.kt").readText()
        assertTrue("13 yaş altında anonim katkı yüklenmez", "Ages.isChild(st.ageRange)" in coread)
        rapor("Gruplar: sorgular yalnızca kullanıcının üye olduğu gruplar ($queries); katılma yalnızca davet koduyla; yabancı keşfi 0; 13 yaş altında anonim katkı yüklenmez")
    }

    @Test
    fun `veri envanteri bagimlilik agaciyla eslesir`() {
        val gradle = File(root, "app/build.gradle.kts").readText()
        val toml = File(root, "gradle/libs.versions.toml").readText()
        val inventory = File(root, "docs/gizlilik/veri-envanteri.md").readText()
        val deps = Regex("(?m)^\\s*implementation\\(libs\\.([\\w.]+)\\)").findAll(gradle).map { it.groupValues[1] }.toSet()
        val groupOf = Regex("(?m)^([\\w-]+)\\s*=\\s*\\{\\s*group\\s*=\\s*\"([^\"]+)\"").findAll(toml)
            .associate { it.groupValues[1].replace('-', '.') to it.groupValues[2] }
        val networkGroups = listOf("com.google.firebase", "com.google.android.gms", "com.google.android.ump", "io.coil-kt", "com.squareup.okhttp3", "io.ktor", "com.squareup.retrofit2")
        val network = deps.filter { d -> groupOf[d]?.let { g -> networkGroups.any { g.startsWith(it) } } == true }.toSet()
        val listed = Regex("\\| `libs\\.([\\w.]+)` \\|").findAll(inventory).map { it.groupValues[1] }.toSet()
        rapor("Veri envanteri: ağ kullanabilen SDK ${network.sorted()}; envanterde ${listed.sorted()}")
        assertEquals(network, listed)
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText()
        assertFalse("kamera izni istenmez", "android.permission.CAMERA" in manifest)
        assertFalse("konum izni istenmez", "LOCATION" in manifest)
    }

    @Test
    fun `gizlilik sayfalari ve uygulama ici ozet`() {
        val tr = File(root, "hosting/gizlilik.html").readText()
        val en = File(root, "hosting/privacy.html").readText()
        assertTrue("privacy.html" in tr && "gizlilik.html" in en)
        for ((html, keys) in listOf(
            tr to listOf("Veri sorumlusu", "Çocuklar", "13 yaş altında", "Barkod", "Tüm verilerimi sil", "KVKK"),
            en to listOf("Data controller", "Children", "under 13", "barcode", "Delete all my data", "rights"),
        )) keys.forEach { k -> assertTrue("'$k' yok", html.contains(k, ignoreCase = true)) }
        // Yayın öncesi: yer tutucu kalmadı, kişisel ad/e-posta yok, iletişim reponun Issues sayfası.
        for (html in listOf(tr, en)) {
            assertFalse("yer tutucu kaldı", Regex("""\[[^\]]*\]""").containsMatchIn(html))
            assertFalse("taslak ibaresi kaldı", Regex("Taslak|Draft").containsMatchIn(html))
            assertFalse("e-posta adresi olmamalı", Regex("""[\w.+-]+@[\w-]+\.[\w.]+""").containsMatchIn(html))
            assertTrue("iletişim bağlantısı yok", "github.com/iwillcodesomething/kitapkaydir/issues" in html)
        }
        L.override = "tr"
        val ozet = com.kitapkaydir.app.ui.screens.privacySummary(child = true)
        listOf("Hesap gerekmez", "Barkod", "13 yaş altı", "Tüm verilerimi sil", "Okuma grubunda").forEach { assertTrue("özette '$it' yok", it in ozet) }
        L.override = "en"
        val en2 = com.kitapkaydir.app.ui.screens.privacySummary(child = false)
        listOf("No account", "Barcode", "under 13", "Delete all my data").forEach { assertTrue("summary lacks '$it'", it in en2) }
        rapor("Gizlilik: hosting/gizlilik.html ve privacy.html (karşılıklı bağlantılı, yürürlük 21.12.2026, iletişim GitHub Issues, yer tutucu yok), Ayarlar → Gizlilik çevrim dışı özet TR/EN")
    }
}
