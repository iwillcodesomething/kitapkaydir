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
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT COUNT(*) FROM books")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(books: List<Book>)

    @Query("SELECT * FROM books")
    fun observeAll(): Flow<List<Book>>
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
}

@Dao
interface SessionDao {
    @Insert
    suspend fun insert(session: ReadingSession): Long

    @Query("SELECT * FROM sessions ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<ReadingSession>>
}

@Database(
    entities = [Book::class, UserBook::class, SwipeEvent::class, ReadingSession::class],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun userBookDao(): UserBookDao
    abstract fun swipeEventDao(): SwipeEventDao
    abstract fun sessionDao(): SessionDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "kitapkaydir.db").build()
    }
}
