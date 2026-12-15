package com.kitapkaydir.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.domain.TurkPop
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** V3.5: Türk okur popülerliği kaynaklı, gömülü katalogla tutarlı ve derleme zamanında üretilmiş (ağ yok). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TurkPopTest {
    private val books by lazy {
        requireNotNull(CatalogInstaller.readAsset(ApplicationProvider.getApplicationContext<Application>())).books
    }

    @Test
    fun `kaynak ve donem dosyada, puanlar katalog eserlerine ait`() {
        val info = TurkPop.info
        assertTrue(info.source, info.source.contains("Vikipedi"))
        assertTrue(info.accessed, info.accessed.matches(Regex("""\d{4}-\d{2}-\d{2}""")))
        assertTrue(info.period, info.period.isNotBlank())
        // Kataloğun Wikidata kimlikli eserlerinin önemli bir kısmının Türkçe maddesi var; puan 0–60 aralığında.
        val scored = books.mapNotNull { b -> TurkPop.of(b.id)?.let { b to it } }
        assertTrue("puanlı eser ${scored.size}", scored.size >= 1000)
        assertTrue(scored.all { it.second in 0..60 })
        assertTrue(books.filter { !it.id.startsWith("Q") }.none { TurkPop.of(it.id) != null })
    }
}
