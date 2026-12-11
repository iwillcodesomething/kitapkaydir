package com.kitapkaydir.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.domain.SimilarityGraph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Motor v4.1: gömülü benzer kitap grafiği uygulamada yüklenir ve katalogla tutarlıdır (üretim kuralları Python testinde). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SimilarityGraphTest {
    private val books by lazy {
        requireNotNull(CatalogInstaller.readAsset(ApplicationProvider.getApplicationContext<Application>())).books
    }

    @Test
    fun `grafik yuklenir ve komsular katalogda`() {
        assertFalse(SimilarityGraph.isEmpty())
        val byId = books.associateBy { it.id }
        var withNeighbors = 0
        for (b in books) {
            val nb = SimilarityGraph.of(b.id)
            if (nb.isEmpty()) continue
            withNeighbors++
            assertTrue("en çok 30 komşu: ${b.id}", nb.size <= 30)
            for (n in nb) {
                val other = requireNotNull(byId[n.id]) { "katalogda olmayan komşu ${n.id}" }
                assertTrue("kendine komşu: ${b.id}", n.id != b.id)
                assertTrue("aynı yazar komşu: ${b.id} ~ ${n.id}", other.author != b.author)
                assertTrue("benzerlik (0, 1]: ${n.sim}", n.sim > 0.0 && n.sim <= 1.0)
                assertEquals(n.sim, SimilarityGraph.sim(n.id, b.id)!!, 0.0)
            }
            assertEquals(nb.map { it.sim }.sortedDescending(), nb.map { it.sim })
        }
        // Gözlenen kapsam 2708 / 3458; katalog yenilenince düşerse grafik üretimi bozulmuş demektir.
        assertTrue("komşusu olan eser: $withNeighbors", withNeighbors >= books.size / 2)
    }
}
