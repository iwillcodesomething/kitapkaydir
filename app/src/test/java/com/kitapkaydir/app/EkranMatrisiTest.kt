package com.kitapkaydir.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
import com.kitapkaydir.app.ui.screens.RecommendationsScreen
import com.kitapkaydir.app.ui.screens.SettingsScreen
import com.kitapkaydir.app.ui.screens.StatsScreen
import com.kitapkaydir.app.ui.screens.TodayScreen
import com.kitapkaydir.app.ui.theme.KitapKaydirTheme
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
 * V4 ölçüt 7: ekran görüntüsü matrisi. 8 ana ekran × açık/koyu × Türkçe/İngilizce, telefon (411×891dp) ve
 * tablet (Tab S10+ yatay 1280×800dp) için 2 × 32 = 64 görüntü. Çıktı: app/build/outputs/screenshots/m-*.png
 * (CI önizleme sürümüne ekler; V9 mağaza görselleri buradan üretilir). Her görüntünün boş olmadığı denetlenir.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class EkranMatrisiTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var vm: AppViewModel

    private val ekranlar = listOf("bugun", "kesfet", "onerilenler", "kutuphanem", "kitap-ayrintisi", "kitap-ekle", "ayarlar", "istatistikler")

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

    private fun matris(cihaz: String): Int {
        var durum by mutableIntStateOf(0)
        compose.setContent {
            val d = durum
            val koyu = (d / ekranlar.size) % 2 == 1
            val ingilizce = d / (ekranlar.size * 2) == 1
            L.override = if (ingilizce) "en" else "tr"
            key(d) {
                KitapKaydirTheme(darkTheme = koyu) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        when (d % ekranlar.size) {
                            0 -> TodayScreen(vm, onStartSession = {}, onOpenBook = {}, onFindBook = {})
                            1 -> DiscoverScreen(vm, onOpenBook = {}, onGoRead = {})
                            2 -> RecommendationsScreen(vm, onOpenBook = {}, onDiscover = {})
                            3 -> LibraryScreen(vm, onOpenBook = {}, onAddBook = {})
                            4 -> BookDetailScreen(vm, bookId = "kurk-mantolu-madonna", onBack = {}, onStartSession = {})
                            5 -> AddBookScreen(vm, onBack = {}, onOpenBook = {})
                            6 -> SettingsScreen(vm, onBack = {}, onRestartOnboarding = {})
                            else -> StatsScreen(vm, onBack = {})
                        }
                    }
                }
            }
        }
        val dir = File("build/outputs/screenshots").apply { mkdirs() }
        val metin = SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)
        var yazilan = 0
        val toplam = ekranlar.size * 4
        for (d in 0 until toplam) {
            compose.runOnIdle { durum = d }
            // Ekranın verisi yüklenip en az birkaç metin çizilene kadar bekle.
            compose.waitUntil(10_000) { compose.onAllNodes(metin).fetchSemanticsNodes().size >= 3 }
            compose.waitForIdle()
            val view = compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val tema = if ((d / ekranlar.size) % 2 == 1) "koyu" else "acik"
            val dil = if (d / (ekranlar.size * 2) == 1) "en" else "tr"
            val ad = "m-$cihaz-$tema-$dil-${"%02d".format(d % ekranlar.size + 1)}-${ekranlar[d % ekranlar.size]}"
            // Boş (tek renk) görüntü hata sayılır.
            val renkler = HashSet<Int>()
            for (x in 0 until bitmap.width step 37) for (y in 0 until bitmap.height step 37) renkler += bitmap.getPixel(x, y)
            assertTrue("$ad boş görünüyor (${renkler.size} renk)", renkler.size > 8)
            File(dir, "$ad.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            yazilan++
        }
        L.override = "tr"
        return yazilan
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun telefonMatrisi() = assertEquals(32, matris("telefon"))

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun tabletMatrisi() = assertEquals(32, matris("tablet"))
}
