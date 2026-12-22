package com.kitapkaydir.app

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.AppDatabase
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.data.DataPorter
import com.kitapkaydir.app.data.LibraryRepository
import com.kitapkaydir.app.data.OneriDenetimi
import com.kitapkaydir.app.data.Prefs
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.data.themeIds
import com.kitapkaydir.app.domain.Recommender
import com.kitapkaydir.app.domain.ZevkGeriBildirimi
import com.kitapkaydir.app.domain.ZevkGeriBildirimi.Neden
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * V9.2 zevk geri bildirimi ve öneri denetimi (KARARLAR #86, docs/yol-haritasi/V9-ara.md).
 * Senaryo herkese açık (TurkOkurTest ile aynı üç sevilen kitap). Sonuçlar zevk-geri-bildirimi-raporu.md'ye yazılır.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ZevkGeriBildirimiTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val books: List<Book> by lazy { CatalogInstaller.readAsset(context)!!.books }
    private val fav = listOf("Q43361", "Q180736", "Q208460").associateWith { UserBook(it, "READ", 5, updatedAt = 1_000L) }

    private fun top(user: Map<String, UserBook>, n: Int = 20) =
        Recommender.recommend(books, user, earlyHabit = false, seed = 7L, limit = n).map { it.book }

    private fun yanit(user: Map<String, UserBook>, b: Book, neden: Neden, t: Long, tema: String? = null) =
        user + (b.id to UserBook(b.id, ReadingStatus.NOT_INTERESTED.name, dropReason = ZevkGeriBildirimi.kodla(neden, tema), updatedAt = t))

    private fun yaz(satir: String) {
        File("build/outputs/screenshots").mkdirs()
        File("build/outputs/screenshots/zevk-geri-bildirimi-raporu.md").appendText("- $satir\n")
        println(satir)
    }

    @Test
    fun `neden kodu gidip gelir`() {
        for (n in Neden.entries) assertEquals(n, ZevkGeriBildirimi.coz(ZevkGeriBildirimi.kodla(n))!!.first)
        assertEquals(Neden.KONU to "macera", ZevkGeriBildirimi.coz(ZevkGeriBildirimi.kodla(Neden.KONU, "macera")))
        assertEquals(null, ZevkGeriBildirimi.coz("Sıkıcı geldi"))
        assertTrue(ZevkGeriBildirimi.yalnizKitap("neden:denetim") && ZevkGeriBildirimi.yalnizKitap("neden:kitap"))
    }

    @Test
    fun `geri bildirim yokken oneriler degismez`() {
        val recs = Recommender.recommend(books, fav, earlyHabit = false, seed = 7L, limit = 100)
        assertTrue("ceza terimi 0 olmalı", recs.all { (it.terms[Recommender.T_FB] ?: 0.0) == 0.0 })
        // Eski "ilgimi çekmedi" (nedensiz) kayıtlar da ceza katmanını açmaz.
        val ni = fav + ("Q1" to UserBook("Q1", ReadingStatus.NOT_INTERESTED.name, updatedAt = 2_000L))
        assertTrue(ZevkGeriBildirimi.kur(books, ni).bos)
    }

    @Test
    fun `yazar nedeni secilince o yazar ilk 20de sifir`() {
        var u: Map<String, UserBook> = fav
        val once = top(u)
        val yazarlar = once.map { it.author }.distinct().take(5)
        var t = 2_000L
        for (a in yazarlar) {
            val b = top(u, 200).first { it.author == a }
            u = yanit(u, b, Neden.YAZAR, t++)
            val k = top(u, 100).count { it.author == a }
            yaz("Yazar \"$a\" bana göre değil → ilk 20'de ${top(u).count { it.author == a }}, ilk 100'de $k")
            assertEquals("$a ilk 100'de olmamalı", 0, k)
        }
        // "Buna benzer kitaplar"da da çıkmaz.
        val hedef = books.first { it.id == "Q43361" }
        assertTrue(Recommender.similar(hedef, books, u, limit = 20).none { it.book.author in yazarlar })
        // Öğrenme: yazardan sonradan 5★ okunursa dışlama kalkar.
        val a = yazarlar.first()
        val sonra = books.first { it.author == a && u[it.id] == null }
        val geri = u + (sonra.id to UserBook(sonra.id, ReadingStatus.READ.name, 5, updatedAt = t + 10))
        assertTrue("sonradan sevilen yazar dışlanmamalı", a !in ZevkGeriBildirimi.kur(books, geri).yazarlar)
    }

    @Test
    fun `tur ve konu nedeni kademeli geri iter`() {
        val once = top(fav)
        val tur = once.groupingBy { it.category }.eachCount().maxBy { it.value }.key
        var u: Map<String, UserBook> = fav
        var onceki = once.count { it.category == tur }
        var t = 2_000L
        for (i in 1..3) {
            val b = top(u, 200).first { it.category == tur }
            u = yanit(u, b, Neden.TUR, t++)
            val simdi = top(u).count { it.category == tur }
            yaz("Tür \"$tur\" ×$i → ilk 20'de $simdi (başta ${once.count { it.category == tur }})")
            assertTrue("tür her yanıtta azalmalı ya da 0'da kalmalı", simdi < onceki || simdi == 0)
            onceki = simdi
        }
        val tema = once.flatMap { it.themeIds.take(3) }.groupingBy { it }.eachCount().maxBy { it.value }.key
        val b = top(fav, 200).first { tema in it.themeIds.take(3) }
        val k = yanit(fav, b, Neden.KONU, 3_000L, tema)
        val ilk = once.count { tema in it.themeIds.take(3) }
        val son = top(k).count { tema in it.themeIds.take(3) }
        yaz("Konu \"$tema\" ×1 → ilk 20'de $son (başta $ilk)")
        assertTrue("konu geri itilmeli", son < ilk)
    }

    @Test
    fun `yalnizca bu kitap genellenmez`() {
        val once = top(fav)
        val b = once.first()
        val u = yanit(fav, b, Neden.KITAP, 2_000L)
        val sonra = top(u)
        assertTrue(b !in sonra)
        // Aynı yazarın öteki kitapları cezalanmaz (nedensiz "ilgimi çekmedi"den farklı olarak).
        val r = Recommender.recommend(books, u, false, 7L, limit = 200).filter { it.book.author == b.author }
        assertTrue(r.all { (it.terms[Recommender.T_NI] ?: 0.0) == 0.0 && (it.terms[Recommender.T_FB] ?: 0.0) == 0.0 })
    }

    @Test
    fun `oneri denetimi kaydedilir yedege girer ve isaretler uygulanir`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        try {
            db.bookDao().upsertAll(books.take(50))
            val prefs = Prefs(context)
            val repo = LibraryRepository(db, prefs)
            val sira = OneriDenetimi.korSira(books.take(30), 42L)
            assertEquals(20, sira.size)
            assertEquals((1..20).toSet(), sira.map { it.first }.toSet())
            val isaretler = OneriDenetimi.Isaret.entries
            val tur = OneriDenetimi.Tur(1_234L, sira.mapIndexed { i, (s, b) -> OneriDenetimi.Kayit(b.id, b.title, b.author, s, isaretler[i % 4]) })
            repo.denetimiKaydet(tur)
            assertEquals(listOf(tur), prefs.denetimler.value)
            val durum = db.userBookDao().all().associateBy { it.bookId }
            for (k in tur.kayitlar) {
                when (k.isaret) {
                    OneriDenetimi.Isaret.OKUDUM -> assertEquals(ReadingStatus.READ.name, durum[k.bookId]?.status)
                    OneriDenetimi.Isaret.ILGIMI_CEKER -> assertEquals(ReadingStatus.WANT.name, durum[k.bookId]?.status)
                    OneriDenetimi.Isaret.ALAKASIZ -> assertEquals("neden:denetim", durum[k.bookId]?.dropReason)
                    OneriDenetimi.Isaret.TANIYORUM -> assertEquals(null, durum[k.bookId])
                }
            }
            // Yedek: dışa aktar → başka cihazda (boş ayar) geri yükle → aynı tur.
            val json = repo.exportJson()
            assertEquals(listOf(tur), DataPorter.parseJson(json).denetimler)
            prefs.setDenetimler(emptyList())
            repo.importJson(json)
            assertEquals(listOf(tur), prefs.denetimler.value)
            repo.importJson(json) // ikinci kez: yinelenmez
            assertEquals(1, prefs.denetimler.value.size)
            yaz("Öneri denetimi: 20 kayıt, işaretler uygulandı, yedekten geri yüklendi (alakasız %${(tur.alakasizOrani * 100).toInt()})")
        } finally {
            db.close()
        }
    }
}
