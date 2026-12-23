package com.kitapkaydir.app

import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.SOURCE_CATALOG
import com.kitapkaydir.app.data.SOURCE_ONLINE
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.domain.Recommender
import com.kitapkaydir.app.domain.Works
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Aynı eserin farklı kayıtları tek eser sayılır (KARARLAR #78). */
class WorksTest {
    private fun book(id: String, title: String, author: String, aliases: String? = null, source: String = SOURCE_CATALOG,
                     series: String? = null, idx: Int? = null, pop: Int = 10) =
        Book(id, title, author, 1950, "roman", 200, null, null, series, idx, false, false, popularity = pop,
            source = source, themes = "", aliases = aliases)

    private val orwell = book("Q208460", "Bin Dokuz Yüz Seksen Dört", "George Orwell", "1984|Nineteen Eighty-Four", pop = 138)
    private val online1984 = book("ol-OL1168007W", "1984", "George Orwell", source = SOURCE_ONLINE, pop = 0)
    private val verne = book("Q183565", "Denizler Altında Yirmi Bin Fersah", "Jules Verne", "Vingt mille lieues sous les mers", pop = 77)
    private val verneKopya = book("ol:OL1099280W", "Ewrmi pin farsakh tēnizlēr altʻěnta sēyahatʻ", "Jules Verne", "Vingt mille lieues sous les mers", pop = 10)
    private val memed1 = book("Q1919989", "İnce Memed I", "Yaşar Kemal", "İnce Memed", series = "İnce Memed", idx = 1)
    private val memed2 = book("Q16956332", "İnce Memed II", "Yaşar Kemal", "İnce Memed", series = "İnce Memed", idx = 2)
    private val henry4 = book("ol:A", "IV. Henry", "William Shakespeare", "Plays")
    private val henry6 = book("ol:B", "VI. Henry", "William Shakespeare", "Plays")
    private val all = listOf(orwell, online1984, verne, verneKopya, memed1, memed2, henry4, henry6)

    @Test
    fun `1984 ile Bin Dokuz Yuz Seksen Dort ayni eserdir`() {
        val c = Works.canonical(all)
        assertEquals("Q208460", c["ol-OL1168007W"])
        assertEquals("Q183565", c["ol:OL1099280W"])
    }

    @Test
    fun `cilt numarasi ve genel takma ad farkli eserleri birlestirmez`() {
        val c = Works.canonical(all)
        assertNull(c["Q16956332"]); assertNull(c["Q1919989"]); assertNull(c["ol:A"]); assertNull(c["ol:B"])
    }

    @Test
    fun `bir kaydi okunan eser oneride ikinci kez cikmaz`() {
        val user = mapOf(online1984.id to UserBook(online1984.id, ReadingStatus.READ.name, 5, updatedAt = 0L),
            verne.id to UserBook(verne.id, ReadingStatus.READ.name, updatedAt = 0L))
        val ids = Recommender.recommend(all, user, earlyHabit = false, seed = 1L, limit = 50).map { it.book.id }
        assertFalse("Q208460" in ids)
        assertFalse("ol:OL1099280W" in ids)
        val deck = Recommender.archiveDeck(all, user, seed = 1L).map { it.id }
        assertFalse("Q208460" in deck); assertFalse("ol:OL1099280W" in deck)
        assertTrue("Q1919989" in ids)
    }

    @Test
    fun `sayaclar ayni eserin iki kaydini tek kitap sayar ve motor onbellegini bozmaz`() {
        val c = Works.canonical(all)
        val okunan = listOf(online1984, orwell, verne, memed1, memed2)
        val tek = Works.tekEser(okunan) { it }
        assertEquals(listOf(online1984, verne, memed1, memed2), tek)
        assertTrue(Works.canonical(all) === c)
        assertEquals(listOf(verne), Works.tekEser(listOf(verne)) { it })
    }
}
