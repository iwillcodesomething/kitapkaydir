package com.kitapkaydir.app

import android.app.Application
import com.kitapkaydir.app.data.Category
import com.kitapkaydir.app.data.DataPorter
import com.kitapkaydir.app.data.OnlineCatalog
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.SOURCE_ONLINE
import com.kitapkaydir.app.data.UserBook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OnlineCatalogTest {

    private val sample = """
        {"numFound": 3, "docs": [
          {"key": "/works/OL27448W", "title": "The Lord of the Rings", "author_name": ["J.R.R. Tolkien"],
           "cover_i": 111, "first_publish_year": 1954, "number_of_pages_median": 1193, "edition_count": 250,
           "isbn": ["0618640150"], "subject": ["Fantasy fiction", "Middle Earth (Imaginary place)"],
           "editions": {"docs": [{"title": "Yüzüklerin Efendisi", "language": ["tur"], "cover_i": 222, "isbn": ["9789753421652"]}]}},
          {"key": "/works/OL1W", "title": "Kapaksız Eser", "author_name": ["Biri"], "edition_count": 3},
          {"key": "/works/OL2W", "title": "Yazarsız Eser", "cover_i": 5}
        ]}
    """.trimIndent()

    @Test
    fun `turkce baskinin adi ve kapagi tercih edilir`() {
        val docs = OnlineCatalog.parseDocs(sample)
        assertEquals(3, docs.size)
        val book = OnlineCatalog.toBook(docs[0], Category.FANTASTIK, requireCover = true)
        assertNotNull(book)
        book!!
        assertEquals("ol-OL27448W", book.id)
        assertEquals("Yüzüklerin Efendisi", book.title)
        assertEquals(222L, book.coverId)
        assertEquals(SOURCE_ONLINE, book.source)
        assertEquals("fantastik", book.category)
        // Türk yayınevi ISBN'i (978975) öne alınır.
        assertTrue(book.isbns!!.startsWith("9789753421652"))
        assertTrue(book.popularity > 0)
    }

    @Test
    fun `kalite kapisi kapaksiz ve yazarsiz sonuclari eler`() {
        val docs = OnlineCatalog.parseDocs(sample)
        assertNull(OnlineCatalog.toBook(docs[1], Category.ROMAN, requireCover = true))
        assertNotNull(OnlineCatalog.toBook(docs[1], Category.ROMAN, requireCover = false))
        assertNull(OnlineCatalog.toBook(docs[2], Category.ROMAN, requireCover = false))
    }

    @Test
    fun `durum verilen cevrim ici eser yedege girer ve geri yuklenir`() {
        val book = OnlineCatalog.toBook(OnlineCatalog.parseDocs(sample)[0], Category.FANTASTIK, requireCover = true)!!
        val other = OnlineCatalog.toBook(OnlineCatalog.parseDocs(sample)[1], Category.ROMAN, requireCover = false)!!
        val status = UserBook(bookId = book.id, status = ReadingStatus.READ.name, updatedAt = 1L)
        val json = DataPorter.exportJson(listOf(book, other), listOf(status), emptyList())
        val imported = DataPorter.parseJson(json)
        assertEquals(listOf(book.id), imported.books.map { it.id })
        assertEquals(SOURCE_ONLINE, imported.books.single().source)
    }

    @Test
    fun `katalog guncelleyici gzip ve duz json okur, yeni surumu secer`() {
        val json = """{"version": 202611200900, "books": [{"id": "Q1", "title": "Kitap", "author": "Yazar", "category": "roman"}]}"""
        val plain = com.kitapkaydir.app.data.CatalogUpdater.parseBytes(json.toByteArray())
        val bos = java.io.ByteArrayOutputStream()
        java.util.zip.GZIPOutputStream(bos).use { it.write(json.toByteArray()) }
        val gz = com.kitapkaydir.app.data.CatalogUpdater.parseBytes(bos.toByteArray())
        assertEquals(202611200900L, plain.version)
        assertEquals(plain.books, gz.books)
        val older = plain.copy(version = 1L)
        assertEquals(202611200900L, com.kitapkaydir.app.data.CatalogUpdater.newest(older, null, gz)!!.version)
    }

    @Test
    fun `kategori eserin kendi etiketlerinden belirlenir`() {
        // Bilim kurgu sorgusunda çıkan eski bir deniz romanı Klasik'e gider.
        assertEquals(Category.KLASIK, OnlineCatalog.classify(listOf("Sea stories", "Whaling", "Fiction"), 1851, Category.BILIMKURGU))
        assertEquals(Category.POLISIYE, OnlineCatalog.classify(listOf("Detective and mystery stories", "Fiction"), 1990, Category.ROMAN))
        assertEquals(Category.BILIMKURGU, OnlineCatalog.classify(listOf("Science fiction", "Dystopias"), 1985, Category.BILIMKURGU))
        assertEquals(Category.TURK, OnlineCatalog.classify(listOf("Turkish fiction"), 1930, Category.ROMAN))
        // Tarihî roman Tarih sayılmaz.
        assertEquals(Category.ROMAN, OnlineCatalog.classify(listOf("Historical fiction", "History"), 2005, Category.ROMAN))
        assertEquals(Category.GELISIM, OnlineCatalog.classify(listOf("Self-help techniques", "Habit"), 2018, Category.ROMAN))
    }
}
