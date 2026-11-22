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
import com.kitapkaydir.app.domain.Era
import com.kitapkaydir.app.domain.Recommender
import com.kitapkaydir.app.domain.Taste
import com.kitapkaydir.app.domain.Themes
import com.kitapkaydir.app.ui.L
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Okur profili (Faz 5): okuduklarından tema, uzunluk ve dönem çıkarımı; buna göre öneri ve internet keşfi. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TasteTest {

    @Before
    fun setUp() {
        L.override = "tr"
    }

    private fun book(id: String, author: String, cat: Category, themes: String?, pages: Int? = 300, year: Int? = 1990) = Book(
        id = id, title = id.replaceFirstChar { it.uppercase() }, author = author, year = year, category = cat.id, pages = pages,
        description = null, coverId = null, series = null, seriesIndex = null, easyEntry = false, isSample = false,
        popularity = 10, source = SOURCE_CATALOG, themes = themes,
    )

    private fun st(id: String, s: ReadingStatus, rating: Int? = null) =
        id to UserBook(bookId = id, status = s.name, rating = rating, updatedAt = 0)

    // Okunanlar: distopya + siyaset ağırlıklı, aşk romanı bırakılmış.
    private val read = listOf(
        book("bin-dokuz-yuz", "George Orwell", Category.BILIMKURGU, "distopya|siyaset", 330, 1949),
        book("cesur-yeni-dunya", "Aldous Huxley", Category.BILIMKURGU, "distopya|toplum", 280, 1932),
        book("fahrenheit", "Ray Bradbury", Category.BILIMKURGU, "distopya|sanat", 190, 1953),
        book("biz", "Yevgeni Zamyatin", Category.BILIMKURGU, "distopya|siyaset", 230, 1924),
        book("ask-romani", "Biri", Category.ROMAN, "ask|aile", 420, 2005),
    )

    // Adaylar: aynı kategoride (roman) biri tema olarak uyumlu, biri değil.
    private val candidates = listOf(
        book("damizlik-kizin-oykusu", "Margaret Atwood", Category.ROMAN, "distopya|kadin|siyaset", 310, 1985),
        book("yaz-askı", "Başka", Category.ROMAN, "ask|aile", 300, 1985),
        book("savas-romani", "Üçüncü", Category.ROMAN, "savas", 280, 1985),
    )

    private val user = mapOf(
        st("bin-dokuz-yuz", ReadingStatus.READ, 5),
        st("cesur-yeni-dunya", ReadingStatus.READ, 4),
        st("fahrenheit", ReadingStatus.READ),
        st("biz", ReadingStatus.READ),
        st("ask-romani", ReadingStatus.DROPPED),
    )

    @Test
    fun `tema sozlugu katalog hattiyla ayni sonucu verir`() {
        assertTrue(Themes.all.size >= 40)
        assertEquals(listOf("distopya", "siyaset"), Themes.forSubjects(listOf("Dystopias", "Totalitarianism", "Political fiction", "Fiction")))
        assertFalse("buyu" in Themes.forSubjects(listOf("Magic realism (Literature)")))
        assertFalse("tarih" in Themes.forSubjects(listOf("Turkey -- History -- Fiction")))
        assertEquals(listOf("zaman"), Themes.forSubjects(listOf("Time travel")))
        assertEquals(emptyList<String>(), Themes.forSubjects(listOf("Warriors")))
    }

    @Test
    fun `profil sevilen ve sevilmeyen temalari, uzunlugu ve donemi cikarir`() {
        val p = Taste.build(read + candidates, user)
        assertEquals("distopya", p.likedThemes.first().first)
        assertTrue(p.likedThemes.any { it.first == "siyaset" })
        assertTrue(p.avoidedThemes.any { it.first == "ask" })
        assertEquals(5, p.signalCount)
        assertEquals(5, p.analyzedCount)
        assertNotNull(p.pageRange)
        assertTrue(p.pageRange!!.first in 150..250 && p.pageRange!!.last in 250..350)
        // Beğenilenler 1924–1953 arası: 20. yüzyıl başı ağır basar.
        assertEquals(Era.EARLY20, p.mainEra)
        assertTrue(p.topAuthors.contains("George Orwell"))
    }

    @Test
    fun `kesif destesi okunanlardan cikan profile gore siralanir ve gerekce yazar`() {
        val deck = Recommender.discoverDeck(read + candidates, user, Category.ROMAN, earlyHabit = false, seed = 1)
        assertEquals("damizlik-kizin-oykusu", deck.first().book.id)
        assertTrue(deck.first().reason, deck.first().reason.contains("distopya"))
        // Bırakılan aşk romanının temaları geri itilir.
        assertEquals("yaz-askı", deck.last().book.id)
    }

    @Test
    fun `temasi bilinmeyen kitaplar analiz bekleyen olarak sayilir`() {
        val withPending = read.map { if (it.id == "biz") it.copy(themes = null) else it }
        val p = Taste.build(withPending, user)
        assertEquals(1, p.pendingCount)
        assertEquals(4, p.analyzedCount)
    }

    @Test
    fun `internet kesif plani sevilen tema ve yazarlardan uretilir`() {
        val p = Taste.build(read, user)
        val plan = DiscoveryPlan.build(p, listOf(Category.ROMAN), null, mapOf("George Orwell" to Category.BILIMKURGU),
            OnlineCatalog::subjectQuery, OnlineCatalog::yearFilter)
        assertEquals("t:distopya", plan.first().key)
        assertTrue(plan.any { it.key == "a:George Orwell" && it.query == "author:\"George Orwell\"" })
        assertTrue(plan.any { it.key.startsWith("c:") })
        // Kategori seçiliyken tema sorgusu kategoriyle birleştirilir.
        val inCat = DiscoveryPlan.build(p, emptyList(), Category.BILIMKURGU, mapOf("George Orwell" to Category.BILIMKURGU),
            OnlineCatalog::subjectQuery, OnlineCatalog::yearFilter)
        assertTrue(inCat.first().query.contains("AND"))
        assertTrue(inCat.any { it.key == "a:George Orwell" })
        assertEquals("c:bilimkurgu", inCat.last().key)
    }

    @Test
    fun `profil yokken plan yalnizca kategorilerden olusur`() {
        val plan = DiscoveryPlan.build(Taste.build(emptyList(), emptyMap()), listOf(Category.POLISIYE), null, emptyMap(),
            OnlineCatalog::subjectQuery, OnlineCatalog::yearFilter)
        assertEquals(listOf("c:polisiye"), plan.map { it.key })
    }

    @Test
    fun `cevrim ici eserin temalari konu etiketlerinden cikarilir`() {
        val json = """{"docs":[{"key":"/works/OL1W","title":"The Handmaid's Tale","author_name":["Margaret Atwood"],"cover_i":1,
            "first_publish_year":1985,"subject":["Dystopias","Women","Totalitarianism","Fiction"],
            "editions":{"docs":[{"title":"Damızlık Kızın Öyküsü","language":["tur"],"cover_i":2}]}}]}"""
        val b = OnlineCatalog.toBook(OnlineCatalog.parseDocs(json).single(), Category.ROMAN, requireCover = true)!!
        assertEquals("distopya", b.themeIds.first())
        assertTrue("kadin" in b.themeIds)
    }
}
