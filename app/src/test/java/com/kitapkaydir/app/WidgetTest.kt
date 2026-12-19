package com.kitapkaydir.app

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.glance.appwidget.testing.unit.hasStartActivityClickAction
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.AppDatabase
import com.kitapkaydir.app.data.LibraryRepository
import com.kitapkaydir.app.data.Prefs
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.domain.WidgetState
import com.kitapkaydir.app.ui.AppViewModel
import com.kitapkaydir.app.ui.L
import com.kitapkaydir.app.ui.theme.KitapKaydirTheme
import com.kitapkaydir.app.widget.MediumWidget
import com.kitapkaydir.app.widget.SmallWidget
import com.kitapkaydir.habit.GoalUnit
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.roundToInt

/**
 * V3 ölçüt 4 ve 5: widget önizlemeleri (2 boyut × açık/koyu × TR/EN = 8 görüntü) ve "Oku" → okuma oturumu.
 * Görüntüler Glance'in ürettiği gerçek RemoteViews'tan çizilir (uygulamadaki widget'la aynı kod).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi", application = Application::class)
class WidgetTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val reading = WidgetState(
        streakWeeks = 3, freshWeek = false, readToday = false, goalMet = false,
        remaining = 5, unit = GoalUnit.PAGES, goalProgress = 0.5f,
        bookId = "Q6092439", bookTitle = "Kürk Mantolu Madonna", bookAuthor = "Sabahattin Ali",
        bookPercent = 36, currentPage = 64, totalPages = 176, coverColor = 0xFF8E5A3CL,
    )

    data class Render(val name: String, val texts: List<String>, val colors: Int, val bgLuma: Double)

    companion object {
        private val SMALL = DpSize(180.dp, 80.dp)
        private val MEDIUM = DpSize(360.dp, 170.dp)
        private val renders = ArrayList<Render>()

        @JvmStatic
        @AfterClass
        fun report() {
            if (renders.isEmpty()) return
            val sb = StringBuilder("# Widget önizlemeleri (V3)\n\n")
            sb.appendLine("Glance RemoteViews → Robolectric çizimi. Ölçüt 4: 2 boyut × açık/koyu × TR/EN = 8 görüntü.\n")
            sb.appendLine("| Görüntü | Metinler | Renk sayısı | Zemin parlaklığı | Durum |\n|---|---|---|---|---|")
            renders.forEach { r -> sb.appendLine("| ${r.name}.png | ${r.texts.joinToString(" · ")} | ${r.colors} | ${"%.2f".format(r.bgLuma)} | ✅ |") }
            File("build/outputs/screenshots").mkdirs()
            File("build/outputs/screenshots/widget-raporu.md").writeText(sb.toString())
        }
    }

    @After
    fun reset() {
        L.override = null
        RuntimeEnvironment.setQualifiers("+notnight")
    }

    private fun collectTexts(v: View, out: MutableList<String>) {
        if (v is TextView && v.visibility == View.VISIBLE && v.text.isNotBlank()) out += v.text.toString()
        if (v is ViewGroup) for (i in 0 until v.childCount) collectTexts(v.getChildAt(i), out)
    }

    private fun luma(c: Int): Double {
        val r = (c shr 16 and 0xFF) / 255.0
        val g = (c shr 8 and 0xFF) / 255.0
        val b = (c and 0xFF) / 255.0
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    private fun render(name: String, size: DpSize, dark: Boolean, lang: String, content: @Composable () -> Unit): Render {
        L.override = lang
        RuntimeEnvironment.setQualifiers(if (dark) "+night" else "+notnight")
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val remoteViews = runBlocking { GlanceRemoteViews().compose(ctx, size) { content() }.remoteViews }
        val parent = FrameLayout(ctx)
        val view = remoteViews.apply(ctx, parent)
        val density = ctx.resources.displayMetrics.density
        val w = (size.width.value * density).roundToInt()
        val h = (size.height.value * density).roundToInt()
        parent.addView(view, FrameLayout.LayoutParams(w, h))
        parent.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        parent.layout(0, 0, w, h)
        val pad = (16 * density).roundToInt()
        val bmp = Bitmap.createBitmap(w + 2 * pad, h + 2 * pad, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(if (dark) 0xFF30363B.toInt() else 0xFFC9D6DF.toInt()) // ana ekran duvar kâğıdı yerine düz zemin
        canvas.translate(pad.toFloat(), pad.toFloat())
        parent.draw(canvas)
        File("build/outputs/screenshots").mkdirs()
        File("build/outputs/screenshots/$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val texts = ArrayList<String>().also { collectTexts(view, it) }
        val colors = HashSet<Int>()
        for (x in 0 until bmp.width step 4) for (y in 0 until bmp.height step 4) colors += bmp.getPixel(x, y)
        // Widget zemini: sol kenara yakın, metin olmayan bir nokta (orta widget'ta kapak solda olduğundan alt kenar).
        val bg = bmp.getPixel(pad + (w * 0.5).roundToInt(), pad + h - (6 * density).roundToInt())
        val r = Render(name, texts, colors.size, luma(bg))
        renders += r
        // Ölçüt 4: hatasız çizim — boş değil, metinler yerinde, açık/koyu tema doğru.
        assertTrue("$name: görüntü tek renk (${colors.size})", colors.size > 20)
        if (dark) assertTrue("$name koyu zemin değil (${r.bgLuma})", r.bgLuma < 0.35) else assertTrue("$name açık zemin değil (${r.bgLuma})", r.bgLuma > 0.75)
        return r
    }

    private fun small(name: String, dark: Boolean, lang: String) =
        render(name, SMALL, dark, lang) { SmallWidget(reading) }.also { r ->
            val want = if (lang == "tr") listOf("3 hafta", "5 sayfa kaldı") else listOf("3 weeks", "5 pages to go")
            want.forEach { assertTrue("${r.name}: \"$it\" yok: ${r.texts}", r.texts.any { t -> it in t }) }
        }

    private fun medium(name: String, dark: Boolean, lang: String) =
        render(name, MEDIUM, dark, lang) { MediumWidget(reading) }.also { r ->
            val want = listOf("Kürk Mantolu Madonna", "Sabahattin Ali", "KM") +
                if (lang == "tr") listOf("Oku", "Sayfa 64/176", "3 hafta") else listOf("Read", "Page 64/176", "3 weeks")
            want.forEach { assertTrue("${r.name}: \"$it\" yok: ${r.texts}", r.texts.any { t -> it in t }) }
        }

    @Test fun kucukAcikTr() { small("30-widget-kucuk", dark = false, lang = "tr") }
    @Test fun kucukKoyuTr() { small("30-widget-kucuk-koyu", dark = true, lang = "tr") }
    @Test fun kucukAcikEn() { small("30-widget-small-en", dark = false, lang = "en") }
    @Test fun kucukKoyuEn() { small("30-widget-small-en-dark", dark = true, lang = "en") }
    @Test fun ortaAcikTr() { medium("31-widget-orta", dark = false, lang = "tr") }
    @Test fun ortaKoyuTr() { medium("31-widget-orta-koyu", dark = true, lang = "tr") }
    @Test fun ortaAcikEn() { medium("31-widget-medium-en", dark = false, lang = "en") }
    @Test fun ortaKoyuEn() { medium("31-widget-medium-en-dark", dark = true, lang = "en") }

    @Test
    fun `hedef tamamlaninca kucuk widget onay gosterir`() {
        val r = render("30-widget-kucuk-tamam", SMALL, dark = false, lang = "tr") {
            SmallWidget(reading.copy(goalMet = true, readToday = true, remaining = 0))
        }
        assertTrue(r.texts.toString(), r.texts.any { "✓" in it })
    }

    /** Ölçüt 5 (1/2): "Oku" düğmesinin eylemi okuma oturumu Intent'idir. */
    @Test
    fun `oku dugmesi okuma oturumu intentini baslatir`() = runGlanceAppWidgetUnitTest {
        L.override = "tr"
        setAppWidgetSize(MEDIUM)
        setContext(context)
        provideComposable { MediumWidget(reading) }
        onNode(hasText("Oku")).assert(hasStartActivityClickAction(AppLinks.readIntent(context, "Q6092439")))
    }

    /** Ölçüt 5 (2/2): widget'ın Intent'i uygulamada doğrudan okuma oturumu ekranını açar. */
    @Test
    fun `widget intenti okuma oturumu ekranini acar`() {
        L.override = "tr"
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        val prefs = Prefs(app)
        prefs.updateSettings { it.copy(onlineDiscovery = false, onboarded = true) }
        prefs.setWeeklyGoal(5)
        val repo = LibraryRepository(db, prefs)
        runBlocking {
            repo.seedIfEmpty()
            db.userBookDao().upsert(UserBook(bookId = "kurk-mantolu-madonna", status = ReadingStatus.READING.name, currentPage = 64, updatedAt = 1))
        }
        val vm = AppViewModel(repo)
        val intent = AppLinks.readIntent(app, "kurk-mantolu-madonna")
        val route = AppLinks.routeFor(intent)
        assertEquals("session/kurk-mantolu-madonna", route)
        compose.mainClock.autoAdvance = false
        compose.setContent { KitapKaydirTheme { AppRoot(vm, startOnboarding = false, pendingRoute = route) } }
        var found = false
        for (i in 0 until 300) {
            compose.mainClock.advanceTimeByFrame()
            Thread.sleep(20) // Room sorgusu arka planda tamamlansın
            if (compose.onAllNodesWithText("Bitir").fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodesWithText("Kürk Mantolu Madonna").fetchSemanticsNodes().isNotEmpty()
            ) {
                found = true
                break
            }
        }
        assertTrue("okuma oturumu ekranı açılmadı", found)
        assertEquals(null, AppLinks.routeFor(AppLinks.openIntent(app)))
    }
}
