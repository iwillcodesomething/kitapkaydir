package com.kitapkaydir.habit

import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * V3 ölçüt 2 ve 3: 60 günlük bildirim simülasyonu. Saat tamamen senaryodan gelir (gerçek zaman yok).
 * Her gün: planlanan saat (önceki günlerin verisiyle) → kullanıcı o saatten önce okuduysa kayıt düşer →
 * bildirim kararı → kullanıcı sonra okuduysa kayıt düşer.
 */
class ReminderSimulationTest {

    data class Sent(val day: Int, val at: LocalDateTime)

    data class SimResult(
        val scenario: Scenario60,
        val sent: List<Sent>,
        val planned: List<LocalDateTime>,
        val readBeforeSend: Int,
        val quietSends: Int,
        val maxPerDay: Int,
        val reductionDays: List<Int>,
        val maxInWindowWhileReduced: Int,
        val readAfterReminder: Int,
        val ignored: Int,
    )

    companion object {
        private val results = LinkedHashMap<String, SimResult>()

        fun simulate(s: Scenario60): SimResult {
            val config = ReminderPolicy.Config(s.fallbackMinutes, s.child)
            val starts = ArrayList<LocalDateTime>()
            val reading = HashSet<LocalDate>()
            val sentDates = HashSet<LocalDate>()
            val sent = ArrayList<Sent>()
            val planned = ArrayList<LocalDateTime>()
            var readBeforeSend = 0
            val reductionDays = ArrayList<Int>()
            var readAfter = 0
            fun history() = ReminderPolicy.History(starts.toList(), reading.toSet(), sentDates.toSet())
            for (d in 0 until Scenarios60.DAYS) {
                val date = Scenarios60.date(d)
                val at = ReminderPolicy.plannedTime(date, history(), config)
                planned += at
                if (ReminderPolicy.reduced(date, history())) reductionDays += d
                val readTime = s.readAt(d)
                fun record() {
                    starts += date.atTime(readTime)
                    reading += date
                }
                val readFirst = readTime != null && readTime.isBefore(at.toLocalTime())
                if (readFirst) record()
                if (ReminderPolicy.decide(at, history(), config) == ReminderPolicy.Decision.Send) {
                    // Bildirim anında o gün okuma kaydı varsa gönderilmiş olmamalı.
                    if (date in reading) readBeforeSend++
                    sentDates += date
                    sent += Sent(d, at)
                    if (readTime != null && !readFirst) readAfter++
                }
                if (readTime != null && !readFirst) record()
            }
            val perDay = sent.groupingBy { it.day }.eachCount()
            val quiet = sent.count { ReminderPolicy.isQuiet(it.at.hour * 60 + it.at.minute, s.child) }
            // Azaltılmış dönemde gönderilen her bildirim için, onunla biten 7 günlük penceredeki bildirim sayısı.
            val sentDays = sent.map { it.day }.toSet()
            val maxWindow = sent.map { it.day }.filter { it in reductionDays }
                .maxOfOrNull { end -> (end - 6..end).count { it in sentDays } } ?: 0
            val ignored = sent.count { s.readAt(it.day) == null }
            return SimResult(s, sent, planned, readBeforeSend, quiet, perDay.values.maxOrNull() ?: 0, reductionDays, maxWindow, readAfter, ignored)
        }

        @JvmStatic
        @AfterClass
        fun writeReport() {
            val dir = System.getProperty("kitapkaydir.reportDir") ?: return
            val sb = StringBuilder()
            sb.appendLine("# Alışkanlık döngüsü raporu (V3)")
            sb.appendLine()
            sb.appendLine("Sabit saatli 60 günlük simülasyon (başlangıç ${Scenarios60.START}, pazartesi). Gerçek zaman kullanılmaz.")
            sb.appendLine()
            sb.appendLine("## Ölçüt 1 — 60 günlük seri senaryoları (core/habit)")
            sb.appendLine()
            sb.appendLine("| Senaryo | Hedef | Okuma günü | Seri gün 59 (beklenen) | Kullanılan dinlenme | Birebir |")
            sb.appendLine("|---|---|---|---|---|---|")
            for (s in Scenarios60.all) {
                val snaps = (0 until Scenarios60.DAYS).map { d ->
                    HabitEngine.compute(Scenarios60.readingDaysUpTo(s, d), s.weeklyGoal, Scenarios60.START, Scenarios60.date(d))
                }
                val same = snaps.map { it.streakWeeks } == s.expectedStreak
                sb.appendLine("| ${s.title} | ${s.weeklyGoal} gün | ${snaps.last().totalReadingDays} | ${snaps.last().streakWeeks} (${s.expectedStreak.last()}) | ${snaps.last().restDaysUsed} | ${if (same) "✅ 60/60 gün" else "❌"} |")
            }
            sb.appendLine()
            sb.appendLine("## Ölçüt 2–3 — Bildirim simülasyonu")
            sb.appendLine()
            sb.appendLine("Kurallar: medyan−30 dk; günde ≤ 1; o gün okunduysa gönderilmez; sessiz saat 22:00–08:00 (7–12: 21:00–08:00); art arda 3 yanıtsız → 7 günde en çok 3.")
            sb.appendLine()
            sb.appendLine("| Senaryo | Yaş | Gönderilen | Günde en çok | Okunmuş günde gönderim | Sessiz saatte | Azaltma başladı (gün) | Azaltmada 7 gün en çok | Bildirimden sonra okunan gün | Durum |")
            sb.appendLine("|---|---|---|---|---|---|---|---|---|---|")
            for (r in results.values) {
                val ok = r.maxPerDay <= 1 && r.readBeforeSend == 0 && r.quietSends == 0 && r.maxInWindowWhileReduced <= 3
                sb.appendLine("| ${r.scenario.title} | ${r.scenario.ageLabel} | ${r.sent.size} | ${r.maxPerDay} | ${r.readBeforeSend} | ${r.quietSends} | ${r.reductionDays.firstOrNull() ?: "—"} | ${if (r.reductionDays.isEmpty()) "—" else r.maxInWindowWhileReduced} | ${r.readAfterReminder} | ${if (ok) "✅" else "❌"} |")
            }
            sb.appendLine()
            sb.appendLine("Planlanan saatler (ilk gün → son gün):")
            for (r in results.values) {
                val times = r.planned.map { it.toLocalTime() }.distinct().joinToString(", ")
                sb.appendLine("- ${r.scenario.key}: $times")
            }
            File(dir).mkdirs()
            File(dir, "aliskanlik-raporu.md").writeText(sb.toString())
        }
    }

