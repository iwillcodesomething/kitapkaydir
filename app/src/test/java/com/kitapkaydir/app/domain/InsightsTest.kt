package com.kitapkaydir.app.domain

import com.kitapkaydir.app.domain.Insights.BookInfo
import com.kitapkaydir.app.domain.Insights.Period
import com.kitapkaydir.app.domain.Insights.Session
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** V7 ölçüt 1 ve 2: içgörü hesapları elle kurulmuş senaryolarda birebir, büyük veride hızlı (saf JVM). */
class InsightsTest {

    private val ist = ZoneId.of("Europe/Istanbul")
    private val utc = ZoneId.of("UTC")

    private fun ms(y: Int, m: Int, d: Int, h: Int = 12, min: Int = 0, zone: ZoneId = ist) =
        LocalDateTime.of(y, m, d, h, min).atZone(zone).toInstant().toEpochMilli()

    private val books = listOf(
        BookInfo("a", "Kürk Mantolu Madonna", "Sabahattin Ali", "turk", 160, listOf("ask"), rating = 5),
        BookInfo("b", "Suç ve Ceza", "Dostoyevski", "klasik", 687, listOf("vicdan", "yoksulluk"), rating = 4),
        BookInfo("c", "Küçük Prens", "Saint-Exupéry", "cocuk", 96, listOf("dostluk"), rating = null),
        BookInfo("d", "İçimizdeki Şeytan", "Sabahattin Ali", "turk", null, listOf("ask")),
    ).associateBy { it.id }

    private fun rapor(satir: String) {
        File("build/outputs/screenshots").mkdirs()
        File("build/outputs/screenshots/icgoru-raporu.md").appendText("- $satir\n")
    }

    @Test
    fun `bos veri`() {
        val y = Insights.year(2026, emptyList(), emptyList(), books, ist)
        assertTrue(y.isEmpty)
        assertEquals(0, y.distinctBooks)
        assertNull(y.favourite)
        assertArrayEquals(IntArray(12), y.perMonth)
        val g = Insights.goal(2026, 24, LocalDate.of(2026, 7, 2), emptyList(), books, ist)
        assertEquals(0, g.finished)
        assertEquals(-12, g.ahead) // 24 × 183/365 = 12,03 beklenir
        val c = Insights.calendar(emptyList(), LocalDate.of(2026, 7, 2), ist)
        assertEquals(0, c.longestStreak)
        assertNull(c.bestWeekday)
        assertTrue(Insights.years(emptyList(), emptyList(), ist).isEmpty())
        rapor("Senaryo boş: özet boş, hedef 24'te 2 Temmuz'da 12 geride, takvim boş")
    }

    @Test
    fun `tek gun`() {
        val s = listOf(Session(ms(2026, 3, 10, 21, 30), 25, 18))
        val p = listOf(Period("a", ms(2026, 3, 10, 21, 0), ms(2026, 3, 10, 23, 0)))
        val y = Insights.year(2026, p, s, books, ist)
        assertEquals(1, y.finished.size)
        assertEquals(1, y.finished[0].days)
        assertEquals(160, y.pages)
        assertEquals(25, y.minutes)
        assertEquals(1, y.readingDays)
        assertEquals(1, y.longestStreak)
        assertEquals(1, y.perMonth[2])
        assertEquals("a", y.favourite?.book?.id)
        assertEquals("a", y.fastest?.book?.id)
        val c = Insights.calendar(s, LocalDate.of(2026, 3, 12), ist)
        assertEquals(mapOf(LocalDate.of(2026, 3, 10) to 25), c.minutes)
        assertEquals(DayOfWeek.TUESDAY, c.bestWeekday)
        assertEquals(21, c.bestHour)
        rapor("Senaryo tek gün: 1 kitap, 160 sayfa, 25 dk, seri 1, en verimli Salı 21:00")
    }

    @Test
    fun `sayfasi bilinmeyen kitapta oturum sayfasi esas`() {
        val p = listOf(Period("d", ms(2026, 5, 1), ms(2026, 5, 3)))
        val s = listOf(Session(ms(2026, 5, 1), 30, 40), Session(ms(2026, 5, 2), 30, 35))
        assertEquals(75, Insights.year(2026, p, s, books, ist).pages)
        // Sayfası bilinen kitapta kitabın sayfası (oturumda daha az kaydedildiyse).
        assertEquals(160, Insights.year(2026, listOf(Period("a", ms(2026, 5, 1), ms(2026, 5, 3))), s, books, ist).pages)
        rapor("Sayfa: sayfası bilinmeyen kitapta oturumlarda kaydedilen 75 sayfa; bilinen kitapta 160")
    }

