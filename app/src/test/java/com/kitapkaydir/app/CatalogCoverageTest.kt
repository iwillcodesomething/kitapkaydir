package com.kitapkaydir.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.domain.Search
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CatalogCoverageTest {
    private fun csv(line: String): List<String> {
        val parts = mutableListOf<String>()
        val field = StringBuilder()
        var quote = false
        var i = 0
        while (i < line.length) {
            val c = line[i++]
            if (c == '"' && quote && i < line.length && line[i] == '"') {
                field.append('"'); i++
            } else if (c == '"') quote = !quote
            else if (c == ',' && !quote) { parts.add(field.toString()); field.clear() }
            else field.append(c)
        }
        require(!quote) { "Geçersiz CSV satırı: $line" }
        parts.add(field.toString())
        return parts
    }

    private fun rows(name: String): List<Map<String, String>> {
        val file = File("../tools/catalog/benchmarks/$name.csv")
        val lines = file.readLines().filter { it.isNotBlank() && !it.startsWith("#") }
        val header = csv(lines.first())
        return lines.drop(1).map { line ->
            val values = csv(line)
            require(values.size == header.size)
            header.zip(values).toMap()
        }
    }

    private fun matches(book: Book, title: String, author: String, personal: Boolean): Boolean {
        val want = Search.fold(title)
        val wantedAuthor = Search.fold(author)
        val actualAuthor = Search.fold(book.author)
        val authorOk = if (personal) actualAuthor.contains(wantedAuthor)
            else wantedAuthor.substringAfterLast(' ') in actualAuthor.split(' ')
        return authorOk && (listOf(book.title) + book.aliases.orEmpty().split('|')).any {
            val candidate = Search.fold(it)
            if (personal) want.isNotEmpty() && candidate.contains(want)
            else {
                val short = if (candidate.length <= want.length) candidate else want
                val long = if (candidate.length > want.length) candidate else want
                candidate == want || (short.length >= 4 && " $long ".contains(" $short "))
            }
        }
    }

    @Test
    fun `gomulu katalog kapsam ve denge`() {
        val books = requireNotNull(CatalogInstaller.readAsset(ApplicationProvider.getApplicationContext<Application>())).books
        val turk = rows("turk_okur_200")
        val kapsam = rows("kapsam_39")
        assertEquals(200, turk.size)
        assertEquals(39, kapsam.size)
        val missingTurk = turk.filterNot { row -> books.any { matches(it, row.getValue("baslik_tr"), row.getValue("yazar"), false) } }
        val missingKapsam = kapsam.filterNot { row -> books.any { matches(it, row.getValue("arama"), row.getValue("yazar"), true) } }
        val countTurk = turk.size - missingTurk.size
        val countKapsam = kapsam.size - missingKapsam.size
        val gelisim = books.count { it.category == "gelisim" }
        val required=rows("asla_dusmemeli")
        assertEquals(10,required.size)
        val missingRequired=required.filterNot { row ->
            val want=Search.fold(row.getValue("baslik_tr")).filter{it.isLetterOrDigit()}
            val surname=Search.fold(row.getValue("yazar")).substringAfterLast(' ')
            books.any { b -> surname in Search.fold(b.author).split(' ') &&
                (listOf(b.title)+b.aliases.orEmpty().split('|')).any{Search.fold(it).filter{c->c.isLetterOrDigit()}==want} }
        }
        val report = buildString {
            appendLine("# Katalog kapsamı (Android asset)")
            appendLine("| Ölçüt | Hedef | Ölçülen |")
            appendLine("|---|---:|---:|")
            appendLine("| Türk okur | 180/200 | $countTurk/200 |")
            appendLine("| Kapsam listesi | 35/39 | $countKapsam/39 |")
            appendLine("| Eser | 3000–5000 | ${books.size} |")
            appendLine("| Gelişim | 80 | $gelisim |")
            appendLine("## Eksik Türk okur eserleri")
            missingTurk.forEach { appendLine("- ${it.getValue("baslik_tr")} — ${it.getValue("yazar")}") }
            appendLine("| Asla düşmemeli | 10/10 | ${10-missingRequired.size}/10 |")
            missingRequired.forEach { appendLine("- Eksik zorunlu: ${it.getValue("baslik_tr")} — ${it.getValue("yazar")}") }
            appendLine("## Eksik kapsam listesi eserleri")
            missingKapsam.forEach { appendLine("- ${it.getValue("baslik_tr")} — ${it.getValue("yazar_tam")}") }
        }
        File("build/outputs/screenshots/katalog-kapsam-raporu.md").apply { parentFile?.mkdirs() }.writeText(report)
        assertTrue(report, countTurk >= 180 && countKapsam >= 35 && books.size in 3000..5000 && gelisim >= 80 && missingRequired.isEmpty())
    }
}
