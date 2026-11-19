package com.kitapkaydir.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.data.Category
import com.kitapkaydir.app.data.OpenLibraryClient
import com.kitapkaydir.app.data.SOURCE_CATALOG
import com.kitapkaydir.app.ui.foldForSearch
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
class CatalogTest {

    private val sample = """
        {"version": 2026112001, "books": [
          {"id":"Q1","title":"Kürk Mantolu Madonna","author":"Sabahattin Ali","year":1943,"category":"turk",
           "pages":160,"description":"Sabahattin Ali'nin romanı","coverId":12345,"series":null,"seriesIndex":null,
           "easy":true,"popularity":40,"isbns":["9789753638029"]},
          {"id":"Q2","title":"Dune","author":"Frank Herbert","year":1965,"category":"bilimkurgu",
           "pages":null,"description":null,"coverId":999,"easy":false,"popularity":60,"isbns":[]}
        ]}
    """.trimIndent()

    @Test
    fun `katalog json dogru ayristirilir`() {
        val c = CatalogInstaller.parse(sample)
        assertEquals(2026112001L, c.version)
        assertEquals(2, c.books.size)
        val k = c.books[0]
        assertEquals("Kürk Mantolu Madonna", k.title)
        assertEquals(160, k.pages)
        assertEquals(12345L, k.coverId)
        assertEquals("9789753638029", k.isbns)
        assertEquals(SOURCE_CATALOG, k.source)
        assertTrue(k.easyEntry)
        val d = c.books[1]
        assertNull(d.pages)
        assertNull(d.description)
        assertNull(d.isbns)
    }

    @Test
    fun `gomulu katalog varsa gecerlidir`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val catalog = CatalogInstaller.readAsset(context) ?: return // katalog henüz üretilmediyse atlanır
        assertTrue("Katalog boş olmamalı", catalog.books.size > 100)
        assertEquals(catalog.books.size, catalog.books.map { it.id }.toSet().size)
        val ids = Category.entries.map { it.id }.toSet()
        assertTrue(catalog.books.all { it.category in ids && it.title.isNotBlank() && it.author.isNotBlank() })
        assertTrue(catalog.books.all { it.description != null || it.coverId != null })
    }

    @Test
    fun `open library isbn yaniti ayristirilir`() {
        val body = """{"numFound":1,"docs":[{"title":"Simyacı","author_name":["Paulo Coelho"],"cover_i":555,"number_of_pages_median":188,"first_publish_year":1988}]}"""
        val r = OpenLibraryClient.parse(body)
        assertNotNull(r)
        assertEquals("Simyacı", r!!.title)
        assertEquals("Paulo Coelho", r.author)
        assertEquals(188, r.pages)
        assertEquals(555L, r.coverId)
        assertNull(OpenLibraryClient.parse("""{"numFound":0,"docs":[]}"""))
    }

    @Test
    fun `isbn normallestirme`() {
        assertEquals("9789753638029", OpenLibraryClient.normalizeIsbn("978-975-363-802-9"))
        assertNull(OpenLibraryClient.normalizeIsbn("12345"))
    }

    @Test
    fun `turkce arama anahtari`() {
        assertEquals("icimizdeki seytan", "İçimizdeki Şeytan".foldForSearch())
        assertEquals("kurk mantolu", "KÜRK MANTOLU".foldForSearch())
        assertTrue("Kürk Mantolu Madonna".foldForSearch().contains("kurk"))
    }
}
