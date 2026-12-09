package com.kitapkaydir.app.data

import androidx.room.ColumnInfo
import com.kitapkaydir.app.ui.L
import androidx.room.Entity
import androidx.room.PrimaryKey

/** Kullanıcının bir eserle ilişkisi. */
enum class ReadingStatus(private val trLabel: String, private val enLabel: String) {
    READ("Okudum", "Read"),
    READING("Okuyorum", "Reading"),
    WANT("Okumak istiyorum", "Want to read"),
    UNSURE("Emin değilim", "Not sure"),
    NOT_READ("Okumadım", "Not read"),
    DROPPED("Bıraktım", "Dropped"),

    /** Keşfet'te sola kaydırılan: okunmadı ve ilgi çekmedi (okur profiline hafif olumsuz sinyal). */
    NOT_INTERESTED("İlgimi çekmedi", "Not interested");

    val label: String get() = L.t(trLabel, enLabel)

    companion object {
        fun from(value: String?): ReadingStatus? = entries.firstOrNull { it.name == value }
    }
}

enum class Category(val id: String, private val trLabel: String, private val enLabel: String, val color: Long) {
    TURK("turk", "Türk edebiyatı", "Turkish literature", 0xFF8C3B2E),
    KLASIK("klasik", "Dünya klasikleri", "World classics", 0xFF2F4858),
    COCUK("cocuk", "Çocukluk ve gençlik", "Children & young adult", 0xFFD08C2E),
    ROMAN("roman", "Roman", "Novels", 0xFF6B4E71),
    BILIMKURGU("bilimkurgu", "Bilim kurgu", "Science fiction", 0xFF1E5A73),
    FANTASTIK("fantastik", "Fantastik", "Fantasy", 0xFF3E6B48),
    POLISIYE("polisiye", "Polisiye", "Crime & mystery", 0xFF2B2D42),
    TARIH("tarih", "Tarih", "History", 0xFF7A5C3E),
    FELSEFE("felsefe", "Felsefe", "Philosophy", 0xFF4A4E69),
    BILIM("bilim", "Bilim ve popüler bilim", "Popular science", 0xFF2A7F7F),
    GELISIM("gelisim", "Kişisel gelişim", "Self-improvement", 0xFFB5654A);

    val label: String get() = L.t(trLabel, enLabel)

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
    /**
     * Okur profili için temalar (themes.json kimlikleri, "|" ile, güçlüden zayıfa).
     * null: henüz analiz edilmedi; "": analiz edildi, tema bulunamadı.
     */
    val themes: String? = null,
    val audience: String? = null,
    val minAge: Int? = null,
    @ColumnInfo(defaultValue = "0") val adult: Boolean = false,
    /** "|" ile ayrılmış doğrulanmış başlık ve seri takma adları. */
    val aliases: String? = null,
)

/** Kitabın tema kimlikleri (güçlüden zayıfa). */
val Book.themeIds: List<String> get() = themes?.split('|')?.filter { it.isNotBlank() }.orEmpty()

const val SOURCE_SAMPLE = "sample"
const val SOURCE_CATALOG = "catalog"
const val SOURCE_USER = "user"

/** Çevrim içi aramayla ya da Keşfet'te Open Library'den getirilen eser (Faz 4a). */
const val SOURCE_ONLINE = "online"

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
