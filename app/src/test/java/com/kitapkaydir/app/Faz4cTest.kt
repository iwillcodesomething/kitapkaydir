package com.kitapkaydir.app

import android.app.Application
import com.kitapkaydir.app.cloud.CoReading
import com.kitapkaydir.app.cloud.Groups
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.SampleCatalog
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.domain.CoReadingModel
import com.kitapkaydir.app.domain.Recommender
import com.kitapkaydir.app.ui.L
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class Faz4cTest {

    @After
    fun tearDown() {
        // Sonraki testler uygulamayla gelen Open Library modeliyle çalışsın (aynı Robolectric ortamı paylaşılır).
        CoReadingModel.neighbors = CoReadingModel.bundled
        CoReadingModel.deckNeighbors = CoReadingModel.bundledDeck
    }

    @Test
    fun `es okuma modeli k esigi dusukse kullanilmaz`() {
        val ok = """{"version":1,"minReaders":20,"items":{"a":[["b",0.5]]}}"""
        val weak = """{"version":1,"minReaders":5,"items":{"a":[["b",0.5]]}}"""
        assertEquals(listOf("b" to 0.5), CoReading.parse(ok)["a"])
        assertTrue(CoReading.parse(weak).isEmpty())
    }

    @Test
    fun `es okuma okunan kitabin komsusunu one cikarir ve gerekcesini yazar`() {
        L.override = "tr"
        val books = SampleCatalog.books
        val user = mapOf("kurk-mantolu-madonna" to UserBook(bookId = "kurk-mantolu-madonna", status = ReadingStatus.READ.name, updatedAt = 0))
        CoReadingModel.neighbors = mapOf("kurk-mantolu-madonna" to listOf("ince-memed" to 0.9))
        CoReadingModel.deckNeighbors = CoReadingModel.neighbors
        val recs = Recommender.recommend(books, user, earlyHabit = false, seed = 3)
        val top = recs.first()
        assertEquals("ince-memed", top.book.id)
        assertTrue(top.reason, top.reason.contains("Kürk Mantolu Madonna okuyanlar"))
        // Arşiv destesinde de "okumuş olabileceğin" olarak öne gelir.
        assertEquals("ince-memed", Recommender.archiveDeck(books, user, seed = 3).first().id)
    }

    @Test
    fun `davet kodu karistirilmaz harflerden olusur ve normallesir`() {
        val code = Groups.newCode(Random(42))
        assertEquals(6, code.length)
        assertTrue(code.none { it in "IO01" })
        assertEquals("AB3XYZ", Groups.normalizeCode(" ab3-xyz9 "))
    }

    @Test
    fun `hafta anahtari ISO haftasidir`() {
        assertEquals("2026-W47", Groups.weekKey(LocalDate.of(2026, 11, 20)))
        assertEquals("2026-W01", Groups.weekKey(LocalDate.of(2025, 12, 29)))
    }
}
