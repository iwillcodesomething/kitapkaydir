package com.kitapkaydir.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** Kullanıcının bir eserle ilişkisi. */
enum class ReadingStatus(val label: String) {
    READ("Okudum"),
    READING("Okuyorum"),
    WANT("Okumak istiyorum"),
    UNSURE("Emin değilim"),
    NOT_READ("Okumadım"),
    DROPPED("Bıraktım");

    companion object {
        fun from(value: String?): ReadingStatus? = entries.firstOrNull { it.name == value }
    }
}

enum class Category(val id: String, val label: String, val color: Long) {
    TURK("turk", "Türk edebiyatı", 0xFF8C3B2E),
    KLASIK("klasik", "Dünya klasikleri", 0xFF2F4858),
    COCUK("cocuk", "Çocukluk ve gençlik", 0xFFD08C2E),
    ROMAN("roman", "Roman", 0xFF6B4E71),
    BILIMKURGU("bilimkurgu", "Bilim kurgu", 0xFF1E5A73),
    FANTASTIK("fantastik", "Fantastik", 0xFF3E6B48),
    POLISIYE("polisiye", "Polisiye", 0xFF2B2D42),
    TARIH("tarih", "Tarih", 0xFF7A5C3E),
    FELSEFE("felsefe", "Felsefe", 0xFF4A4E69),
    BILIM("bilim", "Bilim ve popüler bilim", 0xFF2A7F7F),
    GELISIM("gelisim", "Kişisel gelişim", 0xFFB5654A);

    companion object {
        fun from(id: String): Category = entries.firstOrNull { it.id == id } ?: ROMAN
    }
}

/** Eser (Work). Gömülü katalogdan, örnek katalogdan ya da kullanıcının eklemesinden gelir. */
@Entity(tableName = "books")
data class Book(
    @PrimaryKey val id: String,
    val title: String,
    val author: String,
    val year: Int?,
    val category: String,
    val pages: Int?,
    val description: String?,
    val coverId: Long?,
    val series: String?,
    val seriesIndex: Int?,
    val easyEntry: Boolean,
    val isSample: Boolean,
    /** Popülerlik önseli: Wikidata'daki Vikipedi dil sayısı (Yönerge v2, 7.1). */
    @ColumnInfo(defaultValue = "0") val popularity: Int = 0,
    /** Virgülle ayrılmış ISBN'ler (Türkiye önekli olanlar önce). */
    val isbns: String? = null,
    /** Veri kaynağı: sample, catalog veya user. */
    @ColumnInfo(defaultValue = "'sample'") val source: String = SOURCE_SAMPLE,
)

const val SOURCE_SAMPLE = "sample"
const val SOURCE_CATALOG = "catalog"
const val SOURCE_USER = "user"

fun Book.coverUrl(large: Boolean): String? =
    coverId?.let { "https://covers.openlibrary.org/b/id/$it-${if (large) "L" else "M"}.jpg" }

val Book.categoryEnum: Category get() = Category.from(category)

@Entity(tableName = "user_books")
data class UserBook(
    @PrimaryKey val bookId: String,
    val status: String,
    val rating: Int? = null,
    val note: String? = null,
    val currentPage: Int? = null,
    val dropReason: String? = null,
    val updatedAt: Long,
)

val UserBook.statusEnum: ReadingStatus? get() = ReadingStatus.from(status)

/** Kaydırma geçmişi; "geri al" ve günlük mola sayacı için kullanılır. */
@Entity(tableName = "swipe_events")
data class SwipeEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: String,
    val action: String,
    val previousStatus: String?,
    val timestamp: Long,
    val mode: String,
)

/** Okuma oturumu. Oturumlar yalnızca eklenir, üzerine yazılmaz. */
@Entity(tableName = "sessions")
data class ReadingSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: String?,
    val startedAt: Long,
    val endedAt: Long,
    val minutes: Int,
    val pagesRead: Int,
    val endPage: Int?,
    val note: String?,
    val mood: Int?,
)

data class BookWithStatus(val book: Book, val user: UserBook?) {
    val status: ReadingStatus? get() = user?.statusEnum
}
