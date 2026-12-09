package com.kitapkaydir.app

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.AppDatabase
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.data.LibraryRepository
import com.kitapkaydir.app.data.Prefs
import com.kitapkaydir.app.data.ReadingSession
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.domain.HabitLoop
import com.kitapkaydir.app.reminder.Reminders
import com.kitapkaydir.app.share.SummaryImage
import com.kitapkaydir.app.ui.L
import com.kitapkaydir.app.widget.MediumWidget
import com.kitapkaydir.app.widget.SmallWidget
import com.kitapkaydir.habit.HabitEngine
import com.kitapkaydir.habit.HabitMoments
import com.kitapkaydir.habit.ReminderPolicy
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.IOException
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.CopyOnWriteArrayList

/**
 * V3 ölçüt 6: ağ kapalıyken tüm V3 özellikleri çalışır. Tüm HTTP(S) bağlantıları reddedilir (ProxySelector);
 * V3 işlemleri sırasında hiç bağlantı denemesi olmamalıdır. Saat sabittir.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi", application = Application::class)
class OfflineV3Test {

    private val attempts = CopyOnWriteArrayList<String>()
    private var previous: ProxySelector? = null
    private val zone = ZoneId.systemDefault()
    private val book = "Q6092439"
    private val monday = LocalDate.of(2026, 12, 7)
    private val rows = ArrayList<Pair<String, String>>()

    @Before
    fun offline() {
        previous = ProxySelector.getDefault()
        ProxySelector.setDefault(object : ProxySelector() {
            override fun select(uri: URI): List<Proxy> {
                attempts += uri.toString()
                throw IllegalStateException("Ağ kapalı: $uri")
            }

            override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) = Unit
        })
    }

    @After
    fun restore() {
        ProxySelector.setDefault(previous)
        L.override = null
    }

    private fun clockAt(t: LocalDateTime): Clock = Clock.fixed(t.atZone(zone).toInstant(), zone)

    private fun step(name: String, block: () -> String) {
        val before = attempts.size
        val detail = block()
        assertEquals("$name sırasında ağ denemesi: ${attempts.drop(before)}", before, attempts.size)
        rows += name to detail
    }

    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    @Test
    fun `ag kapaliyken v3 ozellikleri calisir`() {
        L.override = "tr"
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        val prefs = Prefs(app)
        // Keşfet'in çevrim içi taraması açık bırakılır (varsayılan); ağ zaten kapalı.
        prefs.updateSettings { it.copy(onboarded = true, momentMinutes = 21 * 60) }
        prefs.setWeeklyGoal(5)
        val now = monday.atTime(20, 30)
        val clock = clockAt(now)
        val repo = LibraryRepository(db, prefs, clock)
        runBlocking {
            repo.installCatalog { CatalogInstaller.readAsset(app) }
            db.userBookDao().upsert(UserBook(bookId = book, status = ReadingStatus.READING.name, currentPage = 64, updatedAt = 1))
            var page = 20
            for (w in 1..3) for (d in 0 until 5) {
                val day = monday.minusWeeks(w.toLong()).plusDays(d.toLong())
                val start = day.atTime(21, 0).atZone(zone).toInstant().toEpochMilli()
                page += 3
                db.sessionDao().insert(ReadingSession(bookId = book, startedAt = start, endedAt = start + 15 * 60_000L, minutes = 15, pagesRead = 3, endPage = page, note = null, mood = null))
            }
        }

        step("Günlük hedef ve halka") {
            prefs.setDailyGoal(com.kitapkaydir.habit.DailyGoal(10))
            val sessions = runBlocking { repo.allSessions() }
            val days = repo.readingDays(sessions)
            val habit = HabitEngine.compute(days, 5, monday.minusWeeks(3), monday)
            val loop = HabitLoop.state(sessions, days, habit, 5, prefs.dailyGoal.value, prefs.moments.value, emptyList(), monday.minusWeeks(3), monday, zone)
            assertEquals(0f, loop.progress, 0.001f)
            assertEquals(10, loop.remaining)
            "hedef 10 dk, bugün 0/10, seri ${habit.streakWeeks} hafta"
        }

        step("Akıllı hatırlatma (medyan−30, tek bildirim)") {
            val history = runBlocking { Reminders.history(repo, zone) }
            val planned = ReminderPolicy.plannedTime(monday, history, Reminders.config(prefs.settings.value))
            assertEquals(LocalDateTime.of(monday, java.time.LocalTime.of(20, 30)), planned)
            val text = runBlocking { Reminders.runNow(app, repo, clock) }
            assertNotNull(text)
            assertTrue(text!!, "Kürk Mantolu Madonna" in text || text in com.kitapkaydir.app.reminder.ReminderTexts.all(null))
            assertNull("aynı gün ikinci bildirim", runBlocking { Reminders.runNow(app, repo, clock) })
            val nm = app.getSystemService(NotificationManager::class.java)
            assertEquals(1, shadowOf(nm).allNotifications.size)
            "planlanan 20:30; gönderilen: \"$text\"; ikinci deneme engellendi"
        }

        step("Okunan günde bildirim yok") {
            val tue = monday.plusDays(1)
            val start = tue.atTime(7, 30).atZone(zone).toInstant().toEpochMilli()
            runBlocking { db.sessionDao().insert(ReadingSession(bookId = book, startedAt = start, endedAt = start + 600_000, minutes = 10, pagesRead = 4, endPage = 70, note = null, mood = null)) }
            assertNull(runBlocking { Reminders.runNow(app, repo, clockAt(tue.atTime(20, 30))) })
            "salı sabah okundu → 20:30 bildirimi gönderilmedi"
        }

        step("Widget durumu ve çizim") {
            val state = runBlocking { repo.widgetState(monday.plusDays(1)) }
            assertEquals(book, state.bookId)
            assertEquals(3, state.streakWeeks)
            assertTrue(state.goalMet)
            val small = runBlocking { GlanceRemoteViews().compose(app, DpSize(180.dp, 80.dp)) { SmallWidget(state) }.remoteViews }
            val medium = runBlocking { GlanceRemoteViews().compose(app, DpSize(360.dp, 170.dp)) { MediumWidget(state) }.remoteViews }
            small.apply(app, android.widget.FrameLayout(app))
            medium.apply(app, android.widget.FrameLayout(app))
            "seri ${state.streakWeeks} hafta, bugün tamam, kitap %${state.bookPercent}; iki boyut çizildi"
        }

        step("Widget \"Oku\" → okuma oturumu") {
            val route = AppLinks.routeFor(AppLinks.readIntent(app, book))
            assertEquals("session/$book", route)
            route!!
        }

        step("Kaldığın yer: ilerleme ve tahmini bitiş") {
            val sessions = runBlocking { repo.allSessions() }
            val b = runBlocking { repo.readingBooks().first() }
            val est = HabitLoop.estimate(b.book, b.user?.currentPage, sessions, monday.plusDays(1), zone)
            assertNotNull(est)
            assertNotNull(est!!.daysLeft)
            "sayfa ${est.currentPage}/${est.totalPages}, bu hızla ${est.daysLeft} günde biter"
        }

        step("Haftalık özet ve paylaşım görseli") {
            val sessions = runBlocking { repo.allSessions() }
            val days = repo.readingDays(sessions)
            val loop = HabitLoop.state(sessions, days, null, 5, prefs.dailyGoal.value, prefs.moments.value, emptyList(), monday.minusWeeks(3), monday, zone)
            val report = loop.weekly
            assertNotNull(report)
            val file = SummaryImage.save(app, report!!)
            assertTrue(file.length() > 5_000)
            val intent = SummaryImage.shareIntent(app, report)
            assertEquals(android.content.Intent.ACTION_CHOOSER, intent.action)
            "${report.minutes} dk, ${report.pages} sayfa, ${report.readingDays}/5 gün; PNG ${file.length() / 1024} KB; sistem paylaşım sayfası"
        }

        step("Mezuniyet ve geri dönüş") {
            val all = (0 until 66).map { monday.minusDays(it.toLong()) }.toSet()
            val grad = HabitEngine.compute(all, 5, monday.minusDays(65), monday)
            assertTrue(HabitMoments.showGraduation(grad, alreadyCelebrated = false))
            val gap = HabitEngine.compute(setOf(monday.minusDays(10)), 5, monday.minusDays(20), monday)
            assertTrue(HabitMoments.showWelcomeBack(gap, null, monday))
            "66. gün kutlaması ve 10 gün sonra \"tekrar hoş geldin\""
        }

        assertTrue("toplam ağ denemesi: $attempts", attempts.isEmpty())
        val sb = StringBuilder("# Ağ kapalı testi (V3 ölçüt 6)\n\n")
        sb.appendLine("Tüm HTTP(S) bağlantıları reddedildi (ProxySelector). Saat sabit: $now.\n")
        sb.appendLine("| V3 özelliği | Sonuç | Ağ denemesi | Durum |\n|---|---|---|---|")
        rows.forEach { (n, d) -> sb.appendLine("| $n | $d | 0 | ✅ |") }
        sb.appendLine("\nToplam ağ denemesi: ${attempts.size}")
        File("build/outputs/screenshots").mkdirs()
        File("build/outputs/screenshots/ag-kapali-raporu.md").writeText(sb.toString())
    }
}
