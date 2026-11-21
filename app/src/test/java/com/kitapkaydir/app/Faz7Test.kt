package com.kitapkaydir.app

import android.app.Application
import com.kitapkaydir.app.data.Category
import com.kitapkaydir.app.data.OnlineCatalog
import com.kitapkaydir.app.domain.Themes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Faz 7: canlı veri testinde görülen Open Library gürültüsünün temizlenmesi. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class Faz7Test {

    @Test
    fun `kurmaca eser kurgu disi kategoriye konmaz`() {
        // Canlı testte Ulysses "bilim", Büyük Umutlar "tarih" çıkmıştı.
        assertEquals(Category.KLASIK, OnlineCatalog.classify(listOf("Fiction", "Physics", "Dublin (Ireland)"), 1922, Category.ROMAN))
        assertEquals(Category.KLASIK, OnlineCatalog.classify(listOf("History", "Orphans", "Fiction"), 1861, Category.TARIH))
        // Gerçek kurgu dışı eser yine kurgu dışı.
        assertEquals(Category.TARIH, OnlineCatalog.classify(listOf("World history", "Civilization"), 2011, Category.ROMAN))
    }

    @Test
    fun `kurmaca eserde kurgu disi tema olusmaz`() {
        val t = Themes.forSubjects(listOf("Dystopias", "Science", "History", "Fiction"))
        assertEquals("distopya", t.first())
        assertFalse("bilim" in t)
        assertFalse("tarih" in t)
    }

    @Test
    fun `baski adi gurultusu temizlenir`() {
        assertEquals("Tom Amcanin Kulubesi", OnlineCatalog.cleanTitle("Tom Amcanin Kulubesi-Bilgi Y."))
        assertEquals("Katalonyaya Selam", OnlineCatalog.cleanTitle("KATALONYAYA SELAM"))
        assertEquals("1984", OnlineCatalog.cleanTitle("1984"))
        assertEquals("Kürk Mantolu Madonna", OnlineCatalog.cleanTitle("Kürk Mantolu Madonna"))
    }
}
