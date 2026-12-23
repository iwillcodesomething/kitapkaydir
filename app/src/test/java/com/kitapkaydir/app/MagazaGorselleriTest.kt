package com.kitapkaydir.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import com.kitapkaydir.app.ui.AppViewModel
import com.kitapkaydir.app.ui.L
import com.kitapkaydir.app.ui.screens.BookDetailScreen
import com.kitapkaydir.app.ui.screens.DiscoverScreen
import com.kitapkaydir.app.ui.screens.LibraryScreen
import com.kitapkaydir.app.ui.screens.RecommendationsScreen
import com.kitapkaydir.app.ui.screens.TodayScreen
import com.kitapkaydir.app.ui.screens.YearScreen
import com.kitapkaydir.app.ui.theme.KitapKaydirTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/**
 * V9.5 Google Play mağaza görselleri taslağı: 9:16 telefon ekran görüntüleri (1440×2560; Play'in 2:1 en-boy sınırı
 * içinde) Türkçe ve İngilizce, "Yılım" ve raf/alıntı ekranı dahil, ve 1024×500 öne çıkan görsel.
 * Çıktı: build/outputs/screenshots/magaza-<dil>-NN-<ekran>.png. `tools/store/validate.py --gorseller` ölçüleri denetler.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xxxhdpi", application = Application::class)
class MagazaGorselleriTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun ekranlar(vm: AppViewModel): List<Triple<String, String, @Composable () -> Unit>> = listOf(
        Triple("01-bugun", L.t("Okumaya başla", "Start reading"), @Composable { TodayScreen(vm, onStartSession = {}, onOpenBook = {}, onFindBook = {}) }),
        Triple("02-kesfet", L.t("Okudum", "Read"), @Composable { DiscoverScreen(vm, onOpenBook = {}, onGoRead = {}) }),
        Triple("03-onerilenler", L.t("Başlangıç için", "To get started"), @Composable { RecommendationsScreen(vm, onOpenBook = {}, onDiscover = {}) }),
        Triple("04-kutuphanem", L.t("Küçük Prens", "Little Prince"), @Composable { LibraryScreen(vm, onOpenBook = {}, onAddBook = {}) }),
        Triple("05-yilim", L.t("kitap bitirdin", "books"), @Composable { YearScreen(vm, year = LocalDate.now().year, onBack = {}) }),
        Triple("06-raf-ve-alinti", L.t("Alıntılar", "Quotes"), @Composable { BookDetailScreen(vm, bookId = "kucuk-prens", onBack = {}, onStartSession = {}) }),
    )

    private fun cek(dil: String) {
        L.override = dil
        val vm = ornekVeriliViewModel()
        val liste = ekranlar(vm)
        var sira by mutableIntStateOf(0)
        compose.setContent {
            KitapKaydirTheme(darkTheme = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { key(sira) { liste[sira].third() } }
            }
        }
        liste.forEachIndexed { i, (ad, bekle, _) ->
            compose.runOnIdle { sira = i }
            runCatching {
                compose.waitUntil(10_000) { compose.onAllNodesWithText(bekle, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty() }
            }
            compose.waitForIdle()
            val view = compose.activity.window.decorView
            val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            val f = File(File("build/outputs/screenshots").apply { mkdirs() }, "magaza-$dil-$ad.png")
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test
    fun turkce() = cek("tr")

    @Test
    fun ingilizce() = cek("en")

    /** Öne çıkan görsel (1024×500): kâğıt zemin, uygulama adı ve tek cümle; kapak ya da logo taklidi yok. */
    @Test
    fun oneCikanGorsel() {
        for ((dil, slogan) in listOf("tr" to "Okuduklarını kaydır, sıradakini bul.", "en" to "Swipe what you've read, find what's next.")) {
            val bmp = Bitmap.createBitmap(1024, 500, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.drawColor(0xFFFBF6EE.toInt())
            val serif = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1F4E5F.toInt(); textSize = 96f; typeface = serif }
            c.drawText("KitapKaydır", 72f, 250f, p)
            val p2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF5A5E62.toInt(); textSize = 40f; typeface = Typeface.SANS_SERIF }
            c.drawText(slogan, 76f, 330f, p2)
            // Tür renklerinden üç ince sırt (uygulamanın tipografik kapak dilinden).
            listOf(0xFF8C3B2E, 0xFF2F4858, 0xFFD08C2E).forEachIndexed { i, renk ->
                val r = Paint().apply { color = renk.toInt() }
                c.drawRect(820f + i * 52f, 110f, 860f + i * 52f, 390f, r)
            }
            val f = File(File("build/outputs/screenshots").apply { mkdirs() }, "magaza-$dil-one-cikan.png")
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
