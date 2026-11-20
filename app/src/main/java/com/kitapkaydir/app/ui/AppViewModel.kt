package com.kitapkaydir.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.BookWithStatus
import com.kitapkaydir.app.data.Category
import com.kitapkaydir.app.data.LibraryRepository
import com.kitapkaydir.app.data.OpenLibraryClient
import com.kitapkaydir.app.data.Prefs
import com.kitapkaydir.app.data.ReadingSession
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.SwipeMode
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.data.statusEnum
import com.kitapkaydir.app.domain.Recommendation
import com.kitapkaydir.app.domain.Recommender
import com.kitapkaydir.habit.HabitSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class TodayState(
    val habit: HabitSnapshot? = null,
    val reading: List<BookWithStatus> = emptyList(),
    val lastNotes: Map<String, String> = emptyMap(),
    val goalChosen: Boolean = true,
    val minutesThisWeek: Int = 0,
)

data class DiscoverState(
    val mode: SwipeMode = SwipeMode.DISCOVER,
    val category: Category? = null,
    val deck: List<Book> = emptyList(),
    val seenToday: Int = 0,
    val breakAt: Int = Prefs.DAILY_CARD_BREAK,
    val loaded: Boolean = false,
) {
    val onBreak: Boolean get() = mode == SwipeMode.DISCOVER && seenToday >= breakAt
}

data class RecommendationsState(
    val starters: List<Recommendation> = emptyList(),
    val forYou: List<Recommendation> = emptyList(),
    val wantList: List<Book> = emptyList(),
)

sealed interface IsbnLookup {
    data class InCatalog(val bookId: String) : IsbnLookup
    data class Found(val isbn: String, val result: OpenLibraryClient.IsbnResult) : IsbnLookup
    data class NotFound(val isbn: String) : IsbnLookup
    data class Failed(val isbn: String) : IsbnLookup
    data object Invalid : IsbnLookup
}

/** Türkçe duyarlı arama anahtarı: küçük harf, aksansız, ı→i. */
fun String.foldForSearch(): String {
    val lower = replace('İ', 'i').replace('I', 'ı').lowercase(java.util.Locale.forLanguageTag("tr")).replace('ı', 'i')
    val decomposed = java.text.Normalizer.normalize(lower, java.text.Normalizer.Form.NFD)
    return decomposed.replace(Regex("\\p{Mn}+"), "").trim()
}

data class LibraryStats(
    val readCount: Int = 0,
    val readingDays: Int = 0,
    val totalMinutes: Int = 0,
)

class AppViewModel(private val repo: LibraryRepository) : ViewModel() {

    private val seed: Long get() = LocalDate.now().toEpochDay()