    @Test
    fun `yil donumu ve saat dilimi`() {
        // 31 Aralık 2025 23:30 İstanbul = 20:30 UTC → 2025. 1 Ocak 2026 01:30 İstanbul = 31 Aralık 22:30 UTC.
        val p = listOf(
            Period("a", ms(2025, 12, 20), ms(2025, 12, 31, 23, 30)),
            Period("b", ms(2025, 12, 25), ms(2026, 1, 1, 1, 30)),
        )
        val y25 = Insights.year(2025, p, emptyList(), books, ist)
        val y26 = Insights.year(2026, p, emptyList(), books, ist)
        assertEquals(listOf("a"), y25.finished.map { it.book.id })
        assertEquals(listOf("b"), y26.finished.map { it.book.id })
        assertEquals(8, y26.finished[0].days) // 25 Aralık – 1 Ocak, iki uç dahil
        // Aynı anlar UTC'de: ikisi de 2025.
        assertEquals(listOf("a", "b"), Insights.year(2025, p, emptyList(), books, utc).finished.map { it.book.id })
        assertEquals(listOf(2026, 2025), Insights.years(p, emptyList(), ist))
        // Oturum günü de yerel gün: 1 Ocak 00:10 İstanbul oturumu 2026'ya yazılır.
        val s = listOf(Session(ms(2026, 1, 1, 0, 10), 30, 10))
        assertEquals(30, Insights.year(2026, emptyList(), s, books, ist).minutes)
        assertEquals(0, Insights.year(2026, emptyList(), s, books, utc).minutes)
        rapor("Senaryo yıl dönümü ve saat dilimi: 31 Aralık 23:30 → 2025, 1 Ocak 01:30 → 2026 (İstanbul); UTC'de ikisi de 2025")
    }

    @Test
    fun `artik yil`() {
        val p = listOf(Period("c", ms(2028, 2, 28), ms(2028, 2, 29)))
        val y = Insights.year(2028, p, emptyList(), books, ist)
        assertEquals(LocalDate.of(2028, 2, 29), y.finished[0].finishedOn)
        assertEquals(2, y.finished[0].days)
        assertEquals(1, y.perMonth[1])
        // 29 Şubat'ta 366 günlük yılın 60. günü: 12 × 60/366.
        val g = Insights.goal(2028, 12, LocalDate.of(2028, 2, 29), p, books, ist)
        assertEquals(12 * 60 / 366.0, g.expected, 1e-9)
        assertEquals(-1, g.ahead) // 1 bitti, 1,97 bekleniyordu
        val g2 = Insights.goal(2028, 12, LocalDate.of(2028, 12, 31), p, books, ist)
        assertEquals(12.0, g2.expected, 1e-9)
        // Seri artık günü atlamaz.
        val s = (27..29).map { Session(ms(2028, 2, it), 10, 5) } + Session(ms(2028, 3, 1), 10, 5)
        assertEquals(4, Insights.year(2028, emptyList(), s, books, ist).longestStreak)
        rapor("Senaryo artık yıl: 29 Şubat sayıldı, yılın 60/366'sı, 27 Şubat–1 Mart serisi 4")
    }

