package com.kitapkaydir.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.AppDatabase
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.data.LibraryRepository
import com.kitapkaydir.app.data.Prefs
import com.kitapkaydir.app.data.ReadingSession
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.share.SummaryImage
import com.kitapkaydir.app.ui.AppViewModel
import com.kitapkaydir.app.ui.L
import com.kitapkaydir.app.ui.screens.SessionScreen
import com.kitapkaydir.app.ui.screens.TodayScreen
import com.kitapkaydir.app.ui.theme.KitapKaydirTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * V3 ekran görüntüleri: 32 hedef halkası, 33 haftalık özet (+ paylaşım görseli), 34 sayfa tekerleği,
 * 35 tekrar hoş geldin, 36 mezuniyet. Saat sabittir (Clock enjeksiyonu); gerçek kitap verisi (katalog) kullanılır.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi", application = Application::class)
class HabitLoopScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val zone: ZoneId = ZoneId.systemDefault()
    private val book = "Q6092439" // Kürk Mantolu Madonna, 176 sayfa (katalog)

    /** 7 Aralık 2026 pazartesidir. */
    private val monday = LocalDate.of(2026, 12, 7)

    @After
    fun reset() {
        L.override = null
    }

    private fun clockAt(t: LocalDateTime): Clock = Clock.fixed(t.atZone(zone).toInstant(), zone)

    private fun session(db: AppDatabase, day: LocalDate, hour: Int, minutes: Int, pages: Int, endPage: Int) = runBlocking {
        val start = day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
        db.sessionDao().insert(ReadingSession(bookId = book, startedAt = start, endedAt = start + minutes * 60_000L, minutes = minutes, pagesRead = pages, endPage = endPage, note = null, mood = 3))
    }

    /** 16 Kasım'dan itibaren 3 hafta: iki tam hafta (pzt–cuma) + 4 günlük bir hafta; bugün sabah 6 dk. */
    private fun setUp(now: LocalDateTime, history: (AppDatabase) -> Unit = ::defaultHistory): AppViewModel {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val prefs = Prefs(context)
        prefs.setWeeklyGoal(5)
        prefs.updateSettings { it.copy(onlineDiscovery = false, onboarded = true) }
        val repo = LibraryRepository(db, prefs, clockAt(now))
        runBlocking {
            repo.installCatalog { CatalogInstaller.readAsset(context) }
            db.userBookDao().upsert(UserBook(bookId = book, status = ReadingStatus.READING.name, currentPage = 64, updatedAt = 1))
        }
        history(db)
        return AppViewModel(repo)
    }

    private fun defaultHistory(db: AppDatabase) {
        var page = 10
        val start = monday.minusWeeks(3)
        for (w in 0 until 3) for (d in 0 until 5) {
            if (w == 2 && d == 3) continue // geçen hafta perşembe okunmadı
            val minutes = listOf(15, 8, 20, 12, 18)[d]
            val pages = listOf(5, 3, 7, 4, 6)[d] - (if (w == 0) 1 else 0)
            page += pages
            session(db, start.plusWeeks(w.toLong()).plusDays(d.toLong()), 21, minutes, pages, page)
        }
    }

    private fun shoot(name: String, waitText: String, dark: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent {
            KitapKaydirTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
            }
        }
        compose.waitUntil(15_000) { compose.onAllNodesWithText(waitText, substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        save(name)
    }

    private fun save(name: String) {
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val dir = File("build/outputs/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun tuesdayWithMorningRead(): AppViewModel {
        val tue = monday.plusDays(1)
        return setUp(tue.atTime(10, 0)) { db ->
            defaultHistory(db)
            session(db, monday, 21, 14, 6, 70)
            session(db, tue, 8, 6, 3, 73)
        }
    }

    @Test
    fun hedef() {
        L.override = "tr"
        val vm = tuesdayWithMorningRead()
        shoot("32-hedef", "4 dk kaldı") { TodayScreen(vm, onStartSession = {}, onOpenBook = {}, onFindBook = {}) }
        // Tahmini bitiş görünür (kitabın gerçek sayfa sayısıyla).
        assertTrue(compose.onAllNodesWithText("günde biter", substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun hedefKoyu() {
        L.override = "tr"
        val vm = tuesdayWithMorningRead()
        shoot("32-hedef-koyu", "4 dk kaldı", dark = true) { TodayScreen(vm, onStartSession = {}, onOpenBook = {}, onFindBook = {}) }
    }

    @Test
    fun hedefIngilizce() {
        L.override = "en"
        val vm = tuesdayWithMorningRead()
        shoot("32-goal-en", "4 min to go") { TodayScreen(vm, onStartSession = {}, onOpenBook = {}, onFindBook = {}) }
    }

    @Test
    fun haftalikOzet() {
        L.override = "tr"
        val vm = setUp(monday.atTime(10, 0))
        shoot("33-haftalik-ozet", "Geçen haftan") { TodayScreen(vm, onStartSession = {}, onOpenBook = {}, onFindBook = {}) }
        // Geçen hafta 4 gün / hedef 5 → tek öneri: bir gün eklemek. Seri dinlenme günüyle korunur: 3 hafta.
        assertTrue(compose.onAllNodesWithText("bir gün daha", substring = true).fetchSemanticsNodes().isNotEmpty())
        val report = vm.habitLoop.value.weekly
        assertNotNull(report)
        val bmp = SummaryImage.render(report!!)
        File("build/outputs/screenshots/33-paylasim-gorseli.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(report.streakWeeks == 3 && report.readingDays == 4)
    }

    @Test
    fun haftalikOzetKoyu() {
        L.override = "tr"
        val vm = setUp(monday.atTime(10, 0))
        shoot("33-haftalik-ozet-koyu", "Geçen haftan", dark = true) { TodayScreen(vm, onStartSession = {}, onOpenBook = {}, onFindBook = {}) }
    }

    @Test
    fun haftalikOzetIngilizce() {
        L.override = "en"
        val vm = setUp(monday.atTime(10, 0))
        shoot("33-weekly-summary-en", "Your last week") { TodayScreen(vm, onStartSession = {}, onOpenBook = {}, onFindBook = {}) }
        val bmp = SummaryImage.render(vm.habitLoop.value.weekly!!)
        File("build/outputs/screenshots/33-share-image-en.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun sayfaTekerlegi() {
        L.override = "tr"
        val vm = setUp(monday.atTime(21, 30))
        compose.mainClock.autoAdvance = false
        compose.setContent { KitapKaydirTheme { SessionScreen(vm, bookId = book, onClose = {}) } }
        // Kitap kaydı yüklenene kadar (başlık görünene kadar) kareleri ilerlet.
        for (i in 0 until 300) {
            compose.mainClock.advanceTimeByFrame()
            if (compose.onAllNodesWithText("Kürk Mantolu Madonna").fetchSemanticsNodes().isNotEmpty()) break
            Thread.sleep(20)
        }
        compose.onNodeWithText("Bitir").performClick()
        repeat(30) { compose.mainClock.advanceTimeByFrame() }
        assertTrue(compose.onAllNodesWithText("Şimdi kaçıncı sayfadasın", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(compose.onAllNodesWithText("64").fetchSemanticsNodes().isNotEmpty())
        save("34-sayfa-tekerlegi")
    }

    @Test
    fun tekrarHosGeldin() {
        L.override = "tr"
        // Son okuma 4 Aralık cuma; bugün 15 Aralık salı: 11 gün ara.
        val vm = setUp(monday.plusDays(8).atTime(19, 0))
        shoot("35-tekrar-hos-geldin", "Tekrar hoş geldin") { TodayScreen(vm, onStartSession = {}, onOpenBook = {}, onFindBook = {}) }
        assertTrue(compose.onAllNodesWithText("Kaldığın yerden devam", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(compose.onAllNodesWithText("Yeni bir hafta başlat").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun mezuniyet() {
        L.override = "tr"
        val today = monday.plusDays(1)
        val vm = setUp(today.atTime(20, 0)) { db ->
            for (i in 0 until 66) session(db, today.minusDays(65L - i), 21, 10, 3, 10 + i)
        }
        shoot("36-mezuniyet", "mezun oldun") { TodayScreen(vm, onStartSession = {}, onOpenBook = {}, onFindBook = {}) }
    }
}
