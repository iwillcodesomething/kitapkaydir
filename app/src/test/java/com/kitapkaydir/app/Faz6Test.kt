package com.kitapkaydir.app

import android.app.Application
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.Category
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.SOURCE_CATALOG
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.domain.Recommender
import com.kitapkaydir.app.domain.SchoolClassics
import com.kitapkaydir.app.domain.Taste
import com.kitapkaydir.app.ui.L
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Faz 6: test kullanıcısı analizinden çıkan düzeltmeler. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class Faz6Test {

    @Before
    fun setUp() {
        L.override = "tr"
    }

    private fun book(id: String, title: String = id, author: String = "Yazar $id", pages: Int? = 300, themes: String? = "", easy: Boolean = false, cat: Category = Category.ROMAN) = Book(
        id = id, title = title, author = author, year = 1990, category = cat.id, pages = pages, description = null,
        coverId = null, series = null, seriesIndex = null, easyEntry = easy, isSample = false, popularity = 10,
        source = SOURCE_CATALOG, themes = themes,
    )

    private fun ub(id: String, s: ReadingStatus, rating: Int? = null, drop: String? = null) =
        id to UserBook(bookId = id, status = s.name, rating = rating, dropReason = drop, updatedAt = 0)

    @Test
    fun `kesfette ilgimi cekmedi temayi geri iter ve onerilmez`() {
        val books = listOf(book("a", themes = "korku"), book("b", themes = "korku"), book("c", themes = "korku"), book("d", themes = "ask"))
        val user = mapOf(ub("a", ReadingStatus.NOT_INTERESTED), ub("b", ReadingStatus.NOT_INTERESTED))
        val p = Taste.build(books, user)
        assertTrue(p.avoidedThemes.any { it.first == "korku" })
        val recs = Recommender.recommend(books, user, earlyHabit = false, seed = 1)
        assertFalse(recs.any { it.book.id == "a" || it.book.id == "b" })
        assertEquals("d", recs.first().book.id)
    }

    @Test
    fun `cok uzun diye birakilan kitaptan sonra uzun kitaplar geri itilir`() {
        val books = listOf(book("uzun", pages = 600), book("kisa", pages = 220), book("dev", pages = 900))
        val user = mapOf(ub("uzun", ReadingStatus.DROPPED, drop = "Çok uzun"))
        val p = Taste.build(books, user)
        assertEquals(600, p.tooLongFrom)
        val recs = Recommender.recommend(books, user, earlyHabit = false, seed = 1)
        assertEquals("kisa", recs.first().book.id)
    }

    @Test
    fun `fazla zor diye birakildiysa kolay kitaplar one alinir`() {
        val books = listOf(book("zor", themes = "felsefe"), book("kolay", easy = true), book("normal"))
        val user = mapOf(ub("zor", ReadingStatus.DROPPED, drop = "Fazla zor"))
        assertTrue(Taste.build(books, user).prefersEasy)
        assertEquals("kolay", Recommender.recommend(books, user, earlyHabit = false, seed = 1).first().book.id)
    }

    @Test
    fun `okul klasikleri taninir ve okumus olabileceklerinde one cikar`() {
        val cali = book("q1", title = "Çalıkuşu", author = "Reşat Nuri Güntekin")
        val other = book("q2", title = "Başka Bir Roman", author = "Biri")
        assertTrue(SchoolClassics.contains(cali))
        assertFalse(SchoolClassics.contains(other))
        // Aynı adlı ama farklı yazarlı eser eşleşmez.
        assertFalse(SchoolClassics.contains(book("q3", title = "Çalıkuşu", author = "Başkası")))
        assertEquals("q1", Recommender.archiveDeck(listOf(other, cali), emptyMap(), seed = 1).first().id)
    }

    @Test
    fun `buna benzer kitaplar ortak tema ve yazara gore`() {
        val target = book("t", author = "Orwell", themes = "distopya|siyaset")
        val books = listOf(
            target,
            book("x", themes = "distopya|siyaset|toplum"),
            book("y", author = "Orwell", themes = "toplum"),
            book("z", themes = "ask"),
        )
        val sim = Recommender.similar(target, books, emptyMap())
        assertEquals("x", sim.first().book.id)
        assertTrue(sim.first().reason.contains("distopya"))
        assertTrue(sim.any { it.book.id == "y" && it.reason == "Aynı yazardan" })
        assertFalse(sim.any { it.book.id == "z" })
    }
}
