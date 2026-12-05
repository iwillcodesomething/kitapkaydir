package com.kitapkaydir.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.data.Category
import com.kitapkaydir.app.domain.Search
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CatalogQualityTest {
    @Test
    fun `katalog kalite kapilari`() {
        val books = requireNotNull(CatalogInstaller.readAsset(ApplicationProvider.getApplicationContext<Application>())).books
        val duplicates = maxOf(
            books.size - books.map { it.id }.toSet().size,
            books.size - books.map { Search.fold(it.title) to Search.fold(it.author) }.toSet().size,
        )
        val titleMissing = books.count { Search.fold(it.title).isEmpty() }
        val authorMissing = books.count { Search.fold(it.author).isEmpty() || it.author.matches(Regex("Q[0-9]+")) }
        val invalidPages = books.count { b -> b.pages?.let { it !in 12..2500 || (it < 50 && b.category != "cocuk") } == true }
        val invalidOther = books.count { b ->
            b.category !in Category.entries.map { it.id } || (b.description == null && b.coverId == null) ||
                (b.audience != null && b.audience !in setOf("cocuk", "genc", "yetiskin")) ||
                (b.minAge?.let { it !in 1..20 } == true)
        }
        val report = "# Katalog kalite raporu (Android asset)\n" +
            "- Yinelenen: $duplicates\n- Başlıksız: $titleMissing\n- Yazarsız: $authorMissing\n" +
            "- Geçersiz sayfa: $invalidPages\n- Geçersiz diğer alanlar: $invalidOther\n" +
            "Türkçe başlık kaynağı ayrıca Python veri hattı kalite testinde doğrulanır.\n"
        File("build/outputs/screenshots/katalog-kalite-raporu.md").apply { parentFile?.mkdirs() }.writeText(report)
        assertTrue(report, duplicates + titleMissing + authorMissing + invalidPages + invalidOther == 0)
    }
}
