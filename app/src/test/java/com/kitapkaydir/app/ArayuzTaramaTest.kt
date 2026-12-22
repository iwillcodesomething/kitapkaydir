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
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
        }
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
