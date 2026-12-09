package com.kitapkaydir.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.data.themeIds
import com.kitapkaydir.app.domain.Recommender
import com.kitapkaydir.app.domain.SchoolClassics
import com.kitapkaydir.app.domain.Taste
import com.kitapkaydir.app.domain.Themes
import com.kitapkaydir.app.ui.L
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Gerçek kullanıcı değerlendirmesi (Faz 8): bir test kullanıcısının uygulamada verdiği yanıtlar (okudum, puan,
 * ilgimi çekmedi) gerçek katalogla yeniden kurulur ve motor ölçülür:
 *  - Okumuş olabileceklerin isabeti: okunan bir kitap gizlendiğinde, deste ilk 30 kartta onu gösterebiliyor mu?
 *  - Keşfet sıralaması: "ilgimi çekmedi" denen kitaplar destenin alt yarısında mı?
 * Sonuçlar gercek-kullanici-raporu.md dosyasına yazılır.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RealUserEvalTest {

    private data class Pick(val title: String, val author: String, val status: ReadingStatus, val rating: Int? = null)

    // Test kullanıcısının yedeğinden (22 Kasım 2026): yalnızca kitap adı, yazar ve yanıt.
    private val picks = listOf(
        Pick("Felsefe Taşı", "Rowling", ReadingStatus.READ), Pick("Sırlar Odası", "Rowling", ReadingStatus.READ),
        Pick("Azkaban", "Rowling", ReadingStatus.READ), Pick("Ateş Kadehi", "Rowling", ReadingStatus.READ),
        Pick("Zümrüdüanka", "Rowling", ReadingStatus.READ), Pick("Melez Prens", "Rowling", ReadingStatus.READ),
        Pick("Fahrenheit 451", "Bradbury", ReadingStatus.READ), Pick("Hayvan Çiftliği", "Orwell", ReadingStatus.READ),
        Pick("Küçük Prens", "Exupéry", ReadingStatus.READ), Pick("Sefiller", "Hugo", ReadingStatus.READ),
        Pick("Fatih", "Safa", ReadingStatus.READ), Pick("Dev Şeftali", "Dahl", ReadingStatus.READ),
        Pick("Çizgili Pijamalı", "Boyne", ReadingStatus.READ, 3), Pick("Harikalar Diyarında", "Carroll", ReadingStatus.READ, 1),
        Pick("Tom Amca", "Stowe", ReadingStatus.READ, 3), Pick("Bin Dokuz Yüz Seksen Dört", "Orwell", ReadingStatus.READ, 5),
        Pick("Çikoata Fabrikası", "Dahl", ReadingStatus.READ, 3), Pick("Cesur Yeni Dünya", "Huxley", ReadingStatus.READ, 4),
        Pick("Cam Asansör", "Dahl", ReadingStatus.READ, 2),
        Pick("Ucube", "Pratchett", ReadingStatus.NOT_INTERESTED), Pick("En Uzak Sahil", "Guin", ReadingStatus.NOT_INTERESTED),
        Pick("Oz", "Baum", ReadingStatus.NOT_INTERESTED), Pick("Asteriks", "Goscinny", ReadingStatus.NOT_INTERESTED),
        Pick("Yıldız Tozu", "Gaiman", ReadingStatus.NOT_INTERESTED), Pick("Hırçın Kız", "Shakespeare", ReadingStatus.NOT_INTERESTED),
        Pick("Kent ve Köpekler", "Llosa", ReadingStatus.NOT_INTERESTED), Pick("Düşükdon", "Pilkey", ReadingStatus.NOT_INTERESTED),
        Pick("Beni Asla Bırakma", "Ishiguro", ReadingStatus.NOT_INTERESTED), Pick("Macbeth", "Shakespeare", ReadingStatus.NOT_INTERESTED),
        Pick("Aura", "Fuentes", ReadingStatus.NOT_INTERESTED), Pick("Mary Poppins", "Travers", ReadingStatus.NOT_INTERESTED),
        Pick("Otomatik Piyano", "Vonnegut", ReadingStatus.NOT_INTERESTED), Pick("Saftirik", "Kinney", ReadingStatus.NOT_INTERESTED),
        Pick("Dune Mesihi", "Herbert", ReadingStatus.NOT_INTERESTED), Pick("Shannara", "Brooks", ReadingStatus.NOT_INTERESTED),
        Pick("Solaris", "Lem", ReadingStatus.NOT_INTERESTED), Pick("Kuzey Rüzgar", "MacDonald", ReadingStatus.NOT_INTERESTED),
        Pick("Özel Bir Barış", "Knowles", ReadingStatus.NOT_INTERESTED), Pick("Ağızdaki Kuşlar", "Schweblin", ReadingStatus.NOT_INTERESTED),
    )

    private fun n(s: String) = SchoolClassics.norm(s)

    @Test
    fun `katalog apk icinden okunabilir`() {
        // Faz 8'e kadarki hata: AAPT ".gz" uzantısını kaldırdığı için katalog telefonda hiç kurulmuyordu.
        val c = CatalogInstaller.readAsset(ApplicationProvider.getApplicationContext<Application>())
        assertNotNull("catalog asset okunamadı", c)
        assertTrue(c!!.books.size > 1000)
    }

    @Test
    fun `gercek kullanici degerlendirmesi`() {
        L.override = "tr"
        val books = CatalogInstaller.readAsset(ApplicationProvider.getApplicationContext<Application>())!!.books
        val user = HashMap<String, UserBook>()
        val missing = ArrayList<String>()
        for (p in picks) {
            // V3.5: kartta tanınır başlık gösterilir ("1984"); seçimin yazıldığı biçim takma adlarda kalır.
            val b = books.filter { bk -> n(bk.author).contains(n(p.author)) &&
                (listOf(bk.title) + bk.aliases.orEmpty().split('|')).any { n(it).contains(n(p.title)) } }.maxByOrNull { it.popularity }
            if (b == null) { missing += "${p.title} (${p.author})"; continue }
            user[b.id] = UserBook(bookId = b.id, status = p.status.name, rating = p.rating, updatedAt = 0)
        }
        val out = StringBuilder("# Gerçek kullanıcı değerlendirmesi\n\n")
        out.appendLine("Katalogda eşleşen yanıt: ${user.size}/${picks.size}. Bulunamayan: ${missing.joinToString().ifEmpty { "—" }}\n")
        val taste = Taste.build(books, user)
        out.appendLine("Profil: ${taste.likedThemes.take(8).joinToString { Themes.label(it.first) }} · sevilmeyen: ${taste.avoidedThemes.take(4).joinToString { Themes.label(it.first) }}\n")

        // 1) Okumuş olabileceklerin: okunan kitap gizlenince ilk 30'da çıkıyor mu?
        val readIds = user.filter { it.value.status == ReadingStatus.READ.name }.keys.toList()
        var hit30 = 0
        val ranks = ArrayList<String>()
        for (id in readIds) {
            val held = HashMap(user).apply { remove(id) }
            val deck = Recommender.archiveDeck(books, held, seed = 3)
            val r = deck.indexOfFirst { it.id == id }
            if (r in 0 until 30) hit30++
            ranks += "${books.first { it.id == id }.title}: ${if (r < 0) "yok" else (r + 1).toString()}"
        }
        out.appendLine("## Okumuş olabileceklerin isabeti\n\nGizlenen okunmuş kitabın ilk 30 kartta çıkma oranı: **$hit30/${readIds.size}**\n")
        val v2Target = kotlin.math.ceil(0.81 * readIds.size).toInt()
        out.appendLine("V2 ölçüt 5 hedefi: ≥ %81 (≥ $v2Target/${readIds.size}). Durum: " +
            (if (hit30 >= v2Target) "KARŞILANDI" else "**KARŞILANAMADI** (gerekçe: docs/KARARLAR.md, 2026-12-09)") +
            ". V1 değeri: 10/19.\n")
        out.appendLine("V3.5 ölçüt 6 hedefi: ≥ 13/19. Durum: " +
            (if (hit30 >= 13) "KARŞILANDI" else "**KARŞILANAMADI** (gerekçe: docs/KARARLAR.md #35)") +
            ". V3.5 tabanı (yeni katalog, V3 motoru): 12/19.\n")
        ranks.forEach { out.appendLine("- $it") }

        // 2) Keşfet: ilgi çekmeyenler ve okunanlar (gizlenerek) destede nerede?
        fun percentile(id: String): Double {
            val held = HashMap(user).apply { remove(id) }
            val deck = Recommender.discoverDeck(books, held, null, earlyHabit = false, seed = 3)
            val r = deck.indexOfFirst { it.book.id == id }
            return if (r < 0) 1.0 else r.toDouble() / deck.size
        }
        val notInt = user.filter { it.value.status == ReadingStatus.NOT_INTERESTED.name }.keys
        val niP = notInt.map { percentile(it) }
        val readP = readIds.map { percentile(it) }
        out.appendLine("\n## Keşfet sıralaması (0 = en üst, 1 = en alt)\n")
        out.appendLine("- Okunan (sevilen) kitapların ortalama yeri: **${"%.2f".format(readP.average())}**")
        out.appendLine("- 'İlgimi çekmedi' denenlerin ortalama yeri: **${"%.2f".format(niP.average())}**")

        // 3) Profille ilk 15 Keşfet kartı ve öneriler.
        out.appendLine("\n## Keşfet destesi (ilk 15)\n")
        Recommender.discoverDeck(books, user, null, earlyHabit = false, seed = 3).take(15).forEachIndexed { i, r ->
            out.appendLine("${i + 1}. ${r.book.title} (${r.book.author}, ${r.book.category}) ${r.book.themeIds.take(3).joinToString(" ") { "#$it" }} — _${r.reason}_")
        }
        File("build/outputs/screenshots/gercek-kullanici-raporu.md").apply { parentFile?.mkdirs() }.writeText(out.toString())
        println(out)
        // Asgari beklentiler (regresyon koruması).
        assertTrue("okunan kitaplar ilgi çekmeyenlerden üstte olmalı", readP.average() < niP.average())
        // V2 ölçüt 5 (≥ %81) ve V3.5 ölçüt 6 (≥ 13/19) karşılanamadı (KARARLAR.md #35); V3.5 tabanının (12/19)
        // altına düşülmemesi zorunludur.
        assertTrue("gerçek kullanıcı isabeti V3.5 tabanının (12/19) altına düşmemeli: $hit30/${readIds.size}", hit30 >= 12)
    }
}
