package com.kitapkaydir.app

import android.app.Application
import com.kitapkaydir.app.data.DataPorter
import com.kitapkaydir.app.data.ReadingSession
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.SOURCE_USER
import com.kitapkaydir.app.data.SampleCatalog
import com.kitapkaydir.app.data.Settings
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.reminder.Reminders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class Faz3Test {

    @Test
    fun `hatirlatma bugunku okuma anina ya da ertesi gune kurulur`() {
        val now = LocalDateTime.of(2026, 11, 20, 18, 0)
        assertEquals(Duration.ofHours(3), Reminders.delayUntil(21 * 60, now))
        assertEquals(Duration.ofHours(22), Reminders.delayUntil(16 * 60, now))
    }

    @Test
    fun `hatirlatma mesajlari sucluluk ve kayip dili icermez`() {
        com.kitapkaydir.app.ui.L.override = "tr"
        val forbidden = listOf("kaybed", "kaybet", "unuttun", "seri bozul", "ayıp", "maalesef")
        val s = Settings()
        (0 until 10).forEach { d ->
            val msg = Reminders.message(s, LocalDate.of(2026, 1, 1).plusDays(d.toLong())).lowercase()
            forbidden.forEach { assertFalse("$msg içinde $it", it in msg) }
        }
        listOf(Reminders.weeklySummary(0, 5), Reminders.weeklySummary(3, 5), Reminders.weeklySummary(5, 5)).forEach { msg ->
            forbidden.forEach { assertFalse(it in msg.lowercase()) }
        }
    }

    @Test
    fun `yedek disa ve ice aktarma kayipsizdir`() {
        val user = SampleCatalog.books.first().copy(id = "user-1", title = "Benim Kitabım", source = SOURCE_USER, isSample = false)
        val books = SampleCatalog.books + user
        val statuses = listOf(
            UserBook(bookId = "kurk-mantolu-madonna", status = ReadingStatus.READ.name, rating = 5, note = "Çok sevdim, \"harika\"", updatedAt = 10),
            UserBook(bookId = "user-1", status = ReadingStatus.READING.name, currentPage = 30, updatedAt = 20),
        )
        val sessions = listOf(ReadingSession(bookId = "user-1", startedAt = 100, endedAt = 200, minutes = 15, pagesRead = 10, endPage = 30, note = "Bölüm 2", mood = 3))
        val json = DataPorter.exportJson(books, statuses, sessions)
        val back = DataPorter.parseJson(json)
        assertEquals(1, back.books.size)
        assertEquals("Benim Kitabım", back.books[0].title)
        assertEquals(statuses, back.statuses)
        assertEquals(sessions.map { it.copy(id = 0) }, back.sessions)

        val csv = DataPorter.exportCsv(books, statuses)
        assertTrue(csv.lines().first().startsWith("Kitap,Yazar,Durum"))
        assertTrue(csv.contains("\"Çok sevdim, \"\"harika\"\"\""))
    }

    @Test
    fun `ingilizce arayuz metinleri secilen dile gore gelir`() {
        val l = com.kitapkaydir.app.ui.L
        l.override = "en"
        assertEquals("Read", com.kitapkaydir.app.data.ReadingStatus.READ.label)
        assertEquals("Science fiction", com.kitapkaydir.app.data.Category.BILIMKURGU.label)
        l.override = "tr"
        assertEquals("Okudum", com.kitapkaydir.app.data.ReadingStatus.READ.label)
        assertEquals("Bilim kurgu", com.kitapkaydir.app.data.Category.BILIMKURGU.label)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `yabanci dosya ice aktarilmaz`() {
        DataPorter.parseJson("""{"format":"baska"}""")
    }
}
