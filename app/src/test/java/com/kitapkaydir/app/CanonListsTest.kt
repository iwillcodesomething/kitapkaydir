package com.kitapkaydir.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.domain.CanonLists
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** V3.5: kaynaklı okuma listeleri gömülü katalogla tutarlı; tanınır başlık ve kitle düzeltmesi uygulamada görünür. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CanonListsTest {
    private val books by lazy {
        requireNotNull(CatalogInstaller.readAsset(ApplicationProvider.getApplicationContext<Application>())).books
    }

    @Test
    fun `listeler kaynakli ve uyeleri katalogda`() {
        val ids = books.map { it.id }.toHashSet()
        assertTrue(CanonLists.all.size >= 20)
        for (l in CanonLists.all) {
            assertTrue(l.id, l.source.isNotBlank())
            assertTrue(l.id, l.kind in setOf("okul", "dizi", "odul", "kanon", "cok_satan", "kiyas"))
            assertTrue(l.id, l.members.all { it in ids })
        }
        // Her yaş ve tür: okul, dizi, ödül (bilimkurgu/fantastik/polisiye), kanon ve çok satan listeleri var.
        assertEquals(setOf("okul", "dizi", "odul", "kanon", "cok_satan", "kiyas"), CanonLists.all.map { it.kind }.toSet())
    }

    @Test
    fun `kartta taninir baslik ve shakespeare cocuk kitabi degil`() {
        val byId = books.associateBy { it.id }
        assertEquals("1984", byId.getValue("Q208460").title)
        assertTrue(byId.getValue("Q208460").aliases.orEmpty().split('|').contains("Bin Dokuz Yüz Seksen Dört"))
        assertEquals("Üç Silahşörler", byId.getValue("Q140527").title)
        val plays = books.filter { it.author == "William Shakespeare" && (it.year ?: 9999) < 1900 }
        assertTrue(plays.size > 5)
        assertTrue(plays.filter { it.audience == "cocuk" || it.audience == "genc" || it.category == "cocuk" }.joinToString { it.title },
            plays.none { it.audience == "cocuk" || it.audience == "genc" || it.category == "cocuk" })
    }
}
