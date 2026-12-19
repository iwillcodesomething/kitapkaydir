package com.kitapkaydir.app

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.AppDatabase
import com.kitapkaydir.app.data.LibraryRepository
import com.kitapkaydir.app.data.Prefs
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.SampleCatalog
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.ui.AppViewModel
import com.kitapkaydir.app.ui.L
import com.kitapkaydir.app.ui.components.SwipeDeck
import com.kitapkaydir.app.ui.components.SwipeDirection
import com.kitapkaydir.app.ui.screens.AddBookScreen
import com.kitapkaydir.app.ui.screens.BookDetailScreen
import com.kitapkaydir.app.ui.screens.DiscoverScreen
import com.kitapkaydir.app.ui.screens.LibraryScreen
import com.kitapkaydir.app.ui.screens.OnboardingScreen
import com.kitapkaydir.app.ui.screens.RecommendationsScreen
import com.kitapkaydir.app.ui.screens.SettingsScreen
import com.kitapkaydir.app.ui.screens.StatsScreen
import com.kitapkaydir.app.ui.screens.TodayScreen
import com.kitapkaydir.app.ui.theme.DarkColors
import com.kitapkaydir.app.ui.theme.KitapKaydirTheme
import com.kitapkaydir.app.ui.theme.LightColors
import com.kitapkaydir.app.ui.theme.LocalSwipeColors
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * V4 erişilebilirlik ölçütleri (docs/yol-haritasi/V4.md):
 *  - ölçüt 3'ün etiket ve kontrast kısmı: ana ekranlarda etiketsiz tıklanabilir öğe yok; tema renk çiftleri WCAG AA;
 *  - ölçüt 5: kaydırma destesi TalkBack özel eylemleriyle kullanılabilir.
 * 48dp dokunma hedefi: Compose'un kendi dokunma alanı (en küçük dokunma hedefi genişletmesi dahil) ölçülür;
 * kaydırma alanında kısmen görünen öğeler o ekranda ölçülemediği için sayılır ama denetlenmez (KARARLAR #58).
 * Rapor: app/build/outputs/erisilebilirlik.md
 */
@RunWith(RobolectricTestRunner::class)
// Gerçek yazı ölçümü için yerel çizim kipi gerekir; eski kipte her harf 1px ölçülür ve taşma testi anlamsızlaşır.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi", application = Application::class)
class ErisilebilirlikTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var vm: AppViewModel

    @Before
    fun setUp() {
        L.override = "tr"
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .build()
        val prefs = Prefs(context)
        prefs.setWeeklyGoal(5)
        prefs.updateSettings { it.copy(onlineDiscovery = false) }
        val repo = LibraryRepository(db, prefs)
        runBlocking {
            repo.seedIfEmpty()
            val now = System.currentTimeMillis()
            suspend fun ub(id: String, s: ReadingStatus, page: Int? = null, rating: Int? = null) =
                db.userBookDao().upsert(UserBook(bookId = id, status = s.name, currentPage = page, rating = rating, updatedAt = now))
            ub("kurk-mantolu-madonna", ReadingStatus.READING, page = 64)
            ub("kucuk-prens", ReadingStatus.READ, rating = 5)
            ub("hayvan-ciftligi", ReadingStatus.READ, rating = 4)
            ub("simyaci", ReadingStatus.READ)
            ub("tutunamayanlar", ReadingStatus.WANT)
            ub("anna-karenina", ReadingStatus.UNSURE)
        }
        vm = AppViewModel(repo)
    }

    // ---- Kontrast (WCAG 2.1: normal metin ≥ 4.5:1, metin dışı simge ≥ 3:1) ----

    private fun oran(a: Color, b: Color): Double {
        val la = a.luminance().toDouble()
        val lb = b.luminance().toDouble()
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun metinCiftleri(s: ColorScheme): List<Triple<String, Color, Color>> {
        val list = mutableListOf(
            Triple("onBackground/background", s.onBackground, s.background),
            Triple("onPrimary/primary", s.onPrimary, s.primary),
            Triple("onPrimaryContainer/primaryContainer", s.onPrimaryContainer, s.primaryContainer),
            Triple("onSecondary/secondary", s.onSecondary, s.secondary),
            Triple("onSecondaryContainer/secondaryContainer", s.onSecondaryContainer, s.secondaryContainer),
            Triple("onTertiary/tertiary", s.onTertiary, s.tertiary),
            Triple("onTertiaryContainer/tertiaryContainer", s.onTertiaryContainer, s.tertiaryContainer),
        )
        val yuzeyler = listOf(
            "surface" to s.surface,
            "surfaceVariant" to s.surfaceVariant,
            "surfaceContainerLowest" to s.surfaceContainerLowest,
            "surfaceContainerLow" to s.surfaceContainerLow,
            "surfaceContainer" to s.surfaceContainer,
            "surfaceContainerHigh" to s.surfaceContainerHigh,
            "surfaceContainerHighest" to s.surfaceContainerHighest,
        )
        for ((ad, y) in yuzeyler) {
            list += Triple("onSurface/$ad", s.onSurface, y)
            list += Triple("onSurfaceVariant/$ad", s.onSurfaceVariant, y)
            list += Triple("primary/$ad", s.primary, y)
        }
        // secondary ve tertiary metin olarak kart ve zemin üzerinde kullanılıyor (Ekle, Bugün, Ayrıntı, alışkanlık kartı).
        for ((ad, y) in yuzeyler.take(5)) {
            list += Triple("secondary/$ad", s.secondary, y)
            list += Triple("tertiary/$ad", s.tertiary, y)
        }
        return list
    }

    @Test
    fun temaKontrastiWcagAA() {
        val ihlal = mutableListOf<String>()
        for ((tema, s) in listOf("açık" to LightColors, "koyu" to DarkColors)) {
            for ((ad, on, arka) in metinCiftleri(s)) {
                val r = oran(on, arka)
                if (r < 4.5) ihlal += "$tema $ad: %.2f".format(r)
            }
        }
        yaz("kontrast", ihlal)
        assertTrue("Kontrast ihlalleri (≥ 4.5 gerekli):\n" + ihlal.joinToString("\n"), ihlal.isEmpty())
    }

    @Test
    fun kaydirmaSimgeleriMetinDisiKontrast() {
        var renkler: List<Pair<String, Color>> = emptyList()
        compose.setContent {
            val c = LocalSwipeColors.current
            renkler = listOf("okudum" to c.read, "okumadım" to c.notRead, "istiyorum" to c.want, "emin değilim" to c.unsure)
        }
        compose.waitForIdle()
        val ihlal = mutableListOf<String>()
        for ((tema, s) in listOf("açık" to LightColors, "koyu" to DarkColors)) {
            for ((ad, r) in renkler) {
                val v = oran(r, s.surfaceContainerLowest)
                val v2 = oran(r, s.background)
                if (minOf(v, v2) < 3.0) ihlal += "$tema $ad: %.2f".format(minOf(v, v2))
            }
        }
        yaz("kaydirma-simgeleri", ihlal)
        assertTrue("Kaydırma simgesi kontrastı (≥ 3 gerekli):\n" + ihlal.joinToString("\n"), ihlal.isEmpty())
    }

    // ---- Etiketsiz tıklanabilir öğe taraması ----

    private fun etiket(n: SemanticsNode): String? {
        val c = n.config
        val parcalar = buildList {
            c.getOrNull(SemanticsProperties.ContentDescription)?.let { addAll(it) }
            c.getOrNull(SemanticsProperties.Text)?.let { t -> addAll(t.map { it.text }) }
            c.getOrNull(SemanticsProperties.EditableText)?.let { add(it.text) }
            c.getOrNull(SemanticsActions.OnClick)?.label?.let { add(it) }
        }.filter { it.isNotBlank() }
        return parcalar.firstOrNull()
    }

    /** Compose'un dokunma alanı (SemanticsNode.touchBoundsInRoot, modül içi); okunamazsa test kırmızı olur. */
    private fun dokunmaAlani(n: SemanticsNode): androidx.compose.ui.geometry.Rect? = runCatching {
        n.javaClass.methods.first { it.name.startsWith("getTouchBoundsInRoot") }.invoke(n) as androidx.compose.ui.geometry.Rect
    }.getOrNull()

    /** Öğe ekranda tamamen görünüyor mu (kırpılmış sınır, kırpılmamış boyuta eşit). */
    private fun tamGorunur(n: SemanticsNode): Boolean {
        val r = n.boundsInRoot
        return r.width >= n.size.width - 1f && r.height >= n.size.height - 1f && r.width > 0f
    }

    @Test
    fun anaEkranlardaEtiketsizTiklanabilirYok() {
        data class Ekran(val ad: String, val bekle: String)
        val ekranlar = listOf(
            Ekran("Bugün", "Okumaya başla"),
            Ekran("Keşfet", "Okudum"),
            Ekran("Önerilenler", "Başlangıç için"),
            Ekran("Kütüphanem", "Küçük Prens"),
            Ekran("Kitap ayrıntısı", "Kürk Mantolu Madonna"),
            Ekran("Kitap ekle", "Barkod okut"),
            Ekran("İlk açılış", "Başlayalım"),
            Ekran("Ayarlar", "Haftalık hedef"),
            Ekran("İstatistikler", "Son 8 hafta"),
        )
        var sira by mutableIntStateOf(0)
        compose.setContent {
            KitapKaydirTheme(darkTheme = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    when (sira) {
                        0 -> TodayScreen(vm, onStartSession = {}, onOpenBook = {}, onFindBook = {})
                        1 -> DiscoverScreen(vm, onOpenBook = {}, onGoRead = {})
                        2 -> RecommendationsScreen(vm, onOpenBook = {}, onDiscover = {})
                        3 -> LibraryScreen(vm, onOpenBook = {}, onAddBook = {})
                        4 -> BookDetailScreen(vm, bookId = "kurk-mantolu-madonna", onBack = {}, onStartSession = {})
                        5 -> AddBookScreen(vm, onBack = {}, onOpenBook = {})
                        6 -> OnboardingScreen(vm, onDone = {})
                        7 -> SettingsScreen(vm, onBack = {}, onRestartOnboarding = {})
                        else -> StatsScreen(vm, onBack = {})
                    }
                }
            }
        }
        val ihlal = mutableListOf<String>()
        val kucuk = mutableListOf<String>()
        var toplam = 0
        var olculen = 0
        var kismi = 0
        ekranlar.forEachIndexed { i, e ->
            compose.runOnIdle { sira = i }
            compose.waitUntil(10_000) {
                compose.onAllNodesWithText(e.bekle, substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            compose.waitForIdle()
            val dugumler = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
            toplam += dugumler.size
            val d = compose.activity.resources.displayMetrics.density
            for (n in dugumler) {
                if (tamGorunur(n)) {
                    olculen++
                    val t = dokunmaAlani(n)
                    if (t == null) {
                        kucuk += "${e.ad}: '${etiket(n)}' dokunma alanı okunamadı"
                    } else if (t.width / d < 47.5f || t.height / d < 47.5f) {
                        kucuk += "${e.ad}: '${etiket(n)}' dokunma alanı %.0f×%.0f dp".format(t.width / d, t.height / d)
                    }
                } else {
                    kismi++
                }
                if (etiket(n) == null) {
                    val r = n.boundsInRoot
                    ihlal += "${e.ad}: etiketsiz tıklanabilir öğe, konum (${r.left.toInt()}, ${r.top.toInt()}) " +
                        "boyut ${n.size.width}×${n.size.height}px, rol ${n.config.getOrNull(SemanticsProperties.Role)}"
                }
            }
        }
        yaz("etiketsiz-tiklanabilir", ihlal, "Denetlenen tıklanabilir öğe: $toplam (9 ekran).")
        yaz("dokunma-hedefi", kucuk, "Ölçülen (tam görünen) öğe: $olculen; kaydırma alanında kısmen görünen, ölçülmeyen: $kismi. Hedef ≥ 48×48 dp.")
        assertTrue("$toplam öğede ${ihlal.size} etiketsiz:\n" + ihlal.joinToString("\n"), ihlal.isEmpty())
        assertTrue("$olculen öğede ${kucuk.size} küçük dokunma alanı:\n" + kucuk.joinToString("\n"), kucuk.isEmpty())
        assertTrue("Dokunma hedefi denetimi en az 60 öğe ölçmeli (ölçülen $olculen)", olculen >= 60)
    }

    // ---- Yazı ölçeği 2.0'da metin taşması (ölçüt 4) ----

    @Test
    fun yaziOlcegi2deMetinTasmasiYok() {
        val bekle = listOf("Okumaya başla", "Okudum", "Başlangıç için", "Küçük Prens", "Kürk Mantolu Madonna", "Barkod okut", "Başlayalım", "Haftalık hedef", "Son 8 hafta")
        val adlar = listOf("Bugün", "Keşfet", "Önerilenler", "Kütüphanem", "Kitap ayrıntısı", "Kitap ekle", "İlk açılış", "Ayarlar", "İstatistikler")
        var sira by mutableIntStateOf(0)
        compose.setContent {
            val yogunluk = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(yogunluk.density, fontScale = 2f)) {
                KitapKaydirTheme(darkTheme = false) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        when (sira) {
                            0 -> TodayScreen(vm, onStartSession = {}, onOpenBook = {}, onFindBook = {})
                            1 -> DiscoverScreen(vm, onOpenBook = {}, onGoRead = {})
                            2 -> RecommendationsScreen(vm, onOpenBook = {}, onDiscover = {})
                            3 -> LibraryScreen(vm, onOpenBook = {}, onAddBook = {})
                            4 -> BookDetailScreen(vm, bookId = "kurk-mantolu-madonna", onBack = {}, onStartSession = {})
                            5 -> AddBookScreen(vm, onBack = {}, onOpenBook = {})
                            6 -> OnboardingScreen(vm, onDone = {})
                            7 -> SettingsScreen(vm, onBack = {}, onRestartOnboarding = {})
                            else -> StatsScreen(vm, onBack = {})
                        }
                    }
                }
            }
        }
        val ihlal = mutableListOf<String>()
        var metin = 0
        adlar.forEachIndexed { i, ad ->
            compose.runOnIdle { sira = i }
            compose.waitUntil(10_000) {
                compose.onAllNodesWithText(bekle[i], substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            compose.waitForIdle()
            compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
                .fetchSemanticsNodes().forEach { n ->
                    val sonuc = mutableListOf<TextLayoutResult>()
                    n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(sonuc)
                    val t = sonuc.firstOrNull() ?: return@forEach
                    metin++
                    if (t.hasVisualOverflow) {
                        ihlal += "$ad: \"${t.layoutInput.text.text.take(40)}\" taşıyor (satır ${t.lineCount}, en çok ${t.layoutInput.maxLines}, " +
                            "genişlik ${t.didOverflowWidth} ${t.multiParagraph.width}>${t.size.width}, yükseklik ${t.didOverflowHeight} " +
                            "${t.multiParagraph.height}>${t.size.height}, kısıt ${t.layoutInput.constraints}, ölçek ${t.layoutInput.density.fontScale})"
                    }
                }
        }
        yaz("yazi-olcegi-2", ihlal, "Yazı ölçeği 2.0, 9 ekran, denetlenen metin: $metin.")
        assertTrue("$metin metinde ${ihlal.size} taşma:\n" + ihlal.joinToString("\n"), ihlal.isEmpty())
    }

    // ---- Kaydırma destesi: TalkBack özel eylemleri (ölçüt 5) ----

    @Test
    fun kaydirmaDestesiOzelEylemlerleKullanilir() {
        val kitaplar = SampleCatalog.books.take(4)
        val kararlar = mutableStateListOf<Pair<String, SwipeDirection>>()
        var acilan: String? = null
        compose.setContent {
            KitapKaydirTheme(darkTheme = false) {
                SwipeDeck(
                    books = kitaplar.drop(kararlar.size),
                    allowVertical = true,
                    onSwiped = { b, d -> kararlar += b.id to d },
                    onOpen = { acilan = it.id },
                    modifier = Modifier.fillMaxSize(),
                    reduceMotion = true,
                )
            }
        }
        compose.waitForIdle()
        fun ustKart(): SemanticsNode = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
            .first { it.config.getOrNull(SemanticsActions.CustomActions) != null }

        val eylemler = ustKart().config[SemanticsActions.CustomActions].map { it.label }
        assertEquals(listOf("Okudum", "Okumak istiyorum", "Emin değilim", "İlgimi çekmedi"), eylemler)

        compose.runOnIdle { ustKart().config[SemanticsActions.OnClick].action?.invoke() }
        assertEquals(kitaplar[0].id, acilan)

        val beklenen = listOf(SwipeDirection.RIGHT, SwipeDirection.UP, SwipeDirection.LEFT)
        val adlar = mapOf(SwipeDirection.RIGHT to "Okudum", SwipeDirection.UP to "Okumak istiyorum", SwipeDirection.LEFT to "İlgimi çekmedi")
        beklenen.forEachIndexed { i, d ->
            compose.runOnIdle {
                ustKart().config[SemanticsActions.CustomActions].first { it.label == adlar[d] }.action()
            }
            compose.waitUntil(5_000) { kararlar.size == i + 1 }
        }
        assertEquals(kitaplar.take(3).map { it.id }.zip(beklenen), kararlar.toList())
        yaz("kaydirma-ozel-eylemler", emptyList(), "Eylemler: ${eylemler.joinToString()}; 3 kart özel eylemle karara bağlandı, 1 kart açıldı.")
    }

    private fun yaz(bolum: String, ihlal: List<String>, not: String = "") {
        val f = File("build/outputs/erisilebilirlik/$bolum.md").apply { parentFile?.mkdirs() }
        f.writeText(
            buildString {
                appendLine("# Erişilebilirlik: $bolum")
                if (not.isNotBlank()) appendLine(not)
                appendLine("İhlal: ${ihlal.size}")
                ihlal.forEach { appendLine("- $it") }
            },
        )
    }
}
