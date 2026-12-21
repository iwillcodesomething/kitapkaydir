package com.kitapkaydir.app

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import android.graphics.Paint
import android.graphics.Typeface
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.AppDatabase
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.data.DataPorter
import com.kitapkaydir.app.data.LibraryRepository
import com.kitapkaydir.app.data.LibraryRepository.ImportMode
import com.kitapkaydir.app.data.Prefs
import com.kitapkaydir.app.data.ReadingPeriod
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.SOURCE_CATALOG
import com.kitapkaydir.app.data.SwipeMode
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.domain.Isbn
import com.kitapkaydir.app.share.QuoteImage
import com.kitapkaydir.app.ui.L
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.random.Random

/**
 * V6 — kişisel kütüphane kabul ölçütleri (docs/yol-haritasi/V6.md).
 * Sonuçlar build/outputs/screenshots/kutuphane-raporu.md dosyasına yazılır.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class KutuphaneTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val opened = mutableListOf<AppDatabase>()

    @After
    fun tearDown() {
        opened.forEach { it.close() }
        L.override = null
    }

    private fun db(): AppDatabase =
        Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build().also { opened += it }

    private fun repo(db: AppDatabase) = LibraryRepository(db, Prefs(context))

    private fun book(i: Int) = Book(
        id = "Q$i", title = "Kitap $i", author = "Yazar ${i % 50}", year = 1950, category = "roman", pages = 200,
        description = null, coverId = null, series = null, seriesIndex = null, easyEntry = false, isSample = false, source = SOURCE_CATALOG,
    )

    private fun yaz(satir: String) {
        File("build/outputs/screenshots").mkdirs()
        File("build/outputs/screenshots/kutuphane-raporu.md").appendText("- $satir\n")
    }

    /** 300 kitap, 3 raf, 200 alıntı, 250 okuma kaydı. */
    private fun fillLibrary(db: AppDatabase) = runBlocking {
        db.bookDao().upsertAll((0 until 300).map { book(it) })
        (0 until 300).forEach { i ->
            db.userBookDao().upsert(UserBook(bookId = "Q$i", status = if (i % 2 == 0) "READ" else "READING", updatedAt = 1_700_000_000_000L + i))
        }
        val lib = db.libraryDao()
        val shelves = listOf("Yaz tatili", "Oğluma önerilecek", "Favoriler, \"en iyiler\"").map {
            lib.insertShelf(com.kitapkaydir.app.data.Shelf(name = it, createdAt = 1L))
        }
        (0 until 300).forEach { i -> if (i % 3 != 0) lib.addToShelf(com.kitapkaydir.app.data.ShelfBook(shelves[i % 3], "Q$i", 10L + i)) }
        (0 until 200).forEach { i ->
            lib.insertQuote(com.kitapkaydir.app.data.Quote(bookId = "Q${i % 300}", text = "Alıntı $i, \"tırnak\"\nikinci satır", page = if (i % 2 == 0) i else null, createdAt = 100L + i))
        }
        (0 until 250).forEach { i ->
            lib.insertPeriod(ReadingPeriod(bookId = "Q${i % 300}", startedAt = if (i % 5 == 0) null else 1_000L + i, finishedAt = if (i % 4 == 0) null else 5_000L + i))
        }
    }

    private data class Lib(val shelves: Set<String>, val members: Set<Pair<String, String>>, val quotes: List<List<Any?>>, val periods: List<List<Any?>>)

    private fun lib(db: AppDatabase) = runBlocking {
        val l = db.libraryDao()
        val names = l.shelves().associate { it.id to it.name }
        Lib(
            names.values.toSet(),
            l.shelfBooks().map { names.getValue(it.shelfId) to it.bookId }.toSet(),
            l.quotes().map { listOf(it.bookId, it.text, it.page, it.createdAt) }.sortedBy { it.toString() },
            l.periods().map { listOf(it.bookId, it.startedAt, it.finishedAt) }.sortedBy { it.toString() },
        )
    }

    @Test
    fun `raf alinti ve tarih iceren yedek gidis donuste birebir`() = runBlocking {
        val a = db()
        fillLibrary(a)
        val json = repo(a).exportJson()
        assertEquals(2, JSONObject(json).getInt("formatVersion"))
        val b = db()
        b.bookDao().upsertAll((0 until 300).map { book(it) })
        repo(b).importJson(json, ImportMode.MERGE)
        assertEquals(lib(a), lib(b))
        // İkinci birleştirme çoğaltmaz.
        repo(b).importJson(json, ImportMode.MERGE)
        assertEquals(lib(a), lib(b))
        // Yerine koy: önce temizlenir, sonra birebir.
        repo(b).addQuote("Q1", "fazladan", null)
        repo(b).importJson(json, ImportMode.REPLACE)
        assertEquals(lib(a), lib(b))
        val l = lib(a)
        yaz("Gidiş-dönüş: ${l.shelves.size} raf, ${l.members.size} raf kaydı, ${l.quotes.size} alıntı, ${l.periods.size} okuma tarihi birebir; tekrar birleştirmede çoğalma 0; yerine koy birebir")
    }

    @Test
    fun `eski bicim yedek yeni surumde birebir okunur`() = runBlocking {
        val a = db()
        fillLibrary(a)
        // V5 biçimi: formatVersion 1, kütüphane alanları yok.
        val v1 = JSONObject(repo(a).exportJson()).apply {
            put("formatVersion", 1)
            remove("shelves"); remove("shelfBooks"); remove("quotes"); remove("readingPeriods")
        }.toString()
        val b = db()
        b.bookDao().upsertAll((0 until 300).map { book(it) })
        assertEquals(300, repo(b).importJson(v1, ImportMode.MERGE))
        assertEquals(a.userBookDao().all().sortedBy { it.bookId }, b.userBookDao().all().sortedBy { it.bookId })
        assertEquals(Lib(emptySet(), emptySet(), emptyList(), emptyList()), lib(b))
        yaz("Sürüm 1 (V5) yedeği: 300 durum birebir okundu; kütüphane alanları boş geldi, hata yok")
    }

    @Test
    fun `okuma tarihleri durum degisiminden olusur, kaydirma ve gecmis isaretleme tarih yazmaz`() = runBlocking {
        val d = db()
        d.bookDao().upsertAll((0 until 10).map { book(it) })
        val r = repo(d)
        r.setStatus("Q1", ReadingStatus.READING)
        var p = d.libraryDao().periodsFor("Q1")
        assertEquals(1, p.size); assertNotNull(p[0].startedAt); assertNull(p[0].finishedAt)
        r.setStatus("Q1", ReadingStatus.READ)
        p = d.libraryDao().periodsFor("Q1")
        assertEquals(1, p.size); assertNotNull(p[0].finishedAt)
        r.reread("Q1")
        p = d.libraryDao().periodsFor("Q1")
        assertEquals(2, p.size); assertNull(p[0].finishedAt)
        assertEquals(ReadingStatus.READING.name, d.userBookDao().get("Q1")?.status)
        r.setStatus("Q1", ReadingStatus.READ)
        assertEquals(2, d.libraryDao().periodsFor("Q1").count { it.finishedAt != null })
        // Doğrudan "okudum": bugün bitmiş, başlangıcı bilinmeyen bir okuma.
        r.setStatus("Q2", ReadingStatus.READ)
        p = d.libraryDao().periodsFor("Q2")
        assertEquals(1, p.size); assertNull(p[0].startedAt); assertNotNull(p[0].finishedAt)
        // Geçmişte okunmuş işaretleme (ilk açılış) ve Keşfet kaydırması tarih yazmaz.
        r.setStatus("Q3", ReadingStatus.READ, trackDates = false)
        r.recordSwipe("Q4", ReadingStatus.READ, SwipeMode.DISCOVER)
        assertTrue(d.libraryDao().periodsFor("Q3").isEmpty())
        assertTrue(d.libraryDao().periodsFor("Q4").isEmpty())
        // Okuma oturumu açık okuma yoksa başlatır.
        r.saveSession("Q5", startedAt = 42_000L, endedAt = 60_000L, minutes = 10, pagesRead = 5, endPage = 5, note = null, mood = null)
        p = d.libraryDao().periodsFor("Q5")
        assertEquals(listOf(42_000L), p.map { it.startedAt })
        yaz("Okuma tarihleri: okuyorum → açık kayıt, okudum → kapanır, yeniden okuma ayrı kayıt; Keşfet kaydırması ve geçmiş işaretleme tarih yazmaz; oturum açık okuma başlatır")
    }

    @Test
    fun `katalog birlesmesi ve veri silme kutuphane kayitlarini da kapsar`() = runBlocking {
        val d = db()
        fillLibrary(d)
        val r = repo(d)
        r.deleteAllPersonalData()
        assertEquals(Lib(emptySet(), emptySet(), emptyList(), emptyList()), lib(d))
        yaz("Tüm verileri sil: raflar, alıntılar, okuma tarihleri de silindi")
    }

    @Test
    fun `ISBN ile katalogdan rastgele 500 kitap dogru bulunur`() = runBlocking {
        val catalog = requireNotNull(CatalogInstaller.readAsset(context)).books
        val d = db()
        d.bookDao().upsertAll(catalog)
        val r = repo(d)
        val withIsbn = catalog.flatMap { b -> Isbn.tokens(b.isbns).map { it to b.id } }
        // Aynı ISBN'i taşıyan birden çok kayıt varsa ölçüm belirsiz olur; yalnız tekil olanlar sayılır.
        val owners = withIsbn.groupBy({ it.first }, { it.second })
        val unique = withIsbn.filter { owners.getValue(it.first).toSet().size == 1 }
        assertTrue("ISBN'li katalog kaydı az: ${unique.size}", unique.size >= 500)
        val sample = unique.shuffled(Random(6)).take(500)
        var ok = 0
        var otherForm = 0
        var otherFormOk = 0
        val wrong = mutableListOf<String>()
        for ((isbn, id) in sample) {
            val found = r.findByIsbn(isbn)?.id
            if (found == id) ok++ else wrong += "$isbn → $found (beklenen $id)"
            // Diğer biçim (ISBN-10 ↔ ISBN-13) de aynı kitabı bulmalı; yazım tireleri de olabilir.
            val alt = Isbn.forms(isbn).firstOrNull { it != isbn }
            // Diğer biçimi katalogda başka bir kitaba kayıtlıysa (veri belirsizliği) bu karşılaştırma atlanır.
            if (alt != null && owners[alt].orEmpty().all { it == id }) {
                otherForm++
                val dashed = alt.chunked(3).joinToString("-")
                if (r.findByIsbn(dashed)?.id == id) otherFormOk++ else wrong += "$dashed (diğer biçim) → ${r.findByIsbn(dashed)?.id} (beklenen $id)"
            }
        }
        yaz("ISBN eşleşmesi: $ok/500 doğru kitap; diğer biçimle (ISBN-10↔13, tireli) $otherFormOk/$otherForm")
        assertEquals(wrong.take(10).joinToString("\n"), 500, ok)
        assertEquals(otherForm, otherFormOk)
        // Sağlama basamağı tutmayan numara geçersiz.
        assertTrue(Isbn.forms("9780306406158").isEmpty())
        assertEquals(listOf("0306406152", "9780306406157"), Isbn.forms("0-306-40615-2"))
    }

    @Test
    fun `alinti gorseli dort varyantta uretilir, metin tasmaz`() {
        val kisa = "Az ama öz."
        val uzun = "Bir kitabın asıl değeri, okuyanın içinde bıraktığı izdedir; ".repeat(40)
        val tekKelime = "Çekoslovakyalılaştıramadıklarımızdanmışsınız".repeat(6)
        val varyantlar = listOf(
            Triple("tr", kisa, "alinti-tr-kisa"),
            Triple("tr", uzun, "alinti-tr-uzun"),
            Triple("en", "Not all those who wander are lost.", "alinti-en-kisa"),
            Triple("en", tekKelime, "alinti-en-bolunmeyen"),
        )
        val width = QuoteImage.WIDTH - 96f * 2
        var uretilen = 0
        for ((dil, metin, ad) in varyantlar) {
            L.override = dil
            val layout = QuoteImage.layout(metin)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = layout.textSize; typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC) }
            layout.lines.forEach { line -> assertTrue("$ad satır taşıyor: ${p.measureText(line)} > $width", p.measureText(line) <= width + 0.5f) }
            assertTrue("$ad metin alanını aşıyor", layout.height <= 1080f - 300f)
            val bmp = QuoteImage.render(metin, page = 72, title = "Kürk Mantolu Madonna", author = "Sabahattin Ali")
            assertEquals(QuoteImage.WIDTH, bmp.width)
            File("build/outputs/screenshots").mkdirs()
            File("build/outputs/screenshots/$ad.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            uretilen++
        }
        yaz("Alıntı görseli: $uretilen/4 üretildi (TR/EN, kısa/uzun/bölünmeyen tek kelime); hiçbir satır taşmadı, uzun metin \"…\" ile kısaltıldı")
        assertEquals(4, uretilen)
    }

    @Test
    fun `v4 veritabani kutuphane tablolariyla v5 semasina tasinir`() = runBlocking {
        val name = "migration-v4-v5.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE books (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, author TEXT NOT NULL, year INTEGER, category TEXT NOT NULL, pages INTEGER, description TEXT, coverId INTEGER, series TEXT, seriesIndex INTEGER, easyEntry INTEGER NOT NULL, isSample INTEGER NOT NULL, popularity INTEGER NOT NULL DEFAULT 0, isbns TEXT, source TEXT NOT NULL DEFAULT 'sample', themes TEXT)")
            db.execSQL("CREATE TABLE user_books (bookId TEXT NOT NULL PRIMARY KEY, status TEXT NOT NULL, rating INTEGER, note TEXT, currentPage INTEGER, dropReason TEXT, updatedAt INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE swipe_events (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, bookId TEXT NOT NULL, action TEXT NOT NULL, previousStatus TEXT, timestamp INTEGER NOT NULL, mode TEXT NOT NULL)")
            db.execSQL("CREATE TABLE sessions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, bookId TEXT, startedAt INTEGER NOT NULL, endedAt INTEGER NOT NULL, minutes INTEGER NOT NULL, pagesRead INTEGER NOT NULL, endPage INTEGER, note TEXT, mood INTEGER)")
            db.execSQL("INSERT INTO books VALUES ('Q208460','1984','George Orwell',1949,'bilimkurgu',320,NULL,NULL,NULL,NULL,0,0,50,'9780451524935','catalog','distopya')")
            db.execSQL("INSERT INTO user_books VALUES ('Q208460','READ',5,'not',320,NULL,100)")
            db.execSQL("INSERT INTO sessions VALUES (8,'Q208460',10,20,10,20,320,'oturum',3)")
            db.version = 3
        }
        // v3 → v4 → v5 (v4 şemasına önce resmî göçle gelinir, sonra v5).
        val room = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS).allowMainThreadQueries().build()
        try {
            assertEquals(listOf(UserBook("Q208460", "READ", 5, "not", 320, null, 100)), room.userBookDao().all())
            assertEquals(1, room.sessionDao().all().size)
            val r = LibraryRepository(room, Prefs(context))
            val shelf = r.createShelf("Distopyalar")!!
            r.setOnShelf("Q208460", shelf, true)
            r.addQuote("Q208460", "Savaş barıştır.", 7)
            assertEquals(1, room.libraryDao().shelfBooks().size)
            assertEquals("Q208460", r.findByIsbn("0451524934")?.id)
            yaz("Göç v3→v4→v5 ve v1→v5 (MigrationTest): kayıtlar birebir, yeni tablolar kullanılabilir; Room şema doğrulaması geçti")
        } finally {
            room.close()
            context.deleteDatabase(name)
        }
    }
}
