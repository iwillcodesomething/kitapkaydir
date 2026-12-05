package com.kitapkaydir.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT COUNT(*) FROM books")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(books: List<Book>)

    @Query("SELECT * FROM books")
    fun observeAll(): Flow<List<Book>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(books: List<Book>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(book: Book)

    /** Kullanıcının hiç ilişki kurmadığı örnek kitapları siler. */
    @Query("DELETE FROM books WHERE isSample = 1 AND id NOT IN (SELECT bookId FROM user_books)")
    suspend fun deleteUnusedSamples()

    @Query("SELECT * FROM books WHERE isbns LIKE '%' || :isbn || '%' LIMIT 1")
    suspend fun findByIsbn(isbn: String): Book?

    @Query("SELECT * FROM books WHERE source = 'user'")
    suspend fun userAdded(): List<Book>

    @Query("SELECT * FROM books")
    suspend fun all(): List<Book>

    /** Okur profiline sinyal veren ama henüz teması çıkarılmamış eserler (en yeni işaretlenen önce). */
    @Query(
        "SELECT b.* FROM books b JOIN user_books u ON u.bookId = b.id " +
            "WHERE b.themes IS NULL AND u.status IN ('READ','READING','WANT','DROPPED') " +
            "ORDER BY u.updatedAt DESC LIMIT :limit",
    )
    suspend fun needingAnalysis(limit: Int): List<Book>

    @Query("UPDATE books SET themes = :themes, pages = COALESCE(pages, :pages), coverId = COALESCE(coverId, :coverId) WHERE id = :id")
    suspend fun setAnalysis(id: String, themes: String, pages: Int?, coverId: Long?)

    @Query("SELECT id, themes FROM books WHERE themes IS NOT NULL")
    suspend fun analyzedThemes(): List<IdThemes>

    @Query("DELETE FROM books WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM books WHERE source = 'user'")
    suspend fun deleteUserAdded()
}

@Dao
interface UserBookDao {
    @Query("SELECT * FROM user_books")
    fun observeAll(): Flow<List<UserBook>>

    @Query("SELECT * FROM user_books WHERE bookId = :bookId")
    suspend fun get(bookId: String): UserBook?

    @Upsert
    suspend fun upsert(userBook: UserBook)

    @Query("DELETE FROM user_books WHERE bookId = :bookId")
    suspend fun delete(bookId: String)

    @Query("SELECT * FROM user_books")
    suspend fun all(): List<UserBook>

    /** Durum kaydını başka bir kitap kimliğine taşır (örnek/çevrim içi kayıt → katalog eseri). */
    @Query("UPDATE OR IGNORE user_books SET bookId = :to WHERE bookId = :from")
    suspend fun moveTo(from: String, to: String)

    @Query("DELETE FROM user_books")
    suspend fun deleteAll()
}

@Dao
interface SwipeEventDao {
    @Insert
    suspend fun insert(event: SwipeEvent): Long

    @Query("SELECT * FROM swipe_events ORDER BY id DESC LIMIT 1")
    suspend fun last(): SwipeEvent?

    @Query("DELETE FROM swipe_events WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COUNT(*) FROM swipe_events WHERE timestamp >= :since AND mode = :mode")
    fun observeCountSince(since: Long, mode: String): Flow<Int>

    @Query("DELETE FROM swipe_events")
    suspend fun deleteAll()

    @Query("UPDATE swipe_events SET bookId = :to WHERE bookId = :from")
    suspend fun moveTo(from: String, to: String)
}

@Dao
interface SessionDao {
    @Insert
    suspend fun insert(session: ReadingSession): Long

    @Query("SELECT * FROM sessions ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<ReadingSession>>

    @Query("SELECT * FROM sessions ORDER BY startedAt DESC")
    suspend fun all(): List<ReadingSession>

    @Query("SELECT COUNT(*) FROM sessions WHERE startedAt >= :since AND (minutes >= 5 OR pagesRead >= 1)")
    suspend fun countReadingSince(since: Long): Int

    @Query("DELETE FROM sessions")
    suspend fun deleteAll()

    @Query("UPDATE sessions SET bookId = :to WHERE bookId = :from")
    suspend fun moveTo(from: String, to: String)
}

@Database(
    entities = [Book::class, UserBook::class, SwipeEvent::class, ReadingSession::class],
    version = 4,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun userBookDao(): UserBookDao
    abstract fun swipeEventDao(): SwipeEventDao
    abstract fun sessionDao(): SessionDao

    companion object {
        /** v1 -> v2: popülerlik, ISBN ve kaynak sütunları (Faz 2). */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN popularity INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE books ADD COLUMN isbns TEXT")
                db.execSQL("ALTER TABLE books ADD COLUMN source TEXT NOT NULL DEFAULT 'sample'")
            }
        }

        /** v2 -> v3: okur profili için kitap temaları (Faz 5). */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN themes TEXT")
            }
        }

        /** v3 -> v4: V1 katalog alanları; hiçbir kullanıcı tablosu değiştirilmez. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN audience TEXT")
                db.execSQL("ALTER TABLE books ADD COLUMN minAge INTEGER")
                db.execSQL("ALTER TABLE books ADD COLUMN adult INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE books ADD COLUMN aliases TEXT")
            }
        }

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "kitapkaydir.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
    }
}

data class IdThemes(val id: String, val themes: String?)
