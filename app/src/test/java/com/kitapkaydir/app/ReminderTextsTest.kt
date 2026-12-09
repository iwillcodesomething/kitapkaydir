package com.kitapkaydir.app

import com.kitapkaydir.app.reminder.ReminderTexts
import com.kitapkaydir.app.reminder.Reminders
import com.kitapkaydir.app.ui.L
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** V3 ek ölçüt: ≥ 20 TR + ≥ 20 EN hatırlatma metni; suçlayıcı kelime yok (liste aşağıda). */
class ReminderTextsTest {

    private val book = "Kürk Mantolu Madonna"

    /** Suçlama, kayıp, zorunluluk ve utandırma dili (küçük harfle, alt dize olarak aranır). */
    private val forbiddenTr = listOf(
        "kaçırdın", "kaçırma", "kaybettin", "kaybed", "kaybet", "başarısız", "tembel", "ihmal", "suç", "utan",
        "ayıp", "hayal kırıklığı", "bozdun", "bozul", "sıfırlan", "yine mi", "neden okumadın", "zorunda", "mecbur",
        "ceza", "geride kaldın", "unuttun", "maalesef", "yapmalısın", "okumalısın", "yazık",
    )
    private val forbiddenEn = listOf(
        "missed", "you miss", "lost", "lose", "fail", "lazy", "shame", "guilt", "disappoint", "broke", "behind",
        "should have", "forgot", "penalty", "must", "have to", "why didn't", "again?", "sorry", "neglect",
    )

    @After
    fun reset() {
        L.override = null
    }

    private fun texts(lang: String, title: String?): List<String> {
        L.override = lang
        return ReminderTexts.all(title)
    }

    @Test
    fun `en az 20 turkce ve 20 ingilizce metin vardir`() {
        val tr = texts("tr", book).toSet()
        val en = texts("en", book).toSet()
        assertTrue("TR metin sayısı ${tr.size}", tr.size >= 20)
        assertTrue("EN metin sayısı ${en.size}", en.size >= 20)
        // Kitap biliniyorsa metinlerin bir kısmı kitabın adını kullanır.
        assertTrue(tr.count { book in it } >= 10)
        assertTrue(en.count { book in it } >= 10)
        // Kitap yokken adı geçen metin seçilmez.
        assertTrue(texts("tr", null).none { "%s" in it || "“" in it })
    }

    @Test
    fun `metinler suclayici kelime icermez`() {
        val all = texts("tr", book) + texts("tr", null) + listOf(
            Reminders.weeklySummary(0, 5), Reminders.weeklySummary(3, 5), Reminders.weeklySummary(5, 5),
        )
        all.forEach { msg -> forbiddenTr.forEach { assertTrue("\"$msg\" içinde \"$it\"", it !in msg.lowercase(java.util.Locale.forLanguageTag("tr"))) } }
        L.override = "en"
        val allEn = texts("en", book) + texts("en", null) + listOf(
            Reminders.weeklySummary(0, 5), Reminders.weeklySummary(3, 5), Reminders.weeklySummary(5, 5),
        )
        allEn.forEach { msg -> forbiddenEn.forEach { assertTrue("\"$msg\" içinde \"$it\"", it !in msg.lowercase()) } }
    }

    @Test
    fun `metinler kisa ve gunden gune donusumludur`() {
        L.override = "tr"
        val all = ReminderTexts.all(book)
        assertTrue(all.all { it.length <= 90 })
        val d = LocalDate.of(2026, 1, 5)
        val week = (0 until 7).map { ReminderTexts.pick(d.plusDays(it.toLong()), book) }
        assertEquals(7, week.toSet().size) // bir haftada aynı metin tekrar etmez
    }

    @Test
    fun `metin listesi raporlanir`() {
        val tr = texts("tr", book)
        val en = texts("en", book)
        val sb = StringBuilder("# Hatırlatma metinleri (V3)\n\n")
        sb.appendLine("TR: ${tr.size} metin, EN: ${en.size} metin (kitap adıyla: ${tr.count { book in it }}). Yasaklı kelime listesi: TR ${forbiddenTr.size}, EN ${forbiddenEn.size} — hiçbiri geçmiyor.\n")
        sb.appendLine("| # | Türkçe | English |\n|---|---|---|")
        tr.indices.forEach { sb.appendLine("| ${it + 1} | ${tr[it]} | ${en[it]} |") }
        val dir = File("build/outputs/screenshots").apply { mkdirs() }
        File(dir, "bildirim-metinleri.md").writeText(sb.toString())
        assertEquals(tr.size, en.size)
    }
}
