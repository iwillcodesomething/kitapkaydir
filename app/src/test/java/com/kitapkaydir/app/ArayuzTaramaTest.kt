package com.kitapkaydir.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.AppDatabase
import com.kitapkaydir.app.data.LibraryRepository
import com.kitapkaydir.app.data.Prefs
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.ui.AppViewModel
import com.kitapkaydir.app.ui.L
import com.kitapkaydir.app.ui.screens.AddBookScreen
import com.kitapkaydir.app.ui.screens.BookDetailScreen
import com.kitapkaydir.app.ui.screens.DiscoverScreen
import com.kitapkaydir.app.ui.screens.LibraryScreen
import com.kitapkaydir.app.ui.screens.OnboardingScreen
import com.kitapkaydir.app.ui.screens.RecommendationsScreen
import com.kitapkaydir.app.ui.screens.SettingsScreen
import com.kitapkaydir.app.ui.screens.StatsScreen
import com.kitapkaydir.app.ui.screens.TodayScreen
import com.kitapkaydir.app.ui.theme.KitapKaydirTheme
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Arayüz taraması (Ekrem'in notu 21.12.2026: "estetik durmayan çok yer var"): ilk açılışın her adımını ve ana
 * ekranları dört düzende çizer: telefon (S25+ boyu), küçük telefon, büyük yazı (1,3) ve yatay tablet (Tab S10+).
 * Görüntüler ux-<düzen>-<ekran>.png adıyla önizleme sürümüne yüklenir; taşan/kesilen içerik gözle buradan bulunur.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi", application = Application::class)
class ArayuzTaramaTest {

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
        }
        vm = AppViewModel(repo)
    }

    private val onboardingSteps = listOf(
        "hosgeldin", "yas", "kategoriler", "favoriler", "tarama", "sonuc", "hedef", "an", "izin", "ilk-kitap",
    )

    private fun screens(): List<Pair<String, @Composable () -> Unit>> =
        onboardingSteps.mapIndexed { i, n -> "ilk-${"%02d".format(i)}-$n" to @Composable { OnboardingScreen(vm, onDone = {}, startStep = i) } } +
            listOf(
                "bugun" to @Composable { TodayScreen(vm, onStartSession = {}, onOpenBook = {}, onFindBook = {}) },
                "kesfet" to @Composable { DiscoverScreen(vm, onOpenBook = {}, onGoRead = {}) },
                "onerilenler" to @Composable { RecommendationsScreen(vm, onOpenBook = {}, onDiscover = {}) },
                "kutuphane" to @Composable { LibraryScreen(vm, onOpenBook = {}, onAddBook = {}) },
                "kitap-detayi" to @Composable { BookDetailScreen(vm, bookId = "kurk-mantolu-madonna", onBack = {}, onStartSession = {}) },
                "kitap-ekle" to @Composable { AddBookScreen(vm, onBack = {}, onOpenBook = {}) },
                "ayarlar" to @Composable { SettingsScreen(vm, onBack = {}, onRestartOnboarding = {}) },
                "istatistik" to @Composable { StatsScreen(vm, onBack = {}) },
            )

    private fun scan(device: String, fontScale: Float = 1f) {
        val list = screens()
        var current by mutableStateOf(0)
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                KitapKaydirTheme {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        key(current) { list[current].second() }
                    }
                }
            }
        }
        list.forEachIndexed { i, (name, _) ->
            current = i
            compose.waitForIdle()
            // Room akışları ve kapak çizimi bir sonraki karede gelir.
            repeat(10) { compose.mainClock.advanceTimeByFrame() }
            compose.waitForIdle()
            save("ux-$device-$name")
            denetle(device, name)
        }
        rapor(device)
    }

    // ---- V9.3: otomatik arayüz denetimi (KARARLAR #87) ----

    private val sorunlar = mutableListOf<String>()
    private var metinSayisi = 0
    private var ucNoktali = 0
    private var tiklanabilir = 0

    private fun tumDugumler(): List<SemanticsNode> {
        val kok = compose.onRoot(useUnmergedTree = true).fetchSemanticsNode()
        val out = ArrayList<SemanticsNode>()
        fun gez(n: SemanticsNode) { out += n; n.children.forEach { gez(it) } }
        gez(kok)
        return out
    }

    private fun yatayKaydirmaIcinde(n: SemanticsNode): Boolean {
        var p = n.parent
        while (p != null) {
            if (p.config.getOrNull(SemanticsProperties.HorizontalScrollAxisRange) != null) return true
            p = p.parent
        }
        return false
    }

    /**
     * Kaydırma destesindeki kartlar üst üste durur (alttaki kart üsttekinin arkasında kısmen görünür) ve kart kapağının
     * başlığı kapak boyuna göre ölçeklenir; bunlar kesik metin sayılmaz. Deste kartı = özel eylemli (TalkBack) ata.
     */
    private fun desteKarti(n: SemanticsNode): Boolean {
        var p: SemanticsNode? = n
        while (p != null) {
            if (p.config.getOrNull(SemanticsActions.CustomActions) != null) return true
            if (p.config.getOrNull(SemanticsProperties.TestTag) == "kart-destesi") return true
            p = p.parent
        }
        return false
    }

    /** Metin kısmen görünüyor ve onu kırpan bir kaydırma alanı yok (kaydırınca görünecek metin sorun değil). */
    private fun kapKirpiyor(n: SemanticsNode): Boolean {
        val r = n.boundsInRoot
        if (r.width <= 0f || r.height <= 0f) return false
        val kirpik = r.width < n.size.width - 2f || r.height < n.size.height - 2f
        if (!kirpik) return false
        var p = n.parent
        while (p != null) {
            val c = p.config
            if (c.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null || c.getOrNull(SemanticsProperties.HorizontalScrollAxisRange) != null) return false
            p = p.parent
        }
        return true
    }

    private fun dokunmaAlani(n: SemanticsNode): androidx.compose.ui.geometry.Rect? = runCatching {
        n.javaClass.methods.first { it.name.startsWith("getTouchBoundsInRoot") }.invoke(n) as androidx.compose.ui.geometry.Rect
    }.getOrNull()

    private fun etiket(n: SemanticsNode): String? {
        val c = n.config
        return buildList {
            c.getOrNull(SemanticsProperties.ContentDescription)?.let { addAll(it) }
            c.getOrNull(SemanticsProperties.Text)?.let { t -> addAll(t.map { it.text }) }
            c.getOrNull(SemanticsProperties.EditableText)?.let { add(it.text) }
            c.getOrNull(SemanticsActions.OnClick)?.label?.let { add(it) }
        }.firstOrNull { it.isNotBlank() }
    }

    /**
     * Ekrandaki her metin için: kesik (sığmayan ve üç noktası olmayan metin), bölünmüş kelime (satır sonu bir kelimenin
     * ortasına düşüyor), taşma (yatay kaydırma alanı dışında ekran kenarını aşan metin). Her tam görünen tıklanabilir
     * öğe için: ≥ 48×48 dp dokunma alanı ve okunabilir etiket.
     */
    private fun denetle(device: String, ekran: String) {
        val kok = compose.onRoot(useUnmergedTree = true).fetchSemanticsNode()
        val genislik = kok.size.width
        val d = compose.activity.resources.displayMetrics.density
        for (n in tumDugumler()) {
            val getLayout = n.config.getOrNull(SemanticsActions.GetTextLayoutResult)
            if (getLayout != null) {
                val sonuc = mutableListOf<TextLayoutResult>()
                runCatching { getLayout.action?.invoke(sonuc) }
                val tl = sonuc.firstOrNull()
                if (tl != null) {
                    metinSayisi++
                    val metin = tl.layoutInput.text.text
                    val kisa = metin.replace('\n', ' ').take(40)
                    val noktali = (0 until tl.lineCount).any { tl.isLineEllipsized(it) }
                    if (noktali) ucNoktali++
                    // Kesik: (a) satırlar gizlendi ama üç nokta yok, (b) son satır metnin yüksekliğinden taşıyor, (c) metni
                    // kaydırılmayan bir kap kırpıyor. Yatay taşma ayrıca ölçülmez: Robolectric'te hasVisualOverflow ve
                    // didOverflowWidth hemen her metinde doğru döner (yazı ölçümü farkı); sarılan metinde yatay taşma
                    // ancak bir kelime satıra sığmazsa olur ve o durumu "bölünmüş kelime" denetimi yakalar (KARARLAR #87).
                    val neden = when {
                        tl.multiParagraph.didExceedMaxLines && !noktali -> "satır gizli"
                        tl.lineCount > 0 && tl.getLineBottom(tl.lineCount - 1) > tl.size.height + 2f -> "dikey"
                        kapKirpiyor(n) && !desteKarti(n) -> "kap kırpıyor"
                        else -> null
                    }
                    if (neden != null) sorunlar += "$device/$ekran: kesik metin ($neden) \"$kisa\""
                    for (i in 0 until tl.lineCount - 1) {
                        val son = tl.getLineEnd(i)
                        if (son in 1 until metin.length && metin[son - 1].isLetter() && metin[son].isLetter()) {
                            sorunlar += "$device/$ekran: bölünmüş kelime \"${metin.substring(maxOf(0, son - 12), minOf(metin.length, son + 12)).replace('\n', ' ')}\""
                        }
                    }
                    val r = n.boundsInRoot
                    if (r.width > 0f && (r.right > genislik + 1f || r.left < -1f) && !yatayKaydirmaIcinde(n)) {
                        sorunlar += "$device/$ekran: ekran dışına taşan metin \"$kisa\""
                    }
                }
            }
            if (n.config.getOrNull(SemanticsActions.OnClick) != null) {
                val r = n.boundsInRoot
                val tam = r.width >= n.size.width - 1f && r.height >= n.size.height - 1f && r.width > 0f
                if (tam) {
                    tiklanabilir++
                    val t = dokunmaAlani(n)
                    if (t != null && (t.width / d < 47.5f || t.height / d < 47.5f)) {
                        sorunlar += "$device/$ekran: küçük dokunma alanı '${etiket(n)}' %.0f×%.0f dp".format(t.width / d, t.height / d)
                    }
                    if (etiket(n) == null && n.children.none { etiket(it) != null }) {
                        sorunlar += "$device/$ekran: etiketsiz tıklanabilir öğe (${r.left.toInt()}, ${r.top.toInt()})"
                    }
                }
            }
        }
        // "Ne zaman / nerede" adımı küçük ekranda da kaydırma istememeli (V9.3 ölçütü).
        if (ekran.endsWith("-an")) {
            val kaydirma = tumDugumler().mapNotNull { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) }
            val fazla = kaydirma.maxOfOrNull { it.maxValue() } ?: 0f
            anKaydirma[device] = fazla / d
        }
    }

    private val anKaydirma = linkedMapOf<String, Float>()

    private fun rapor(device: String) {
        val f = File("build/outputs/screenshots/arayuz-raporu-$device.md")
        f.parentFile?.mkdirs()
        f.writeText(
            buildString {
                appendLine("# Arayüz denetimi: $device")
                appendLine("- Metin: $metinSayisi (üç noktayla kısaltılan: $ucNoktali) · tam görünen tıklanabilir: $tiklanabilir")
                appendLine("- \"Ne zaman / nerede\" kaydırma payı: ${anKaydirma[device]?.let { "%.0f dp".format(it) } ?: "ölçülmedi"}")
                appendLine("- Sorun: ${sorunlar.size}")
                sorunlar.forEach { appendLine("  - $it") }
            },
        )
        println(f.readText())
        // V9.3 kabul ölçütleri (KARARLAR #87): her düzende kesik metin, taşma, bölünmüş kelime, küçük dokunma alanı ve
        // etiketsiz düğme 0; "ne zaman / nerede" kaydırma istemez.
        org.junit.Assert.assertTrue("$device: ${sorunlar.size} arayüz sorunu:\n" + sorunlar.joinToString("\n"), sorunlar.isEmpty())
        org.junit.Assert.assertTrue("$device: 'ne zaman / nerede' ${anKaydirma[device]} dp kaydırma istiyor", (anKaydirma[device] ?: 0f) < 1f)
    }

    private fun save(name: String) {
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val dir = File("build/outputs/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun telefon() = scan("telefon")

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun kucukTelefon() = scan("kucuk")

    @Test
    fun buyukYazi() = scan("buyuk-yazi", fontScale = 1.3f)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun tablet() = scan("tablet")
}
