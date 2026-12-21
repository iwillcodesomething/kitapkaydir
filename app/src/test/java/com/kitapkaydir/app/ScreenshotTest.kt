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
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.AppDatabase
import com.kitapkaydir.app.data.LibraryRepository
import com.kitapkaydir.app.data.Prefs
import com.kitapkaydir.app.data.ReadingSession
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.SampleCatalog
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.ui.AppViewModel
import com.kitapkaydir.app.ui.L
import com.kitapkaydir.app.ui.screens.AddBookScreen
import com.kitapkaydir.app.ui.screens.OnboardingScreen
import com.kitapkaydir.app.ui.screens.SettingsScreen
import com.kitapkaydir.app.ui.screens.StatsScreen
import com.kitapkaydir.app.ui.screens.BookDetailScreen
import com.kitapkaydir.app.ui.screens.DiscoverScreen
import com.kitapkaydir.app.ui.screens.LibraryScreen
import com.kitapkaydir.app.ui.screens.RecommendationsScreen
import com.kitapkaydir.app.ui.screens.SessionScreen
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import java.time.LocalDate
import java.time.ZoneId

/**
 * Ekran görüntüsü testleri: her ekranı örnek veriyle çizip PNG olarak kaydeder.
 * Çıktı: app/build/outputs/screenshots/. CI bu dosyaları önizleme sürümüne ekler.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi", application = Application::class)
class ScreenshotTest {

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
        // Ekran görüntüleri belirlenimli olsun: testte internetten veri çekilmez.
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
            ub("hp-felsefe-tasi", ReadingStatus.READ, rating = 5)
            ub("dogu-ekspresi", ReadingStatus.READ)
            ub("tutunamayanlar", ReadingStatus.WANT)
            ub("dune", ReadingStatus.WANT)
            ub("anna-karenina", ReadingStatus.UNSURE)
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val monday = today.with(java.time.DayOfWeek.MONDAY)
            var d = monday.minusWeeks(2)
            while (!d.isAfter(today)) {
                if (d != today && d.dayOfWeek.value <= 5) {
                    val start = d.atTime(21, 0).atZone(zone).toInstant().toEpochMilli()
                    db.sessionDao().insert(
                        ReadingSession(
                            bookId = "kurk-mantolu-madonna",
                            startedAt = start,
                            endedAt = start + 20 * 60_000,
                            minutes = 20,
                            pagesRead = 12,
                            endPage = 64,
                            note = "Raif Efendi'nin defterini okumaya başladım",
                            mood = 3,
                        ),
                    )
                }
                d = d.plusDays(1)
            }
            // V6/V7: raf, alıntı ve bu yıl bitirilmiş okumalar (Yılım ve yıllık hedef ekranları için).
            val raf = repo.createShelf("Yaz tatili")!!
            repo.setOnShelf("kucuk-prens", raf, true)
            repo.addQuote("kucuk-prens", "İnsan yalnızca yüreğiyle iyi görebilir. Asıl görülmesi gereken gözle görülmez.", 72)
            val yearStart = LocalDate.of(today.year, 1, 1)
            listOf("kucuk-prens" to 10L, "hayvan-ciftligi" to 40L, "hp-felsefe-tasi" to 70L).forEach { (id, offset) ->
                val start = yearStart.plusDays(offset).atTime(20, 0).atZone(zone).toInstant().toEpochMilli()
                db.libraryDao().insertPeriod(com.kitapkaydir.app.data.ReadingPeriod(bookId = id, startedAt = start, finishedAt = start + 6 * 86_400_000L))
            }
            prefs.setYearlyGoal(12)
        }
        vm = AppViewModel(repo)
    }

    private fun shoot(name: String, waitText: String? = null, dark: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent {
            KitapKaydirTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
            }
        }
        if (waitText != null) {
            compose.waitUntil(10_000) {
                compose.onAllNodesWithText(waitText, substring = true).fetchSemanticsNodes().isNotEmpty()
            }
        }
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

    @Test
    fun bugun() = shoot("01-bugun", waitText = "Okumaya başla") {
        TodayScreen(vm, onStartSession = {}, onOpenBook = {}, onFindBook = {})
    }

    @Test
    fun bugunKoyu() = shoot("02-bugun-koyu", waitText = "Okumaya başla", dark = true) {
        TodayScreen(vm, onStartSession = {}, onOpenBook = {}, onFindBook = {})
    }

    @Test
    fun kesfet() = shoot("03-kesfet", waitText = "Okudum") {
        DiscoverScreen(vm, onOpenBook = {}, onGoRead = {})
    }

    @Test
    fun onerilenler() = shoot("04-onerilenler", waitText = "Başlangıç için") {
        RecommendationsScreen(vm, onOpenBook = {}, onDiscover = {})
    }

    @Test
    fun kutuphanem() = shoot("05-kutuphanem", waitText = "Küçük Prens") {
        LibraryScreen(vm, onOpenBook = {}, onAddBook = {})
    }

    @Test
    fun kitapDetayi() = shoot("06-kitap-detayi", waitText = "Kürk Mantolu Madonna") {
        BookDetailScreen(vm, bookId = "kurk-mantolu-madonna", onBack = {}, onStartSession = {})
    }

    @Test
    fun kitapEkle() = shoot("08-kitap-ekle", waitText = "Barkod okut") {
        AddBookScreen(vm, onBack = {}, onOpenBook = {})
    }

    @Test
    fun ilkAcilis() = shoot("09-ilk-acilis", waitText = "Başlayalım") {
        OnboardingScreen(vm, onDone = {})
    }

    @Test
    fun ayarlar() = shoot("10-ayarlar", waitText = "Haftalık hedef") {
        SettingsScreen(vm, onBack = {}, onRestartOnboarding = {})
    }

    @Test
    fun istatistikler() = shoot("11-istatistikler", waitText = "Son 8 hafta") {
        StatsScreen(vm, onBack = {})
    }

    @Test
    fun yilim() = shoot("14-yilim", waitText = "kitap bitirdin") {
        com.kitapkaydir.app.ui.screens.YearScreen(vm, year = LocalDate.now().year, onBack = {})
    }

    @Test
    fun yilimKoyu() = shoot("15-yilim-koyu", waitText = "kitap bitirdin", dark = true) {
        com.kitapkaydir.app.ui.screens.YearScreen(vm, year = LocalDate.now().year, onBack = {})
    }

    @Test
    fun icgoruKartlari() = shoot("16-istatistik-icgoruler", waitText = "Okuma takvimi") {
        androidx.compose.foundation.layout.Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        ) {
            com.kitapkaydir.app.ui.screens.YearlyGoalCard(vm)
            com.kitapkaydir.app.ui.screens.ReadingCalendarCard(vm)
            com.kitapkaydir.app.ui.screens.YearsCard(vm) {}
        }
    }

    @Test
    fun bugunIngilizce() {
        L.override = "en"
        shoot("12-today-english", waitText = "Start reading") {
            TodayScreen(vm, onStartSession = {}, onOpenBook = {}, onFindBook = {})
        }
    }

    @Test
    fun kesfetIngilizce() {
        L.override = "en"
        shoot("13-discover-english", waitText = "Read it") {
            DiscoverScreen(vm, onOpenBook = {}, onGoRead = {})
        }
    }

    @Test
    fun okumaOturumu() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            KitapKaydirTheme {
                SessionScreen(vm, bookId = "kurk-mantolu-madonna", onClose = {})
            }
        }
        repeat(20) { compose.mainClock.advanceTimeByFrame() }
        save("07-okuma-oturumu")
    }
}
