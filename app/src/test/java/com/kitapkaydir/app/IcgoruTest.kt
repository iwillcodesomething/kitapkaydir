package com.kitapkaydir.app

import android.app.Application
import android.graphics.Bitmap
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.AppDatabase
import com.kitapkaydir.app.data.LibraryRepository
import com.kitapkaydir.app.data.Prefs
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.domain.Insights
import com.kitapkaydir.app.share.YearImage
import com.kitapkaydir.app.data.themeIds
import com.kitapkaydir.app.ui.L
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.IOException
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.time.LocalDate
import java.time.ZoneId

/** V7 — "Yılım" paylaşım görseli ve ağ kapalıyken içgörüler (docs/yol-haritasi/V7.md ölçüt 3 ve 5). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class IcgoruTest {

    @After
    fun tearDown() {
        L.override = null
    }

    private fun rapor(satir: String) {
        File("build/outputs/screenshots").mkdirs()
        File("build/outputs/screenshots/icgoru-raporu.md").appendText("- $satir\n")
    }

    private fun summary(longNames: Boolean): Insights.YearSummary {
        val zone = ZoneId.of("Europe/Istanbul")
        val title = if (longNames) "Bir Bilim Adamının Romanı: Mustafa İnan ve Dönemin Türkiye'sinde Bilimin Uzun Yolculuğu" else "Kürk Mantolu Madonna"
        val author = if (longNames) "Oğuz Atay ve Uzun Adlı Bir Ortak Yazar Grubunun Tamamı" else "Sabahattin Ali"
        val books = (0 until 40).associate { i ->
            "b$i" to Insights.BookInfo("b$i", "$title $i", author, if (i % 3 == 0) "turk" else "klasik", 100 + i * 37, listOf("ask"), rating = if (i == 7) 5 else 3)
        }
        val periods = (0 until 40).map { i ->
            val start = LocalDate.of(2026, 1, 1).plusDays(i * 8L).atTime(20, 0).atZone(zone).toInstant().toEpochMilli()
            Insights.Period("b$i", start, start + 5 * 86_400_000L)
        }
        val sessions = (0 until 300).map { i ->
            Insights.Session(LocalDate.of(2026, 1, 1).plusDays(i.toLong()).atTime(21, 0).atZone(zone).toInstant().toEpochMilli(), 25 + i % 40, 15)
        }
        return Insights.year(2026, periods, sessions, books, zone)
    }

    @Test
    fun `yilim gorseli dort varyantta uretilir, metin tasmaz`() {
        val width = YearImage.WIDTH - YearImage.PAD * 2
        var count = 0
        for ((lang, long, dark) in listOf(Triple("tr", false, false), Triple("tr", true, true), Triple("en", false, true), Triple("en", true, false))) {
            L.override = lang
            val s = summary(long)
            val bmp = YearImage.render(s, dark)
            assertEquals(YearImage.WIDTH, bmp.width)
            assertEquals(YearImage.HEIGHT, bmp.height)
            YearImage.lastLines.forEach { (line, w) -> assertTrue("'$line' taşıyor: $w > $width", w <= width + 0.5f) }
            // Koyu zemin gerçekten koyu, açık zemin açık.
            val px = bmp.getPixel(5, 5)
            val lum = (0.2126 * ((px shr 16) and 0xFF) + 0.7152 * ((px shr 8) and 0xFF) + 0.0722 * (px and 0xFF)) / 255
            assertTrue("zemin parlaklığı $lum", if (dark) lum < 0.2 else lum > 0.8)
            val name = "yilim-$lang-${if (long) "uzun" else "kisa"}-${if (dark) "koyu" else "acik"}"
            File("build/outputs/screenshots").mkdirs()
            File("build/outputs/screenshots/$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            count++
        }
        rapor("\"Yılım\" görseli: $count/4 varyant üretildi (TR/EN, açık/koyu, kısa ve çok uzun kitap/yazar adı); hiçbir satır taşmadı")
        assertEquals(4, count)
    }

    @Test
    fun `ag kapaliyken icgoruler hesaplanir`() = runBlocking {
        val attempts = mutableListOf<String>()
        val previous = ProxySelector.getDefault()
        ProxySelector.setDefault(object : ProxySelector() {
            override fun select(uri: URI): List<Proxy> {
                attempts += uri.toString()
                throw IllegalStateException("Ağ kapalı: $uri")
            }

            override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) = Unit
        })
        try {
            L.override = "tr"
            val app = ApplicationProvider.getApplicationContext<Application>()
            val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
            val prefs = Prefs(app)
            prefs.updateSettings { it.copy(onlineDiscovery = false) }
            prefs.setYearlyGoal(10)
            val repo = LibraryRepository(db, prefs)
            repo.seedIfEmpty()
            repo.setStatus("kucuk-prens", ReadingStatus.READING)
            repo.setStatus("kucuk-prens", ReadingStatus.READ)
            repo.saveSession("kucuk-prens", System.currentTimeMillis() - 3_600_000L, System.currentTimeMillis() - 1_800_000L, 30, 20, 96, null, null)
            db.userBookDao().upsert(db.userBookDao().get("kucuk-prens")!!.copy(rating = 5))
            // Uygulamadaki girdilerle aynı dönüşüm (AppViewModel.insightInputs), veritabanından.
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val books = db.bookDao().all().associate { b ->
                b.id to Insights.BookInfo(b.id, b.title, b.author, b.category, b.pages, b.themeIds, db.userBookDao().get(b.id)?.rating)
            }
            val periods = repo.allPeriods.first().map { Insights.Period(it.bookId, it.startedAt, it.finishedAt) }
            val sessions = db.sessionDao().all().map { Insights.Session(it.startedAt, it.minutes, it.pagesRead) }
            val goal = Insights.goal(today.year, prefs.yearlyGoal.value, today, periods, books, zone)
            val calendar = Insights.calendar(sessions, today, zone)
            val years = Insights.years(periods, sessions, zone)
            val y = Insights.year(today.year, periods, sessions, books, zone)
            assertEquals(1, goal.finished)
            assertEquals(10, goal.goal)
            assertEquals(listOf(today.year), years)
            assertEquals(1, calendar.activeDays)
            assertEquals("kucuk-prens", y.favourite?.book?.id)
            YearImage.render(y)
            assertTrue("ağ denemesi: $attempts", attempts.isEmpty())
            rapor("Ağ kapalı: yıllık hedef (1/10), takvim, \"Yılım\" özeti ve görseli hesaplandı; ağ denemesi ${attempts.size}")
            db.close()
        } finally {
            ProxySelector.setDefault(previous)
        }
    }
}