    private fun result(s: Scenario60) = results.getOrPut(s.key) { simulate(s) }

    private fun assertRules(s: Scenario60) {
        val r = result(s)
        assertTrue("${s.key}: hiç bildirim yok", r.sent.isNotEmpty())
        assertTrue("${s.key}: bir günde ${r.maxPerDay} bildirim", r.maxPerDay <= 1)
        assertEquals("${s.key}: okunmuş günde bildirim", 0, r.readBeforeSend)
        assertEquals("${s.key}: sessiz saatte bildirim", 0, r.quietSends)
        assertTrue("${s.key}: azaltmada 7 günde ${r.maxInWindowWhileReduced}", r.maxInWindowWhileReduced <= 3)
    }

    @Test fun duzenli() = assertRules(Scenarios60.regular)
    @Test fun aralikli() = assertRules(Scenarios60.intermittent)
    @Test fun birakipDonen() = assertRules(Scenarios60.dropout)
    @Test fun tatil() = assertRules(Scenarios60.holiday)

    @Test
    fun `duzenli okurda bildirim okuma saatinden 30 dk once gelir`() {
        val r = result(Scenarios60.regular)
        assertEquals(LocalTime.of(21, 0), r.planned[0].toLocalTime()) // veri yok: seçilen saat
        assertTrue(r.planned.drop(1).all { it.toLocalTime() == LocalTime.of(20, 30) })
        assertTrue(r.reductionDays.isEmpty()) // hafta sonu 2 yanıtsız, pazartesi okuyor: azaltma yok
    }

    @Test
    fun `cocukta aksam sessiz saati 21de baslar`() {
        assertTrue(ReminderPolicy.isQuiet(21 * 60, child = true))
        assertFalse(ReminderPolicy.isQuiet(21 * 60, child = false))
        assertEquals(20 * 60 + 45, ReminderPolicy.clamp(21 * 60 + 10, child = true))
        assertEquals(21 * 60 + 45, ReminderPolicy.clamp(22 * 60, child = false))
        assertEquals(8 * 60, ReminderPolicy.clamp(6 * 60 + 30, child = false))
        val r = result(Scenarios60.intermittent)
        assertTrue(r.sent.all { it.at.hour * 60 + it.at.minute < 21 * 60 })
    }

    @Test
    fun `gec okuyan gencte saat sessiz saatin oncesine cekilir`() {
        val r = result(Scenarios60.dropout)
        assertTrue(r.planned.all { it.toLocalTime() == LocalTime.of(21, 45) })
    }