    @Test
    fun `yeniden okuma`() {
        val p = listOf(
            Period("a", ms(2026, 1, 3), ms(2026, 1, 9)),
            Period("a", ms(2026, 6, 1), ms(2026, 6, 4)),
            Period("b", ms(2026, 2, 1), ms(2026, 3, 30)),
            Period("c", null, ms(2026, 6, 5)),   // başlangıcı bilinmiyor
            Period("d", ms(2026, 7, 1), null),   // sürüyor: sayılmaz
            Period("b", null, null),
        )
        val y = Insights.year(2026, p, emptyList(), books, ist)
        assertEquals(4, y.finished.size)
        assertEquals(3, y.distinctBooks)
        assertEquals(1, y.rereads)
        assertEquals(160 * 2 + 687 + 96, y.pages)
        assertEquals(listOf("Sabahattin Ali" to 2, "Dostoyevski" to 1, "Saint-Exupéry" to 1), y.authors)
        assertEquals("turk" to 2, y.categories.first())
        assertEquals("a", y.favourite?.book?.id) // en yüksek puan, en son bitirilen
        assertEquals(LocalDate.of(2026, 6, 4), y.favourite?.finishedOn)
        assertEquals("b", y.longest?.book?.id)
        assertEquals("a", y.fastest?.book?.id) // 4 gün
        assertEquals(4, y.fastest?.days)
        assertNull(y.finished.first { it.book.id == "c" }.days)
        assertArrayEquals(intArrayOf(1, 0, 1, 0, 0, 2, 0, 0, 0, 0, 0, 0), y.perMonth)
        val g = Insights.goal(2026, 12, LocalDate.of(2026, 7, 2), p, books, ist)
        assertEquals(4, g.finished)
        assertEquals(-2, g.ahead) // 12 × 183/365 = 6,02
        rapor("Senaryo yeniden okuma: 4 okuma, 3 farklı kitap, 1 yeniden okuma; süren ve tarihsiz okuma sayılmadı")
    }

    @Test
    fun `takvim ve seri`() {
        val today = LocalDate.of(2026, 12, 20) // Pazar
        val s = listOf(
            Session(ms(2026, 12, 14, 8), 20, 10), Session(ms(2026, 12, 15, 8), 30, 10), Session(ms(2026, 12, 16, 8), 10, 5),
            Session(ms(2026, 12, 18, 22), 70, 30), Session(ms(2026, 12, 18, 23), 15, 5),
            Session(ms(2025, 12, 1), 99, 9), // pencere dışı (53 hafta öncesinden eski)
            Session(ms(2026, 12, 19), 0, 0), // boş oturum sayılmaz
        )
        val c = Insights.calendar(s, today, ist)
        assertEquals(LocalDate.of(2025, 12, 15), c.start) // 53 hafta, pazartesiden
        assertEquals(4, c.activeDays)
        assertEquals(85, c.minutes[LocalDate.of(2026, 12, 18)])
        assertEquals(3, c.longestStreak)
        assertEquals(DayOfWeek.FRIDAY, c.bestWeekday)
        assertEquals(22, c.bestHour)
        rapor("Takvim: 53 hafta pazartesiden, 4 etkin gün, en uzun seri 3, en verimli Cuma 22:00; pencere dışı ve boş oturum sayılmadı")
    }

    @Test
    fun `5000 kayit ve 3000 oturumda tum hesaplar 100 ms altinda`() {
        val many = (0 until 5000).associate { i ->
            "k$i" to BookInfo("k$i", "Kitap $i", "Yazar ${i % 400}", listOf("roman", "klasik", "turk", "tarih")[i % 4], 100 + i % 500, listOf("t${i % 30}", "t${i % 7}"), rating = if (i % 3 == 0) 1 + i % 5 else null)
        }
        val base = ms(2022, 1, 1)
        val periods = (0 until 5000).map { i -> Period("k$i", base + i * 30_000_000L, base + i * 30_000_000L + 5 * 86_400_000L) }
        val sessions = (0 until 3000).map { i -> Session(base + i * 50_000_000L, 5 + i % 60, i % 40) }
        val today = LocalDate.of(2026, 12, 20)
        fun all() {
            Insights.years(periods, sessions, ist).forEach { Insights.year(it, periods, sessions, many, ist) }
            Insights.goal(2026, 50, today, periods, many, ist)
            Insights.calendar(sessions, today, ist)
        }
        repeat(5) { all() } // ısınma
        val runs = (0 until 10).map { val t = System.nanoTime(); all(); (System.nanoTime() - t) / 1_000_000.0 }
        val median = runs.sorted()[5]
        val years = Insights.years(periods, sessions, ist)
        rapor("Hız: 5000 kitap/okuma + 3000 oturum, ${years.size} yılın özeti + hedef + takvim: ortanca %.1f ms (10 ölçüm), hedef < 100 ms".format(median))
        assertTrue("ortanca $median ms", median < 100.0)
    }
}
