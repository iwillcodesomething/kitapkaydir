package com.kitapkaydir.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.AppDatabase
import com.kitapkaydir.app.data.LibraryRepository
import com.kitapkaydir.app.data.Prefs
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.ui.AppViewModel
import com.kitapkaydir.app.ui.L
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
 * V4 uyarlanabilir düzen (docs/yol-haritasi/V4.md, kapsam 2): telefonda alt gezinme çubuğu,
 * ≥ 600dp ekranda (Galaxy Tab S10+ yatay 1280×800dp, dikey 800×1280dp) sol gezinme rayı.
 * Tablet ekran görüntüleri app/build/outputs/screenshots/ altına "t-" önekiyle yazılır.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class TabletDuzenTest {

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
            db.userBookDao().upsert(UserBook(bookId = "kurk-mantolu-madonna", status = ReadingStatus.READING.name, currentPage = 64, updatedAt = now))
            db.userBookDao().upsert(UserBook(bookId = "kucuk-prens", status = ReadingStatus.READ.name, rating = 5, updatedAt = now))
        }
        vm = AppViewModel(repo)
    }

    private val sekme = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    /** Dört sekmenin kök içindeki konumları (px). */
    private fun sekmeler(dark: Boolean = false): List<androidx.compose.ui.geometry.Rect> {
        compose.setContent { KitapKaydirTheme(darkTheme = dark) { AppRoot(vm, startOnboarding = false) } }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Okumaya başla", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        return compose.onAllNodes(sekme).fetchSemanticsNodes().map { it.boundsInRoot }
    }

    private fun kaydet(ad: String) {
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val dir = File("build/outputs/screenshots").apply { mkdirs() }
        File(dir, "$ad.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun telefondaAltCubuk() {
        val r = sekmeler()
        val h = compose.activity.window.decorView.height
        assertEquals(4, r.size)
        assertTrue("Sekmeler ekranın altında olmalı: $r", r.all { it.top > h * 0.8f })
        assertEquals("Sekmeler yan yana olmalı", 4, r.map { it.left.toInt() }.distinct().size)
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun tablettaYatayRay() {
        val r = sekmeler()
        val density = compose.activity.resources.displayMetrics.density
        assertEquals(4, r.size)
        assertTrue("Sekmeler solda, rayda olmalı: $r", r.all { it.right / density < 120f })
        assertEquals("Sekmeler alt alta olmalı", 4, r.map { it.top.toInt() }.distinct().size)
        kaydet("t-01-bugun-yatay")
    }

    @Test
    @Config(qualifiers = "w800dp-h1280dp-port-xhdpi")
    fun tablettaDikeyRay() {
        val r = sekmeler(dark = true)
        val density = compose.activity.resources.displayMetrics.density
        assertEquals(4, r.size)
        assertTrue("Sekmeler solda, rayda olmalı: $r", r.all { it.right / density < 120f })
        kaydet("t-02-bugun-dikey-koyu")
    }
}
