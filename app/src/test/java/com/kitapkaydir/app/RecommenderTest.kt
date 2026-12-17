package com.kitapkaydir.app

import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.Category
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.SampleCatalog
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.domain.Recommender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Arşiv destesi kaynaklı listeleri ve benzer kitap grafiğini (org.json) okur; düz JUnit'te android.jar'ın org.json
// taslağı "not mocked" hatası veriyordu (bddc331'den beri). Test içeriği ve beklentiler değişmedi.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class RecommenderTest {

    private val books = SampleCatalog.books

    private fun status(id: String, s: ReadingStatus) = id to UserBook(bookId = id, status = s.name, updatedAt = 0)

    @Test
    fun `ornek katalogda kimlikler benzersizdir ve tumu ornek olarak isaretlidir`() {
        assertEquals(books.size, books.map { it.id }.toSet().size)
        assertTrue(books.all { it.isSample })
        assertTrue(books.all { it.description == null && it.pages == null })
    }

    @Test
    fun `serinin ilk kitabi okunduysa arsiv destesinde devami ilk siraya gelir`() {
        val user = mapOf(status("hp-felsefe-tasi", ReadingStatus.READ))
        val deck = Recommender.archiveDeck(books, user, seed = 1)
        assertEquals("hp-sirlar-odasi", deck.first().id)
    }

    @Test
    fun `okunmadigi soylenen serinin devami arsiv destesinde gosterilmez`() {
        val user = mapOf(status("yuzuk-kardesligi", ReadingStatus.NOT_READ))
        val deck = Recommender.archiveDeck(books, user, seed = 1).map { it.id }
        assertFalse("iki-kule" in deck)
        assertFalse("kralin-donusu" in deck)
    }

    @Test
    fun `oneriler okunmus ve listedeki kitaplari icermez ve ayni yazardan en fazla iki tane icerir`() {
        val user = mapOf(
            status("kurk-mantolu-madonna", ReadingStatus.READ),
            status("hobbit", ReadingStatus.WANT),
        )
        val recs = Recommender.recommend(books, user, earlyHabit = true, seed = 7, limit = 50)
        val ids = recs.map { it.book.id }
        assertFalse("kurk-mantolu-madonna" in ids)
        assertFalse("hobbit" in ids)
        assertTrue(recs.groupBy { it.book.author }.values.all { it.size <= 2 })
    }

    @Test
    fun `okunan yazarin diger kitaplari gerekceyle one cikar`() {
        val user = mapOf(status("kurk-mantolu-madonna", ReadingStatus.READ))
        val recs = Recommender.recommend(books, user, earlyHabit = false, seed = 3)
        val top = recs.take(3)
        assertTrue(top.any { it.book.author == "Sabahattin Ali" })
        assertTrue(top.first { it.book.author == "Sabahattin Ali" }.reason.contains("Sabahattin Ali"))
    }

    @Test
    fun `kesif destesi kategori filtresine uyar ve kaydirilmis kitaplari gostermez`() {
        val user = mapOf(status("dune", ReadingStatus.UNSURE))
        val deck = Recommender.discoverDeck(books, user, Category.BILIMKURGU, earlyHabit = true, seed = 2)
        assertTrue(deck.all { it.book.category == Category.BILIMKURGU.id })
        assertFalse(deck.any { it.book.id == "dune" })
    }

    @Suppress("unused")
    private fun unused(b: Book) = b
}
