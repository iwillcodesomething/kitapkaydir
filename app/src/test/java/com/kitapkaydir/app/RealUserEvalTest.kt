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
import org.junit.Assume
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Gerçek kullanıcı değerlendirmesi (Faz 8): bir gerçek kullanıcının uygulamada verdiği yanıtlar (özel dosyadan) (okudum, puan,
 * ilgimi çekmedi) gerçek katalogla yeniden kurulur ve motor ölçülür:
 *  - Okumuş olabileceklerin isabeti: okunan bir kitap gizlendiğinde, deste ilk 30 kartta onu gösterebiliyor mu?
 *  - Keşfet sıralaması: "ilgimi çekmedi" denen kitaplar destenin alt yarısında mı?
 * Sonuçlar gercek-kullanici-raporu.md dosyasına yazılır.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RealUserEvalTest {

    private data class Pick(val title: String, val author: String, val status: ReadingStatus, val rating: Int? = null)

    /**
     * Gerçek kullanıcı yanıtları kişisel veridir ve herkese açık depoya girmez (docs/yol-haritasi/README.md).
     * Dosya (arama,yazar,durum,puan; # ile başlayan satırlar yorum): KITAPKAYDIR_GERCEK_KULLANICI ortam değişkeninin
     * gösterdiği yol ya da yerelde `app/src/test/resources/gercek/kullanici-39.csv` (git dışı). Yoksa ölçüm atlanır.
     */
    private fun picks(): List<Pick>? {
        val metin = System.getenv("KITAPKAYDIR_GERCEK_KULLANICI")?.let { File(it) }?.takeIf { it.isFile }?.readText()
            ?: javaClass.getResourceAsStream("/gercek/kullanici-39.csv")?.bufferedReader()?.use { it.readText() }
            ?: return null
        return metin.lines().filter { it.isNotBlank() && !it.startsWith("#") }.drop(1).map { satir ->
            val c = satir.split(',')
            Pick(c[0].trim(), c[1].trim(), ReadingStatus.valueOf(c[2].trim()), c.getOrNull(3)?.trim()?.toIntOrNull())
        }
    }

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
        val secimler = picks()
        if (secimler == null) {
            File("build/outputs/screenshots/gercek-kullanici-raporu.md").apply { parentFile?.mkdirs() }
                .writeText("# Gerçek kullanıcı değerlendirmesi\n\nATLANDI: gerçek kullanıcı dosyası yok (KITAPKAYDIR_GERCEK_KULLANICI). Kişisel veri depoda tutulmaz.\n")
            println("RealUserEvalTest atlandı: gerçek kullanıcı dosyası yok.")
            Assume.assumeTrue("gerçek kullanıcı dosyası yok (KITAPKAYDIR_GERCEK_KULLANICI)", false)
            return
        }
        val books = CatalogInstaller.readAsset(ApplicationProvider.getApplicationContext<Application>())!!.books
        val user = HashMap<String, UserBook>()
        val missing = ArrayList<String>()
        for (p in secimler) {
            val b = books.filter { n(it.author).contains(n(p.author)) && n(it.title).contains(n(p.title)) }.maxByOrNull { it.popularity }
            if (b == null) { missing += "${p.title} (${p.author})"; continue }
            user[b.id] = UserBook(bookId = b.id, status = p.status.name, rating = p.rating, updatedAt = 0)
        }
        val out = StringBuilder("# Gerçek kullanıcı değerlendirmesi\n\n")
        out.appendLine("Katalogda eşleşen yanıt: ${user.size}/${secimler.size}. Bulunamayan: ${missing.joinToString().ifEmpty { "—" }}\n")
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
        // V2 ölçüt 5 (≥ %81) karşılanamadı (KARARLAR.md); V1 değerinin altına düşülmemesi zorunludur.
        assertTrue("gerçek kullanıcı isabeti V1 değerinin (10/19) altına düşmemeli: $hit30/${readIds.size}", hit30 >= 10)
    }
}
