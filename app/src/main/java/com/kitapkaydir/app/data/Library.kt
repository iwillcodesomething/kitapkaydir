package com.kitapkaydir.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** V6: kullanıcının kendi rafı (ör. "Yaz tatili"). Bir kitap birden çok rafta olabilir. */
@Entity(tableName = "shelves")
data class Shelf(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
)

@Entity(tableName = "shelf_books", primaryKeys = ["shelfId", "bookId"])
data class ShelfBook(
    val shelfId: Long,
    val bookId: String,
    val addedAt: Long,
)

/** V6: kitaptan alıntı (metin ve isteğe bağlı sayfa). */
@Entity(tableName = "quotes")
data class Quote(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: String,
    val text: String,
    val page: Int?,
    val createdAt: Long,
)

/**
 * V6: bir okuma (başlama ve bitirme tarihi). Yeniden okuma ayrı kayıttır. Tarih bilinmiyorsa null
 * (ör. Keşfet'te "okudum" diye işaretlenen geçmiş okumalar için hiç kayıt oluşturulmaz).
 */
@Entity(tableName = "reading_periods")
data class ReadingPeriod(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: String,
    val startedAt: Long?,
    val finishedAt: Long?,
)

@Dao
interface LibraryDao {
    @Query("SELECT * FROM shelves ORDER BY createdAt, id")
    fun observeShelves(): Flow<List<Shelf>>

    @Query("SELECT * FROM shelves ORDER BY createdAt, id")
    suspend fun shelves(): List<Shelf>

    @Insert
    suspend fun insertShelf(shelf: Shelf): Long

    @Query("UPDATE shelves SET name = :name WHERE id = :id")
    suspend fun renameShelf(id: Long, name: String)

    @Query("DELETE FROM shelves WHERE id = :id")
    suspend fun deleteShelf(id: Long)

    @Query("SELECT * FROM shelf_books")
    fun observeShelfBooks(): Flow<List<ShelfBook>>

    @Query("SELECT * FROM shelf_books")
    suspend fun shelfBooks(): List<ShelfBook>

    @Upsert
    suspend fun addToShelf(item: ShelfBook)

    @Query("DELETE FROM shelf_books WHERE shelfId = :shelfId AND bookId = :bookId")
    suspend fun removeFromShelf(shelfId: Long, bookId: String)

    @Query("DELETE FROM shelf_books WHERE shelfId = :shelfId")
    suspend fun clearShelf(shelfId: Long)

    @Query("SELECT * FROM quotes WHERE bookId = :bookId ORDER BY createdAt DESC, id DESC")
    fun observeQuotes(bookId: String): Flow<List<Quote>>

    @Query("SELECT * FROM quotes ORDER BY createdAt, id")
    suspend fun quotes(): List<Quote>

    @Query("SELECT * FROM quotes ORDER BY createdAt DESC, id DESC")
    fun observeAllQuotes(): Flow<List<Quote>>

    @Insert
    suspend fun insertQuote(quote: Quote): Long

    @Query("DELETE FROM quotes WHERE id = :id")
    suspend fun deleteQuote(id: Long)

    @Query("SELECT * FROM reading_periods WHERE bookId = :bookId ORDER BY id DESC")
    fun observePeriods(bookId: String): Flow<List<ReadingPeriod>>

    @Query("SELECT * FROM reading_periods ORDER BY id")
    fun observeAllPeriods(): Flow<List<ReadingPeriod>>

    @Query("SELECT * FROM reading_periods ORDER BY id")
    suspend fun periods(): List<ReadingPeriod>

    @Query("SELECT * FROM reading_periods WHERE bookId = :bookId ORDER BY id DESC")
    suspend fun periodsFor(bookId: String): List<ReadingPeriod>

    @Insert
    suspend fun insertPeriod(period: ReadingPeriod): Long

    @Upsert
    suspend fun upsertPeriod(period: ReadingPeriod)

    @Query("DELETE FROM reading_periods WHERE id = :id")
    suspend fun deletePeriod(id: Long)

    // Katalog birleştirmesi: örnek/çevrim içi kayıt katalog eserine bağlanınca kişisel kayıtlar da taşınır.
    @Query("UPDATE OR IGNORE shelf_books SET bookId = :to WHERE bookId = :from")
    suspend fun moveShelfBooks(from: String, to: String)

    @Query("DELETE FROM shelf_books WHERE bookId = :bookId")
    suspend fun deleteShelfBooksOf(bookId: String)

    @Query("UPDATE quotes SET bookId = :to WHERE bookId = :from")
    suspend fun moveQuotes(from: String, to: String)

    @Query("UPDATE reading_periods SET bookId = :to WHERE bookId = :from")
    suspend fun movePeriods(from: String, to: String)

    @Query("DELETE FROM shelves")
    suspend fun deleteAllShelves()

    @Query("DELETE FROM shelf_books")
    suspend fun deleteAllShelfBooks()

    @Query("DELETE FROM quotes")
    suspend fun deleteAllQuotes()

    @Query("DELETE FROM reading_periods")
    suspend fun deleteAllPeriods()
}
