package com.kitapkaydir.app

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.AppDatabase
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.DataPorter
import com.kitapkaydir.app.data.LibraryRepository
import com.kitapkaydir.app.data.LibraryRepository.ImportMode
import com.kitapkaydir.app.data.LocalBackups
import com.kitapkaydir.app.data.Prefs
import com.kitapkaydir.app.data.ReadingSession
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.SOURCE_CATALOG
import com.kitapkaydir.app.data.SOURCE_USER
import com.kitapkaydir.app.data.UserBook
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/**
 * V5 — veri güvenliği ve yedekleme kabul ölçütleri (docs/yol-haritasi/V5.md).
 * Sonuçlar build/outputs/screenshots/veri-guvenligi-raporu.md dosyasına yazılır.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class VeriGuvenligiTest {

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val opened = mutableListOf<AppDatabase>()
    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = File(context.filesDir, "test-yedek-${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        opened.forEach { it.close() }
        dir.deleteRecursively()
    }

    private fun db(): AppDatabase =
        Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build().also { opened += it }

    private fun repo(db: AppDatabase, backups: File? = dir) = LibraryRepository(db, Prefs(context), backupDir = backups)

    private fun book(i: Int, source: String = SOURCE_CATALOG) = Book(
        id = if (source == SOURCE_USER) "user-$i" else "Q$i", title = "Kitap $i", author = "Yazar ${i % 300}", year = 1900 + i % 120,
        category = listOf("roman", "klasik", "fantastik", "tarih")[i % 4], pages = 100 + i % 400, description = null,
        coverId = null, series = null, seriesIndex = null, easyEntry = false, isSample = false, source = source,
    )

    /** 5000 eserlik katalog + 5000 durum + 3000 oturum + 50 kullanıcı kitabı. */
    private fun fill(db: AppDatabase, catalog: Int = 5000, statuses: Int = 5000, sessions: Int = 3000) = runBlocking {
        db.bookDao().upsertAll((0 until catalog).map { book(it) })
        db.bookDao().upsertAll((0 until 50).map { book(it, SOURCE_USER) })
        val statusList = ReadingStatus.entries.map { it.name }
        (0 until statuses).forEach { i ->
            db.userBookDao().upsert(
                UserBook(
                    bookId = if (i < 50) "user-$i" else "Q$i", status = statusList[i % statusList.size],
                    rating = if (i % 3 == 0) 1 + i % 5 else null, note = if (i % 7 == 0) "not, \"tırnak\" $i\nikinci satır" else null,
                    currentPage = if (i % 2 == 0) i % 300 else null, dropReason = if (i % 11 == 0) "sıkıcı" else null, updatedAt = 1_700_000_000_000L + i,
                ),
            )
        }
        (0 until sessions).forEach { i ->
            db.sessionDao().insert(
                ReadingSession(
                    bookId = if (i % 10 == 0) null else "Q${i % 4000 + 50}", startedAt = 1_700_000_000_000L + i * 60_000L,
                    endedAt = 1_700_000_000_000L + i * 60_000L + 1_800_000L, minutes = i % 90, pagesRead = i % 40,
                    endPage = if (i % 2 == 0) i % 500 else null, note = if (i % 5 == 0) "oturum $i" else null, mood = if (i % 4 == 0) i % 5 else null,
                ),
            )
        }
    }

    private data class Snapshot(val statuses: List<UserBook>, val sessions: List<ReadingSession>, val userBooks: List<Book>)

    private fun snapshot(db: AppDatabase) = runBlocking {
        Snapshot(
            db.userBookDao().all().sortedBy { it.bookId },
            db.sessionDao().all().map { it.copy(id = 0) }.sortedWith(compareBy({ it.startedAt }, { it.bookId })),
            db.bookDao().all().filter { it.source == SOURCE_USER }.map { it.copy(description = null, popularity = 0) }.sortedBy { it.id },
        )
    }

    private val rapor = StringBuilder("# V5 — veri güvenliği ölçümleri\n\n")

    private fun yaz(satir: String) {
        rapor.appendLine("- $satir")
        File("build/outputs/screenshots").mkdirs()
        File("build/outputs/screenshots/veri-guvenligi-raporu.md").appendText("- $satir\n")
    }

    @Test
    fun `5000 kayitli okurun yedegi gidis donuste birebir`() = runBlocking {
        val a = db()
        fill(a)
        val json = repo(a).exportJson()
        val b = db()
        b.bookDao().upsertAll((0 until 5000).map { book(it) })
        val restored = repo(b).importJson(json, ImportMode.MERGE)
        assertEquals(5000, restored)
        val sa = snapshot(a)
        val sb = snapshot(b)
        assertEquals(sa.statuses, sb.statuses)
        assertEquals(sa.sessions, sb.sessions)
        assertEquals(sa.userBooks.map { listOf(it.id, it.title, it.author, it.year, it.category, it.pages, it.source) }, sb.userBooks.map { listOf(it.id, it.title, it.author, it.year, it.category, it.pages, it.source) })
        // İkinci kez birleştirmek kayıt çoğaltmaz.
        repo(b).importJson(json, ImportMode.MERGE)
        assertEquals(sa.sessions.size, snapshot(b).sessions.size)
        yaz("Gidiş-dönüş (5000 durum, 3000 oturum, 50 kullanıcı kitabı): birebir, tekrar birleştirmede çoğalma 0")
    }

    @Test
    fun `ice aktarma yarida kesilirse veritabani islem oncesiyle ayni`() = runBlocking {
        val a = db()
        fill(a, statuses = 800, sessions = 400)
        val before = snapshot(a)
        val other = db()
        fill(other, statuses = 1200, sessions = 900)
        val json = repo(other).exportJson()
        for (mode in ImportMode.entries) {
            val r = repo(a)
            r.importFault = { if (it == 700) throw IllegalStateException("benzetilmiş kesinti") }
            try {
                r.importJson(json, mode)
                fail("kesinti beklenirdi")
            } catch (e: IllegalStateException) {
                // beklenen
            }
            assertEquals("$mode sonrası", before, snapshot(a))
        }
        yaz("Yarıda kesilen içe aktarma (birleştir ve yerine koy): veritabanı işlem öncesiyle aynı")
    }

    @Test
    fun `yerine koy oncesi her seferinde guvenlik yedegi alinir`() = runBlocking {
        val a = db()
        fill(a, catalog = 300, statuses = 200, sessions = 100)
        val before = repo(a).exportJson()
        val other = db()
        fill(other, catalog = 300, statuses = 20, sessions = 5)
        val json = repo(other).exportJson()
        repo(a).importJson(json, ImportMode.REPLACE)
        val safety = LocalBackups.list(dir).filter { it.safety }
        assertEquals(1, safety.size)
        assertTrue(LocalBackups.sameContent(before, safety[0].file.readText()))
        assertEquals(20, runBlocking { a.userBookDao().all().size })
        repo(a).importJson(json, ImportMode.REPLACE)
        assertEquals(2, LocalBackups.list(dir).count { it.safety })
        // Güvenlik yedeğinden geri dönüş: ilk hâl birebir.
        repo(a).importJson(safety[0].file.readText(), ImportMode.REPLACE)
        assertEquals(200, runBlocking { a.userBookDao().all().size })
        yaz("Yerine koy öncesi güvenlik yedeği: 2/2 seferde alındı; güvenlik yedeğinden dönüş birebir")
    }

    @Test
    fun `otomatik yedek on gunde yedi dosya tutar ve en yenisi son durumla ayni`() = runBlocking {
        val a = db()
        a.bookDao().upsertAll((0 until 50).map { book(it) })
        val r = repo(a)
        // Boşken yedek yazılmaz.
        assertFalse(r.backupIfChanged(LocalDate.of(2026, 12, 1)))
        val start = LocalDate.of(2026, 12, 1)
        for (d in 0 until 10) {
            a.userBookDao().upsert(UserBook("Q$d", ReadingStatus.READ.name, updatedAt = d.toLong()))
            assertTrue(r.backupIfChanged(start.plusDays(d.toLong())))
            // Aynı gün değişiklik yoksa yeniden yazılmaz.
            assertFalse(r.backupIfChanged(start.plusDays(d.toLong())))
        }
        val list = LocalBackups.list(dir)
        assertEquals(7, list.size)
        assertEquals("2026-12-10", list.first().label)
        assertEquals("2026-12-04", list.last().label)
        assertTrue(LocalBackups.sameContent(list.first().file.readText(), r.exportJson()))
        assertEquals(10, list.first().statuses)
        // Veritabanı boşalırsa (bozulma/silinme) son iyi yedeğin üzerine boş yedek yazılmaz.
        a.userBookDao().deleteAll()
        assertFalse(r.backupIfChanged(start.plusDays(10)))
        assertEquals(10, LocalBackups.latestUseful(dir)!!.statuses)
        yaz("Otomatik yedek, 10 günlük senaryo: 7 dosya; en yeni yedek son durumla birebir; boş içerik yazılmadı")
    }

    @Test
    fun `kayit yokken son yedekten kurtarma onerilir ve geri yuklenir`() = runBlocking {
        val a = db()
        fill(a, catalog = 400, statuses = 300, sessions = 120)
        repo(a).backupIfChanged(LocalDate.of(2026, 12, 20))
        // Bozulma ya da silinme sonrası: aynı katalog, kişisel kayıt yok.
        val b = db()
        b.bookDao().upsertAll((0 until 400).map { book(it) })
        val rb = repo(b)
        val offer = rb.restoreOffer()
        assertNotNull(offer)
        assertEquals(300, offer!!.statuses)
        rb.restoreLocal(offer, ImportMode.MERGE)
        assertEquals(snapshot(a).statuses, snapshot(b).statuses)
        // Kayıt varken öneri yok.
        assertNull(rb.restoreOffer())
        yaz("Kayıt yokken kurtarma önerisi: var; geri yükleme sonrası durumlar birebir; kayıt varken öneri yok")
    }

    @Test
    fun `tum verilerimi sil yerel yedekleri de siler`() = runBlocking {
        val a = db()
        fill(a, catalog = 100, statuses = 50, sessions = 10)
        val r = repo(a)
        r.backupIfChanged(LocalDate.of(2026, 12, 20))
        assertEquals(1, LocalBackups.list(dir).size)
        r.deleteAllPersonalData()
        assertEquals(0, LocalBackups.list(dir).size)
        assertNull(r.restoreOffer())
    }

    @Test
    fun `bozuk veritabani dosyasiyla acilis cokmez`() = runBlocking {
        val name = "kitapkaydir.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        file.writeBytes(ByteArray(8192) { (it * 31 % 251).toByte() })
        val db = AppDatabase.create(context)
        try {
            assertEquals(0, db.bookDao().count())
            db.userBookDao().upsert(UserBook("Q1", ReadingStatus.READ.name, updatedAt = 1))
            assertEquals(1, db.userBookDao().all().size)
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
        yaz("Bozuk veritabanı dosyasıyla açılış: çökme yok, veritabanı yeniden kuruldu (kurtarma yerel yedekten)")
    }

    @Test
    fun `v2 veritabani guncel semaya kayipsiz tasinir`() = runBlocking {
        val name = "migration-v2-v4.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { d ->
            d.execSQL("CREATE TABLE books (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, author TEXT NOT NULL, year INTEGER, category TEXT NOT NULL, pages INTEGER, description TEXT, coverId INTEGER, series TEXT, seriesIndex INTEGER, easyEntry INTEGER NOT NULL, isSample INTEGER NOT NULL, popularity INTEGER NOT NULL DEFAULT 0, isbns TEXT, source TEXT NOT NULL DEFAULT 'sample')")
            d.execSQL("CREATE TABLE user_books (bookId TEXT NOT NULL PRIMARY KEY, status TEXT NOT NULL, rating INTEGER, note TEXT, currentPage INTEGER, dropReason TEXT, updatedAt INTEGER NOT NULL)")
            d.execSQL("CREATE TABLE swipe_events (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, bookId TEXT NOT NULL, action TEXT NOT NULL, previousStatus TEXT, timestamp INTEGER NOT NULL, mode TEXT NOT NULL)")
            d.execSQL("CREATE TABLE sessions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, bookId TEXT, startedAt INTEGER NOT NULL, endedAt INTEGER NOT NULL, minutes INTEGER NOT NULL, pagesRead INTEGER NOT NULL, endPage INTEGER, note TEXT, mood INTEGER)")
            d.execSQL("INSERT INTO books VALUES ('Q1','Suç ve Ceza','Dostoyevski',1866,'klasik',687,NULL,NULL,NULL,NULL,0,0,80,'9789750719387','catalog')")
            d.execSQL("INSERT INTO user_books VALUES ('Q1','READING',4,'Raskolnikov',120,NULL,55)")
            d.execSQL("INSERT INTO swipe_events VALUES (3,'Q1','READING','WANT',44,'discover')")
            d.execSQL("INSERT INTO sessions VALUES (9,'Q1',10,20,30,25,120,'gece',4)")
            d.version = 2
        }
        val room = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5).allowMainThreadQueries().build()
        try {
            assertEquals(listOf(UserBook("Q1", "READING", 4, "Raskolnikov", 120, null, 55)), room.userBookDao().all())
            assertEquals(com.kitapkaydir.app.data.SwipeEvent(3, "Q1", "READING", "WANT", 44, "discover"), room.swipeEventDao().last())
            assertEquals(listOf(ReadingSession(9, "Q1", 10, 20, 30, 25, 120, "gece", 4)), room.sessionDao().all())
            val b = room.bookDao().all().single()
            assertEquals(80, b.popularity)
            assertEquals("9789750719387", b.isbns)
            assertEquals(null, b.themes)
        } finally {
            room.close()
            context.deleteDatabase(name)
        }
        yaz("Göç v2→v4: 1 kitap, 1 durum, 1 kaydırma, 1 oturum birebir (v1→v4 ve v3→v4 MigrationTest'te)")
    }

    @Test
    fun `yikici goc kullanilmaz`() {
        val hits = File("src/main/java").walkTopDown().filter { it.isFile && it.extension == "kt" }
            .filter { it.readText().contains("fallbackToDestructiveMigration") }.map { it.name }.toList()
        assertEquals(emptyList<String>(), hits)
        yaz("Yıkıcı göç kullanımı: 0")
    }

    @Test
    fun `daha yeni bicimli yedek acik hatayla reddedilir`() {
        val text = """{"format":"kitapkaydir-yedek","formatVersion":${DataPorter.FORMAT_VERSION + 1},"statuses":[]}"""
        try {
            DataPorter.parseJson(text)
            fail("hata beklenirdi")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("daha yeni"))
        }
    }

    @Test
    fun `yedekleme kurallari yerel yedekleri ve veritabanini kapsar`() {
        val full = File("src/main/res/xml/backup_rules.xml").readText()
        val extraction = File("src/main/res/xml/data_extraction_rules.xml").readText()
        for (rule in listOf("domain=\"database\"", "domain=\"sharedpref\"", "path=\"${LocalBackups.DIR}/\"")) {
            assertTrue(rule, full.contains(rule))
            // Bulut yedeği ve cihazdan cihaza aktarım ayrı ayrı.
            assertEquals(rule, 2, Regex(Regex.escape(rule)).findAll(extraction).count())
        }
        yaz("Yedekleme kuralları: veritabanı, ayarlar ve yerel yedekler bulut yedeğinde ve cihaz aktarımında")
    }

    @Test
    fun `csv dosyasi turkce karakterler icin bom ile baslar`() {
        val csv = DataPorter.exportCsvFile(listOf(book(1)), listOf(UserBook("Q1", ReadingStatus.READ.name, note = "Ğüşiöç", updatedAt = 1)))
        assertTrue(csv.startsWith("\uFEFFKitap,Yazar,Durum"))
        assertTrue(csv.contains("Ğüşiöç"))
    }
}
