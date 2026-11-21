package com.kitapkaydir.app

import android.app.Application
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.Category
import com.kitapkaydir.app.data.OnlineCatalog
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.SOURCE_CATALOG
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.data.themeIds
import com.kitapkaydir.app.domain.DiscoveryPlan
import com.kitapkaydir.app.domain.Taste
import com.kitapkaydir.app.ui.L
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * CANLI veri testi: uygulamanın kendi kodu (OnlineCatalog + DiscoveryPlan) gerçek Open Library'ye bağlanır.
 * Yalnızca LIVE_NETWORK=1 iken çalışır (CI'da ayrı adım); sonuç canli-veri-raporu.md'ye yazılır.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LiveOnlineTest {

    private fun book(id: String, title: String, author: String, themes: String?, cat: Category) = Book(
        id = id, title = title, author = author, year = 1950, category = cat.id, pages = 300, description = null,
        coverId = null, series = null, seriesIndex = null, easyEntry = false, isSample = false, popularity = 50,
        source = SOURCE_CATALOG, themes = themes,
    )

    @Test
    fun `canli open library`() = runBlocking {
        assumeTrue(System.getenv("LIVE_NETWORK") == "1")
        L.override = "tr"
        val out = StringBuilder("# Canlı veri testi (uygulamanın kendi kodu, gerçek Open Library)\n\n")
        var totalBooks = 0

        // 1) Okur profilinden sorgu planı → canlı keşif (distopya okuru).
        val read = listOf(
            book("q1", "Bin Dokuz Yüz Seksen Dört", "George Orwell", "distopya|siyaset", Category.BILIMKURGU),
            book("q2", "Cesur Yeni Dünya", "Aldous Huxley", "distopya|toplum", Category.BILIMKURGU),
        )
        val user = read.associate { it.id to UserBook(bookId = it.id, status = ReadingStatus.READ.name, rating = 5, updatedAt = 0) }
        val plan = DiscoveryPlan.build(Taste.build(read, user), emptyList(), null, mapOf("George Orwell" to Category.BILIMKURGU),
            OnlineCatalog::subjectQuery, OnlineCatalog::yearFilter)
        out.appendLine("## 1. Profilden keşif (Orwell + Huxley okuru)\n")
        for (item in plan.take(3)) {
            val t0 = System.currentTimeMillis()
            val books = OnlineCatalog.discoverQuery(item.query, item.fallback, 1)
            totalBooks += books.size
            out.appendLine("**${item.key}** → ${books.size} eser (${System.currentTimeMillis() - t0} ms)\n")
            books.take(6).forEach { out.appendLine("- ${it.title} — ${it.author} (${it.category}${it.year?.let { y -> ", $y" } ?: ""}) ${it.themeIds.take(3).joinToString(" ") { t -> "#$t" }}") }
            out.appendLine()
            delay(1100)
        }

        // 2) Katalogda olmayan kitabı arama.
        out.appendLine("## 2. Arama\n")
        for (q in listOf("Atomik Alışkanlıklar", "İnsanın Anlam Arayışı", "1984")) {
            val r = OnlineCatalog.search(q)
            totalBooks += r.size
            out.appendLine("- \"$q\" → ${r.size} sonuç: ${r.take(3).joinToString("; ") { "${it.title} (${it.author})" }}")
            delay(1100)
        }

        // 3) Okunan kitabın tema analizi.
        out.appendLine("\n## 3. Okunan kitabın tema analizi\n")
        var analyzed = 0
        for (b in listOf(
            book("Q1349428", "Kürk Mantolu Madonna", "Sabahattin Ali", null, Category.TURK),
            book("x2", "Simyacı", "Paulo Coelho", null, Category.ROMAN),
            book("x3", "Atomik Alışkanlıklar", "James Clear", null, Category.GELISIM),
            book("x4", "Tutunamayanlar", "Oğuz Atay", null, Category.TURK),
        )) {
            val a = runCatching { OnlineCatalog.analyze(b) }
            val themes = a.getOrNull()?.themes
            if (!themes.isNullOrEmpty()) analyzed++
            out.appendLine("- ${b.title} → ${when {
                a.isFailure -> "hata: ${a.exceptionOrNull()?.message}"
                themes.isNullOrEmpty() -> "tema bulunamadı"
                else -> themes.joinToString(", ")
            }}")
            delay(1100)
        }

        File("build/outputs/screenshots/canli-veri-raporu.md").apply { parentFile?.mkdirs() }.writeText(out.toString())
        println(out)
        out.appendLine("\nTema çıkarılan: $analyzed/4")
        File("build/outputs/screenshots/canli-veri-raporu.md").writeText(out.toString())
        assertTrue("Open Library'den hiç eser gelmedi", totalBooks > 0)
    }
}
