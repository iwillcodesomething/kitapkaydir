package com.kitapkaydir.app

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.AppDatabase
import com.kitapkaydir.app.data.SOURCE_SAMPLE
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Faz 1 (v1) veritabanının güncel şemaya (v4) veri kaybı olmadan taşındığını doğrular. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MigrationTest {

    @Test
    fun `v1 veritabani guncel semaya kayipsiz tasinir`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val name = "migration-test.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }

        // Faz 1'deki Room şemasının aynısı.
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE IF NOT EXISTS `books` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `author` TEXT NOT NULL, `year` INTEGER, `category` TEXT NOT NULL, `pages` INTEGER, `description` TEXT, `coverId` INTEGER, `series` TEXT, `seriesIndex` INTEGER, `easyEntry` INTEGER NOT NULL, `isSample` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL("CREATE TABLE IF NOT EXISTS `user_books` (`bookId` TEXT NOT NULL, `status` TEXT NOT NULL, `rating` INTEGER, `note` TEXT, `currentPage` INTEGER, `dropReason` TEXT, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`bookId`))")
            db.execSQL("CREATE TABLE IF NOT EXISTS `swipe_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `bookId` TEXT NOT NULL, `action` TEXT NOT NULL, `previousStatus` TEXT, `timestamp` INTEGER NOT NULL, `mode` TEXT NOT NULL)")
            db.execSQL("CREATE TABLE IF NOT EXISTS `sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `bookId` TEXT, `startedAt` INTEGER NOT NULL, `endedAt` INTEGER NOT NULL, `minutes` INTEGER NOT NULL, `pagesRead` INTEGER NOT NULL, `endPage` INTEGER, `note` TEXT, `mood` INTEGER)")
            db.execSQL("INSERT INTO books VALUES ('kurk-mantolu-madonna','Kürk Mantolu Madonna','Sabahattin Ali',1943,'turk',NULL,NULL,NULL,NULL,NULL,1,1)")
            db.execSQL("INSERT INTO user_books VALUES ('kurk-mantolu-madonna','READING',NULL,'not',64,NULL,1)")
            db.execSQL("INSERT INTO sessions (bookId,startedAt,endedAt,minutes,pagesRead,endPage,note,mood) VALUES ('kurk-mantolu-madonna',1,2,20,12,64,'Raif Efendi',3)")
            db.version = 1
        }

        val room = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5)
            .allowMainThreadQueries()
            .build()
        runBlocking {
            val books = room.bookDao().observeAll().first()
            assertEquals(1, books.size)
            assertEquals(0, books[0].popularity)
            assertEquals(SOURCE_SAMPLE, books[0].source)
            // v3: temalar henüz analiz edilmedi.
            assertEquals(null, books[0].themes)
            assertEquals(64, room.userBookDao().get("kurk-mantolu-madonna")?.currentPage)
            assertEquals(1, room.sessionDao().observeAll().first().size)
        }
        room.close()
    }
    @Test
    fun `v3 kullanici kayitlari v4 semasinda birebir korunur`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val name = "migration-v3-v4.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE books (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, author TEXT NOT NULL, year INTEGER, category TEXT NOT NULL, pages INTEGER, description TEXT, coverId INTEGER, series TEXT, seriesIndex INTEGER, easyEntry INTEGER NOT NULL, isSample INTEGER NOT NULL, popularity INTEGER NOT NULL DEFAULT 0, isbns TEXT, source TEXT NOT NULL DEFAULT 'sample', themes TEXT)")
            db.execSQL("CREATE TABLE user_books (bookId TEXT NOT NULL PRIMARY KEY, status TEXT NOT NULL, rating INTEGER, note TEXT, currentPage INTEGER, dropReason TEXT, updatedAt INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE swipe_events (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, bookId TEXT NOT NULL, action TEXT NOT NULL, previousStatus TEXT, timestamp INTEGER NOT NULL, mode TEXT NOT NULL)")
            db.execSQL("CREATE TABLE sessions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, bookId TEXT, startedAt INTEGER NOT NULL, endedAt INTEGER NOT NULL, minutes INTEGER NOT NULL, pagesRead INTEGER NOT NULL, endPage INTEGER, note TEXT, mood INTEGER)")
            db.execSQL("INSERT INTO books VALUES ('Q208460','1984','George Orwell',1949,'bilimkurgu',320,NULL,NULL,NULL,NULL,0,0,50,NULL,'catalog','distopya')")
            db.execSQL("INSERT INTO books VALUES ('user-1','Kendi kitabım','Yazar',NULL,'roman',NULL,NULL,NULL,NULL,NULL,0,0,0,NULL,'user',NULL)")
            db.execSQL("INSERT INTO user_books VALUES ('Q208460','READ',5,'not',320,NULL,100)")
            db.execSQL("INSERT INTO user_books VALUES ('user-1','DROPPED',NULL,'özel not',12,'neden',200)")
            db.execSQL("INSERT INTO swipe_events VALUES (7,'Q208460','READ','WANT',99,'archive')")
            db.execSQL("INSERT INTO sessions VALUES (8,'Q208460',10,20,10,20,320,'oturum',3)")
            db.version = 3
        }
        val room = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5).allowMainThreadQueries().build()
        try {
            runBlocking {
                assertEquals(listOf(
                    com.kitapkaydir.app.data.UserBook("Q208460", "READ", 5, "not", 320, null, 100),
                    com.kitapkaydir.app.data.UserBook("user-1", "DROPPED", null, "özel not", 12, "neden", 200),
                ), room.userBookDao().all().sortedBy { it.bookId })
                assertEquals(com.kitapkaydir.app.data.SwipeEvent(7, "Q208460", "READ", "WANT", 99, "archive"), room.swipeEventDao().last())
                assertEquals(listOf(com.kitapkaydir.app.data.ReadingSession(8, "Q208460", 10, 20, 10, 20, 320, "oturum", 3)), room.sessionDao().all())
                val books = room.bookDao().all()
                assertEquals(setOf("Q208460", "user-1"), books.map { it.id }.toSet())
                assertEquals("distopya", books.first { it.id == "Q208460" }.themes)
                assertEquals("user", books.first { it.id == "user-1" }.source)
                books.forEach {
                    assertEquals(null, it.audience)
                    assertEquals(null, it.minAge)
                    assertEquals(false, it.adult)
                    assertEquals(null, it.aliases)
                }
            }
            java.io.File("build/outputs/screenshots/goc-raporu.md").apply { parentFile?.mkdirs() }
                .writeText("# Room 3→4 göçü: BAŞARILI\n2 kitap, 2 kullanıcı kaydı, 1 kaydırma, 1 oturum birebir korundu.\n")
        } finally {
            room.close()
            context.deleteDatabase(name)
        }
    }

}