    val library: StateFlow<List<BookWithStatus>> =
        repo.library.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val userBooks: StateFlow<Map<String, UserBook>> =
        repo.userBooks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val sessions: StateFlow<List<ReadingSession>> =
        repo.sessions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val habit: StateFlow<HabitSnapshot?> =
        repo.habit.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val today: StateFlow<TodayState> =
        combine(library, sessions, habit, repo.prefs.goalChosen) { lib, ses, h, chosen ->
            val reading = lib.filter { it.status == ReadingStatus.READING }
                .sortedByDescending { it.user?.updatedAt ?: 0 }
            val notes = HashMap<String, String>()
            for (s in ses) { // en yeni oturum önce gelir
                val id = s.bookId ?: continue
                val n = s.note ?: continue
                if (id !in notes) notes[id] = n
            }
            val weekStart = com.kitapkaydir.habit.HabitEngine.weekStart(LocalDate.now())
                .atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            TodayState(
                habit = h,
                reading = reading,
                lastNotes = notes,
                goalChosen = chosen,
                minutesThisWeek = ses.filter { it.startedAt >= weekStart }.sumOf { it.minutes },
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayState())

    private val mode = MutableStateFlow(SwipeMode.DISCOVER)
    private val category = MutableStateFlow<Category?>(null)
    private val extraCards = MutableStateFlow(repo.prefs.extraCardsToday())

    val discover: StateFlow<DiscoverState> =
        combine(
            combine(repo.books, userBooks) { b, u -> b to u },
            combine(mode, category) { m, c -> m to c },
            repo.discoverCountToday(),
            extraCards,
            habit,
        ) { (books, user), (m, c), seen, extra, h ->
            val early = (h?.totalReadingDays ?: 0) < 30
            val deck = when (m) {
                SwipeMode.DISCOVER -> Recommender.discoverDeck(books, user, c, early, seed)
                SwipeMode.ARCHIVE -> Recommender.archiveDeck(
                    if (c == null) books else books.filter { it.category == c.id },
                    user,
                    seed,
                )
            }
            DiscoverState(
                mode = m,
                category = c,
                deck = deck,
                seenToday = seen,
                breakAt = Prefs.DAILY_CARD_BREAK + extra,
                loaded = books.isNotEmpty(),
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DiscoverState())

    val recommendations: StateFlow<RecommendationsState> =
        combine(repo.books, userBooks, habit) { books, user, h ->
            val early = (h?.totalReadingDays ?: 0) < 30
            val starters = Recommender.starters(books, user, seed)
            val starterIds = starters.map { it.book.id }.toSet()
            RecommendationsState(
                starters = starters,
                forYou = Recommender.recommend(books, user, early, seed).filter { it.book.id !in starterIds },
                wantList = books.filter { user[it.id]?.statusEnum == ReadingStatus.WANT }
                    .sortedByDescending { user[it.id]?.updatedAt ?: 0 },
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecommendationsState())

    val stats: StateFlow<LibraryStats> =
        combine(library, sessions) { lib, ses ->
            LibraryStats(
                readCount = lib.count { it.status == ReadingStatus.READ },
                readingDays = repo.readingDays(ses).size,
                totalMinutes = ses.sumOf { it.minutes },
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryStats())

    fun book(id: String): StateFlow<BookWithStatus?> =
        library.map { list -> list.firstOrNull { it.book.id == id } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), library.value.firstOrNull { it.book.id == id })

    fun sessionsFor(id: String): StateFlow<List<ReadingSession>> =
        sessions.map { list -> list.filter { it.bookId == id } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setMode(m: SwipeMode) { mode.value = m }
    fun setCategory(c: Category?) { category.value = c }

    fun swipe(book: Book, status: ReadingStatus) {
        viewModelScope.launch { repo.recordSwipe(book.id, status, mode.value) }
        _undoAvailable.value = true
    }

    private val _undoAvailable = MutableStateFlow(false)
    val undoAvailable: StateFlow<Boolean> = _undoAvailable.asStateFlow()

    fun undo() {
        viewModelScope.launch {
            repo.undoLastSwipe()
            _undoAvailable.value = false
        }
    }

    fun moreCards() {
        repo.prefs.addExtraCards(Prefs.DAILY_CARD_BREAK)
        extraCards.value = repo.prefs.extraCardsToday()
    }

    fun setWeeklyGoal(days: Int) = repo.prefs.setWeeklyGoal(days)

    fun setStatus(bookId: String, status: ReadingStatus) {
        viewModelScope.launch { repo.setStatus(bookId, status) }
    }

    fun clearStatus(bookId: String) {
        viewModelScope.launch { repo.clearStatus(bookId) }
    }

    fun drop(bookId: String, reason: String) {
        viewModelScope.launch { repo.drop(bookId, reason) }
    }

    fun setRating(bookId: String, rating: Int?) {
        viewModelScope.launch { repo.setRating(bookId, rating) }
    }

    fun setNote(bookId: String, note: String?) {
        viewModelScope.launch { repo.setNote(bookId, note) }
    }

    /** Önce yerel katalog, bulunamazsa Open Library'ye tek ISBN sorgusu (Yönerge v2, 6.5). */
    fun lookupIsbn(raw: String, onResult: (IsbnLookup) -> Unit) {
        val isbn = OpenLibraryClient.normalizeIsbn(raw)
        if (isbn == null) {
            onResult(IsbnLookup.Invalid)
            return
        }
        viewModelScope.launch {
            val local = repo.findByIsbn(isbn)
            val result = when {
                local != null -> IsbnLookup.InCatalog(local.id)
                else -> try {
                    OpenLibraryClient.lookup(isbn)?.let { IsbnLookup.Found(isbn, it) } ?: IsbnLookup.NotFound(isbn)
                } catch (e: java.io.IOException) {
                    IsbnLookup.Failed(isbn)
                }
            }
            onResult(result)
        }
    }

    fun addUserBook(
        title: String,
        author: String,
        category: Category,
        pages: Int?,
        year: Int?,
        isbn: String?,
        coverId: Long?,
        onDone: (String) -> Unit,
    ) {
        viewModelScope.launch {
            onDone(repo.addUserBook(title, author, category, pages, year, isbn, coverId))
        }
    }

    fun quickLog(bookId: String?, pages: Int, endPage: Int?) {
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            repo.saveSession(bookId, now, now, minutes = 0, pagesRead = pages, endPage = endPage, note = null, mood = null)
        }
    }

    fun saveSession(
        bookId: String?,
        startedAt: Long,
        minutes: Int,
        pagesRead: Int,
        endPage: Int?,
        note: String?,
        mood: Int?,
    ) {
        viewModelScope.launch {
            repo.saveSession(bookId, startedAt, System.currentTimeMillis(), minutes, pagesRead, endPage, note, mood)
        }
    }
}