    @Test
    fun `sabah okurunda okunan gunlerde bildirim gitmez`() {
        val r = result(Scenarios60.holiday)
        assertTrue(r.planned.drop(1).all { it.toLocalTime() == LocalTime.of(8, 0) })
        // Yalnızca tatil günlerinde gönderilir: perşembe, cuma, cumartesi; sonra azaltma devreye girer.
        assertEquals(listOf(24, 25, 26), r.sent.map { it.day })
        assertEquals(27, r.reductionDays.first())
    }

    /** Ölçüt 3: art arda 3 yanıtsız bildirimden sonra sıklık haftada 3'e düşer. */
    @Test
    fun `uc gun yok sayilinca siklik haftada uce duser`() {
        val r = result(Scenarios60.dropout)
        // Ara cumartesi (gün 19) başlar: 19, 20, 21 yanıtsız → gün 22'den itibaren azaltma.
        assertEquals(listOf(19, 20, 21), r.sent.map { it.day }.filter { it in 19..21 })
        assertEquals(22, r.reductionDays.first())
        val during = r.sent.map { it.day }.filter { it in 22..34 }
        // 13 günlük azaltma döneminde günlük olsaydı 13 bildirim olurdu.
        assertTrue("azaltmada $during", during.size <= 6)
        for (end in during) {
            val window = r.sent.map { it.day }.count { it in (end - 6)..end }
            assertTrue("gün $end biten 7 günde $window bildirim", window <= 3)
        }
        assertTrue(during.zipWithNext().none { (a, b) -> b == a + 1 }) // art arda iki gün yok
        // Dönüşte (gün 35 okuma) azaltma biter.
        assertTrue(r.reductionDays.none { it >= 36 })
    }

    @Test
    fun `azaltma yalnizca yanitsiz bildirimlerle tetiklenir`() {
        val d0 = LocalDate.of(2026, 3, 2)
        val sent = setOf(d0, d0.plusDays(1), d0.plusDays(2))
        val h = ReminderPolicy.History(emptyList(), emptySet(), sent)
        assertEquals(3, ReminderPolicy.consecutiveIgnored(d0.plusDays(3), h))
        assertTrue(ReminderPolicy.reduced(d0.plusDays(3), h))
        // Aynı günlerden birinde okunduysa yanıtsız sayılmaz.
        val h2 = h.copy(readingDays = setOf(d0.plusDays(1)))
        assertEquals(1, ReminderPolicy.consecutiveIgnored(d0.plusDays(3), h2))
        assertFalse(ReminderPolicy.reduced(d0.plusDays(3), h2))
    }

    @Test
    fun `kapaliysa ve okunmussa gonderilmez`() {
        val now = LocalDateTime.of(2026, 3, 2, 20, 30)
        val cfg = ReminderPolicy.Config(21 * 60, child = false)
        val h = ReminderPolicy.History(emptyList(), setOf(now.toLocalDate()), emptySet())
        assertEquals(ReminderPolicy.Decision.Hold(ReminderPolicy.Skip.READ_TODAY), ReminderPolicy.decide(now, h, cfg))
        assertEquals(ReminderPolicy.Decision.Hold(ReminderPolicy.Skip.DISABLED), ReminderPolicy.decide(now, h, cfg.copy(enabled = false)))
        val sentToday = ReminderPolicy.History(emptyList(), emptySet(), setOf(now.toLocalDate()))
        assertEquals(ReminderPolicy.Decision.Hold(ReminderPolicy.Skip.ALREADY_SENT), ReminderPolicy.decide(now, sentToday, cfg))
        val late = LocalDateTime.of(2026, 3, 2, 23, 0)
        assertEquals(ReminderPolicy.Decision.Hold(ReminderPolicy.Skip.QUIET_HOURS), ReminderPolicy.decide(late, ReminderPolicy.History(emptyList(), emptySet(), emptySet()), cfg))
    }

    @Test
    fun `sonraki calisma bugun ya da yarin planlanan saattir`() {
        val cfg = ReminderPolicy.Config(21 * 60, child = false)
        val h = ReminderPolicy.History(emptyList(), emptySet(), emptySet())
        assertEquals(LocalDateTime.of(2026, 3, 2, 21, 0), ReminderPolicy.nextRun(LocalDateTime.of(2026, 3, 2, 12, 0), h, cfg))
        assertEquals(LocalDateTime.of(2026, 3, 3, 21, 0), ReminderPolicy.nextRun(LocalDateTime.of(2026, 3, 2, 21, 5), h, cfg))
    }
}
