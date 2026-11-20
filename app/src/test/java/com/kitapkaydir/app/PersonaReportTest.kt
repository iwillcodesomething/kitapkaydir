package com.kitapkaydir.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.data.Category
import com.kitapkaydir.app.data.OnlineCatalog
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.data.themeIds
import com.kitapkaydir.app.domain.DiscoveryPlan
import com.kitapkaydir.app.domain.Recommender
import com.kitapkaydir.app.domain.SchoolClassics
import com.kitapkaydir.app.domain.Taste
import com.kitapkaydir.app.domain.Themes
import com.kitapkaydir.app.ui.L
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Test kullanıcısı raporu: gerçek katalogla birkaç okur tipini (persona) canlandırır ve öneri motorunun
 * ne ürettiğini okunabilir bir rapora yazar (app/build/outputs/screenshots/persona-raporu.md).
 * CI raporu önizleme sürümüne ekler. Asgari kalite beklentileri de burada doğrulanır.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PersonaReportTest {

    private data class Pick(val title: String, val status: ReadingStatus, val rating: Int? = null, val drop: String? = null)
    private data class Persona(val name: String, val note: String, val picks: List<Pick>, val prefs: List<Category> = emptyList(), val age: String? = null)

    private val personas = listOf(
        Persona(
            "A · Distopya okuru", "Orwell/Huxley/Bradbury sevmiş, bir aşk romanını bırakmış.",
            listOf(
                Pick("Bin Dokuz Yüz Seksen Dört", ReadingStatus.READ, 5), Pick("1984", ReadingStatus.READ, 5),
                Pick("Cesur Yeni Dünya", ReadingStatus.READ, 5), Pick("Fahrenheit 451", ReadingStatus.READ, 4),
                Pick("Hayvan Çiftliği", ReadingStatus.READ, 5), Pick("Biz", ReadingStatus.READ, 4),
                Pick("Aşk-ı Memnu", ReadingStatus.DROPPED, drop = "Sıkıcı geldi"),
            ),
        ),
        Persona(
            "B · Türk edebiyatı okuru", "Sabahattin Ali, Tanpınar, Oğuz Atay; Çalıkuşu'nu uzun bulup bırakmış.",
            listOf(
                Pick("Kürk Mantolu Madonna", ReadingStatus.READ, 5), Pick("Saatleri Ayarlama Enstitüsü", ReadingStatus.READ, 5),
                Pick("Tutunamayanlar", ReadingStatus.READ, 4), Pick("İnce Memed I", ReadingStatus.READ, 3),
                Pick("Çalıkuşu", ReadingStatus.DROPPED, drop = "Çok uzun"),
            ),
        ),
        Persona(
            "C · Genç fantastik okuru", "Harry Potter ve Tolkien hayranı, 13–17 yaş.",
            listOf(
                Pick("Harry Potter ve Felsefe Taşı", ReadingStatus.READ, 5), Pick("Hobbit", ReadingStatus.READ, 5),
                Pick("Yüzüklerin Efendisi", ReadingStatus.READING),
            ),
            age = "13–17",
        ),
        Persona(
            "D · Polisiye okuru", "Christie, Conan Doyle, Eco.",
            listOf(
                Pick("Doğu Ekspresinde Cinayet", ReadingStatus.READ, 5), Pick("Baskervillerin Köpeği", ReadingStatus.READ, 4),
                Pick("Gülün Adı", ReadingStatus.READ, 5),
            ),
        ),
        Persona("E · Yeni kullanıcı", "Hiç kitap işaretlememiş; roman ve polisiye seçmiş.", emptyList(), listOf(Category.ROMAN, Category.POLISIYE), "25–34"),
        Persona(
            "F · Kurgu dışı okuru", "Kişisel gelişim ve popüler bilim arıyor.",
            listOf(Pick("Atomik Alışkanlıklar", ReadingStatus.READ, 5), Pick("Sapiens", ReadingStatus.READ, 5), Pick("İnsanın Anlam Arayışı", ReadingStatus.READ, 5)),
        ),
    )

    private fun norm(s: String) = SchoolClassics.norm(s)

    @Test
    fun `persona raporu`() {
        L.override = "tr"
        val context = ApplicationProvider.getApplicationContext<Application>()
        // Robolectric birim testinde sıkıştırılmış asset her zaman görünmeyebilir; dosyadan okunur.
        val catalog = CatalogInstaller.readAsset(context) ?: CatalogInstaller.parse(
            java.util.zip.GZIPInputStream(File("src/main/assets/catalog.json.gz").inputStream())
                .bufferedReader(Charsets.UTF_8).use { it.readText() },
        )
        val books = catalog.books
        val byTitle = books.groupBy { norm(it.title) }
        val out = StringBuilder()
        out.appendLine("# KitapKaydır · test kullanıcısı raporu")
        out.appendLine()
        out.appendLine("Katalog sürümü ${catalog.version}: ${books.size} eser · teması olan: ${books.count { it.themeIds.isNotEmpty() }} " +
            "· okul klasiği eşleşen: ${books.count { SchoolClassics.contains(it) }}")
        out.appendLine()
        out.appendLine("Kategoriler: " + books.groupingBy { it.category }.eachCount().entries.sortedByDescending { it.value }.joinToString { "${it.key} ${it.value}" })
        out.appendLine()

        val failures = ArrayList<String>()
        for (p in personas) {
            out.appendLine("## ${p.name}")
            out.appendLine("_${p.note}_")
            out.appendLine()
            val user = HashMap<String, UserBook>()
            val missing = ArrayList<String>()
            for (pick in p.picks) {
                val b = byTitle[norm(pick.title)]?.maxByOrNull { it.popularity }
                if (b == null) {
                    missing += pick.title
                    continue
                }
                user[b.id] = UserBook(bookId = b.id, status = pick.status.name, rating = pick.rating, dropReason = pick.drop, updatedAt = 0)
            }
            out.appendLine("- İşaretlenen: ${user.size} · **katalogda bulunamayan:** ${missing.ifEmpty { listOf("—") }.joinToString()}")
            val taste = Taste.build(books, user)
            out.appendLine("- Profil: sevilen temalar = ${taste.likedThemes.take(6).joinToString { Themes.label(it.first) }.ifEmpty { "—" }}; " +
                "sevilmeyen = ${taste.avoidedThemes.take(3).joinToString { Themes.label(it.first) }.ifEmpty { "—" }}; " +
                "yazarlar = ${taste.topAuthors.take(3).joinToString().ifEmpty { "—" }}; uzunluk = ${taste.pageRange ?: "—"}; " +
                "dönem = ${taste.mainEra?.label ?: "—"}; analiz bekleyen = ${taste.pendingCount}")
            val plan = DiscoveryPlan.build(taste, p.prefs, null, emptyMap(), OnlineCatalog::subjectQuery, OnlineCatalog::yearFilter)
            out.appendLine("- İnternet keşif planı: ${plan.take(6).joinToString { it.key }}")
            out.appendLine()

            val prefs = p.prefs.map { it.id }.toSet()
            val deck = Recommender.discoverDeck(books, user, null, earlyHabit = user.isEmpty(), seed = 7, preferred = prefs, ageRange = p.age).take(12)
            out.appendLine("**Keşfet destesinin ilk 12 kartı**")
            out.appendLine()
            deck.forEachIndexed { i, r -> out.appendLine("${i + 1}. ${line(r.book)} — _${r.reason}_") }
            out.appendLine()
            val recs = Recommender.recommend(books, user, earlyHabit = false, seed = 7, limit = 8, preferred = prefs, ageRange = p.age)
            out.appendLine("**Önerilenler (ilk 8)**")
            out.appendLine()
            recs.forEachIndexed { i, r -> out.appendLine("${i + 1}. ${line(r.book)} — _${r.reason}_") }
            out.appendLine()
            val archive = Recommender.archiveDeck(books, user, seed = 7, ageRange = p.age).take(10)
            out.appendLine("**Okumuş olabileceklerin (ilk 10)**")
            out.appendLine()
            archive.forEachIndexed { i, b -> out.appendLine("${i + 1}. ${line(b)}${if (SchoolClassics.contains(b)) " · okul klasiği" else ""}") }
            out.appendLine()

            // Yeni kullanıcı: deste seçtiği kategorilere yönelmeli, yetişkine çocuk kitabı öne çıkmamalı.
            if (user.isEmpty() && prefs.isNotEmpty()) {
                val inPrefs = deck.count { it.book.category in prefs }
                if (inPrefs < deck.size / 2) failures += "${p.name}: destenin yarısından azı seçilen kategorilerde ($inPrefs/${deck.size})"
                if (deck.take(5).any { it.book.category == Category.COCUK.id }) failures += "${p.name}: ilk 5 kartta çocuk kitabı var"
            }
            // Asgari beklentiler: bulunan kitaplar varsa öneriler ilk kategorilerle ilişkili olmalı.
            val liked = user.filter { it.value.statusEnumIsPositive() }.keys
            if (liked.isNotEmpty()) {
                val likedCats = books.filter { it.id in liked }.map { it.category }.toSet()
                val likedAuthors = books.filter { it.id in liked }.map { it.author }.toSet()
                val related = recs.count { it.book.category in likedCats || it.book.author in likedAuthors || Taste.themeMatch(it.book, taste).first > 0.2 }
                if (related < recs.size / 2) failures += "${p.name}: önerilerin yarısından azı profille ilişkili ($related/${recs.size})"
            }
        }
        val file = File("build/outputs/screenshots/persona-raporu.md").apply { parentFile?.mkdirs() }
        file.writeText(out.toString())
        println(out)
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    private fun UserBook.statusEnumIsPositive() = status == ReadingStatus.READ.name || status == ReadingStatus.READING.name

    private fun line(b: Book) = "${b.title} (${b.author}, ${b.category}${b.year?.let { ", $it" } ?: ""}" +
        "${b.pages?.let { ", $it s." } ?: ""}) ${b.themeIds.take(3).joinToString(" ") { "#$it" }}"
}
