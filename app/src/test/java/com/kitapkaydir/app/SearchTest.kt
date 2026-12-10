package com.kitapkaydir.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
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
class SearchTest {
    private data class Case(val query: String, val expectedId: String? = null, val expectedAuthor: String? = null,
                            val expectedTitle: String? = null)
    // Sabit sorgular, sonuçlar veya motor skorları üzerinden otomatik seçilmez.
    private val cases = listOf(
        Case("İLYADA", "Q8275"), Case("küçük prens", "Q25338"), Case("don kisot", "Q480"),
        Case("hayvan ciftligi", "Q1396889"), Case("suç ve ceza", "Q165318"),
        Case("anna karenina", "Q147787"), Case("robinson crusoe", "Q483034"),
        Case("yüzyıllık yalnızlık", "Q178869"), Case("ilahi komedya", "Q40185"),
        Case("savas ve baris", "Q161531"), Case("uğultulu tepeler", "Q202975"),
        Case("muhteşem gatsby", "Q214371"), Case("dorian gray'in portresi", "Q82464"),
        Case("gurur ve onyargi", "Q170583"), Case("karamazov kardeşler", "Q183157"),
        Case("bülbülü öldürmek", "Q212340"), Case("yaşlı adam ve deniz", "Q26505"),
        Case("frankenstein", "Q150827"), Case("madam bovary", "Q193417"), Case("büyük umutlar", "Q219552"),
        Case("1984", "Q208460"), Case("animal farm", "Q1396889"),
        Case("the little prince", "Q25338"), Case("the hobbit", "Q74287"),
        Case("pride and prejudice", "Q170583"), Case("war and peace", "Q161531"),
        Case("the alchemist", "Q179021"), Case("treasure island", "Q185118"),
        Case("the great gatsby", "Q214371"), Case("crime and punishment", "Q165318"),
        Case("harry potter 3", "Q47598"), Case("harry potter 2", "Q47209"),
        Case("harry potter 4", "Q46751"), Case("harry potter 5", "Q80817"),
        Case("robinson cruso", "Q483034"), Case("anna karenian", "Q147787"),
        Case("küçk prens", "Q25338"), Case("sefillre", "Q180736"),
        Case("simaycı", "Q179021"), Case("frankensetin", "Q150827"),
        Case("muhteşem gatsy", "Q214371"), Case("savaş ve barş", "Q161531"),
        Case("karamazov kardeserl", "Q183157"), Case("ugultulu tepler", "Q202975"),
        Case("bülbülu öldürmk", "Q212340"), Case("ilahi komedyaa", "Q40185"),
        Case("dorian grayin portesi", "Q82464"), Case("madam bovayr", "Q193417"),
        Case("dostoyevski", expectedAuthor = "dostoyevski"),
        Case("dahl", expectedAuthor = "dahl"),
        Case("rowling", expectedAuthor = "rowling"),
        Case("tolstoy", expectedAuthor = "tolstoy"),
        Case("orwell", expectedAuthor = "orwell"),
        Case("shakespeare", expectedAuthor = "shakespeare"),
        Case("coelho", expectedAuthor = "coelho"),
        Case("dickens", expectedAuthor = "dickens"),
        Case("hemingway", expectedAuthor = "hemingway"),
        Case("steinbeck", expectedAuthor = "steinbeck"),
        Case("bronte", expectedAuthor = "bronte"),
        Case("verne", expectedAuthor = "verne"),
        Case("martin", expectedAuthor = "martin"),
        Case("shelley", expectedAuthor = "shelley"),
        Case("harper lee", expectedAuthor = "harper lee"),
        Case("saint-exupéry", expectedAuthor = "saint exupery"),
        // V1 moderatör denetimi: Türk yazar, çağdaş çocuk/genç eserleri ve yazım hataları.
        Case("sabahattin ali", expectedAuthor = "sabahattin ali"),
        Case("sabahatin ali", expectedAuthor = "sabahattin ali"),
        Case("yaşar kemal", expectedAuthor = "yasar kemal"),
        Case("yaşar kmeal", expectedAuthor = "yasar kemal"),
        Case("ahmet ümit", expectedAuthor = "ahmet umit"),
        Case("ahmet üimt", expectedAuthor = "ahmet umit"),
        Case("gülten dayıoğlu", expectedAuthor = "gulten dayioglu"),
        Case("gülten dayıogul", expectedAuthor = "gulten dayioglu"),
        Case("aziz nesin", expectedAuthor = "aziz nesin"),
        Case("aziz nesni", expectedAuthor = "aziz nesin"),
        Case("mucize", "Q13476115"), Case("muczie", "Q13476115"),
        // f3c3336'daki gerçek kayıtlar: kimlik, Türkçe başlık ve yazar birlikte doğrulanır.
        Case("saftirik", "ol:OL16797312W", "jeff kinney", "Saftirik"),
        Case("saftirk", "ol:OL16797312W", "jeff kinney", "Saftirik"),
        Case("charlie'nin çikolata fabrikası", "Q466605"),
        Case("charlie'nin çikolta fabrikası", "Q466605"),
        Case("açlık oyunları", "Q11678"), Case("açlık oyunlraı", "Q11678"),
        Case("çizgili pijamalı çocuk", "ol:OL5840870W", "john boyne", "Çizgili Pijamalı Çocuk"),
        Case("çizgili pijamlı çocuk", "ol:OL5840870W", "john boyne", "Çizgili Pijamalı Çocuk"),
        // V3.5 (profil-2): kartta tanınır başlık gösterilir; eski yazımlar takma ad olarak bulunur.
        Case("uc silahsorler", "Q140527", "dumas", "Üç Silahşörler"),
        Case("üç silahşorlar", "Q140527", "dumas", "Üç Silahşörler"),
        Case("1984", "Q208460", "orwell", "1984"),
        Case("bin dokuz yüz seksen dört", "Q208460", "orwell", "1984"),
    )

    @Test
    fun `arama ilk sonuc isabeti`() {
        val books = requireNotNull(CatalogInstaller.readAsset(ApplicationProvider.getApplicationContext<Application>())).books
        val errors = cases.mapNotNull { c ->
            val first = Search.rank(books, c.query) { it }.firstOrNull()
            val correct = first != null &&
                (c.expectedId == null || first.id == c.expectedId) &&
                (c.expectedAuthor == null || Search.fold(first.author).let { " $it ".contains(" ${c.expectedAuthor} ") }) &&
                (c.expectedTitle == null || Search.fold(first.title) == Search.fold(c.expectedTitle))
            if (correct) null else "${c.query}: beklenen ${c.expectedId ?: c.expectedAuthor}, gelen ${first?.id} ${first?.title}"
        }
        val passed = cases.size - errors.size
        val report = "# Arama testi\n- Doğru ilk sonuç: $passed/${cases.size}\n" +
            "- Yüzde: ${100.0 * passed / cases.size}\n## Hatalar\n" + errors.joinToString("\n")
        File("build/outputs/screenshots/arama-raporu.md").apply { parentFile?.mkdirs() }.writeText(report)
        assertTrue(report, cases.size >= 79 && passed * 100 >= cases.size * 95)
    }

    @Test
    fun `katlama ve iki duzeltme`() {
        assertEquals("icimizdeki seytan", Search.fold("İçimizdeki Şeytan"))
        assertEquals(1, Search.distance("sefillre", "sefiller"))
        assertEquals(2, Search.distance("abcdef", "abdcfe"))
    }
}
