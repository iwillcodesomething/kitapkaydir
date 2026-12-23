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
import com.kitapkaydir.app.data.themeIds
import com.kitapkaydir.app.data.statusEnum
import com.kitapkaydir.app.domain.Recommendation
import com.kitapkaydir.app.domain.Recommender
import com.kitapkaydir.app.domain.ScanCoverage
import com.kitapkaydir.app.domain.Works
import com.kitapkaydir.habit.HabitSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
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
    /** Keşfet kartında gösterilen "neden bu kitap" gerekçesi. */
    val reasons: Map<String, String> = emptyMap(),
    val seenToday: Int = 0,
    val breakAt: Int = Prefs.DAILY_CARD_BREAK,
    val loaded: Boolean = false,
) {
    val onBreak: Boolean get() = mode == SwipeMode.DISCOVER && seenToday >= breakAt
}

/** Çevrim içi veri durumu (Faz 4a). */
data class OnlineState(
    val loading: Boolean = false,
    val lastAdded: Int? = null,
    val error: Boolean = false,
    val exhausted: Set<String> = emptySet(),
    /** Bu oturumda internetten eklenen yeni kitap sayısı (Keşfet'te gösterilir). */
    val freshThisSession: Int = 0,
)

/** Kütüphanedeki kitapların tema analizi (Open Library konu etiketlerinden). */
data class AnalysisState(val running: Boolean = false, val analyzedNow: Int = 0)

data class OnlineSearchState(
    val query: String = "",
    val loading: Boolean = false,
    val results: List<Book> = emptyList(),
    val error: Boolean = false,
)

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

private val BIRLESIK_ISARET = Regex("\\p{Mn}+")

/** Türkçe duyarlı arama anahtarı: küçük harf, aksansız, ı→i. */
fun String.foldForSearch(): String {
    val lower = replace('İ', 'i').replace('I', 'ı').lowercase(java.util.Locale.forLanguageTag("tr")).replace('ı', 'i')
    val decomposed = java.text.Normalizer.normalize(lower, java.text.Normalizer.Form.NFD)
    return decomposed.replace(BIRLESIK_ISARET, "").trim()
}

data class Milestone(val title: String, val achieved: Boolean)

data class StatsState(
    val readCount: Int = 0,
    val readingDays: Int = 0,
    val totalMinutes: Int = 0,
    val minutesThisMonth: Int = 0,
    val pagesTotal: Int = 0,
    /** Son 8 hafta: hafta başlangıcı -> okuma günü sayısı (eskiden yeniye). */
    val weeks: List<Pair<LocalDate, Int>> = emptyList(),
    val categories: List<Pair<Category, Int>> = emptyList(),
    val authors: List<Pair<String, Int>> = emptyList(),
    val milestones: List<Milestone> = emptyList(),
    val weeklyGoal: Int = 5,
)

data class LibraryStats(
    val readCount: Int = 0,
    val readingDays: Int = 0,
    val totalMinutes: Int = 0,
)

class AppViewModel(
    private val repo: LibraryRepository,
    /** Firebase yapılandırılmış ve başlatılmışsa true (gruplar ve anonim katkı). */
    val cloudAvailable: Boolean = false,
    /**
     * Sıralamadaki günlük çeşitlilik tohumu. Uygulamada günün tarihidir; ölçüm testleri sabit bir değer verir
     * (aksi hâlde aynı okur farklı günlerde farklı sonuç alır — V2 bulgusu).
     */
    private val fixedSeed: Long? = null,
    /**
     * V9.4: ağır hesapların (Keşfet destesi, öneriler, okur profili) iş parçacığı. Uygulamada arka plan
     * (`Dispatchers.Default`); Robolectric ekran testlerinde, görüntüler belirlenimci kalsın diye ana iş parçacığı.
     * `IsParcacigiTest` uygulamadaki gibi arka planla çalışıp ana iş parçacığında hesap olmadığını doğrular.
     */
    private val hesap: kotlinx.coroutines.CoroutineDispatcher = varsayilanHesap(),
) : ViewModel() {

    companion object {
        /** Çok adımlı geri alın üst sınırı (adım). */
        private const val UNDO_LIMIT = 200

        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        fun varsayilanHesap(): kotlinx.coroutines.CoroutineDispatcher =
            if (android.os.Build.FINGERPRINT == "robolectric") kotlinx.coroutines.Dispatchers.Main.immediate
            // Ağır hesaplar en çok çekirdeklerin yarısını alır: ana iş parçacığı ve çizim aç kalmaz (R8 duman ANR'si).
            else kotlinx.coroutines.Dispatchers.Default.limitedParallelism(
                (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1),
            )
    }

    /**
     * Ekranların kataloğun tamamı üzerinde çalışan hesapları (ilk açılış destesi, arama, başlangıç kitapları) için:
     * hesap iş parçacığında çalışır, kompozisyonu ve dokunmaları bekletmez.
     */
    suspend fun <T> hesapla(blok: () -> T): T = kotlinx.coroutines.withContext(hesap) { blok() }

    /** V3: bugünün tarihi depo saatinden gelir (testlerde sabit saat). */
    private val clock: java.time.Clock get() = repo.clock

    /** Ayarlar'daki elle katalog denetimi için. */
    val repository: LibraryRepository get() = repo

    fun catalogVersion(): Long = repo.prefs.catalogVersion


    private val seed: Long get() = fixedSeed ?: LocalDate.now().toEpochDay()

    val library: StateFlow<List<BookWithStatus>> =
        repo.library.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val userBooks: StateFlow<Map<String, UserBook>> =
        repo.userBooks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val sessions: StateFlow<List<ReadingSession>> =
        repo.sessions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val habit: StateFlow<HabitSnapshot?> =
        repo.habit.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // ---- Okur profili (Faz 5) ----

    /** Okuduklarından çıkarılan okur profili: temalar, yazarlar, uzunluk ve dönem eğilimi. */
    val taste: StateFlow<com.kitapkaydir.app.domain.TasteProfile> =
        combine(repo.books, userBooks) { books, user -> Recommender.taste(books, user) }
            .flowOn(hesap).stateIn(viewModelScope, SharingStarted.Eagerly, com.kitapkaydir.app.domain.TasteProfile.EMPTY)

    private val _analysis = MutableStateFlow(AnalysisState())
    val analysis: StateFlow<AnalysisState> = _analysis.asStateFlow()
    private var analysisJob: kotlinx.coroutines.Job? = null

    /**
     * Okunan/istenen/bırakılan kitapların temalarını Open Library'den çıkarır (saniyede en fazla bir istek).
     * Katalogda teması olmayan kitaplar için çalışır; sonuç kalıcıdır, aynı kitap bir daha sorulmaz.
     */
    fun analyzeLibrary() {
        if (!repo.prefs.settings.value.onlineDiscovery || analysisJob?.isActive == true) return
        analysisJob = viewModelScope.launch {
            _analysis.value = AnalysisState(running = true)
            var done = 0
            var failures = 0
            outer@ while (done < 120) {
                val batch = repo.needingAnalysis(10)
                if (batch.isEmpty()) break
                for (b in batch) {
                    val r = runCatching { com.kitapkaydir.app.data.OnlineCatalog.analyze(b) }
                    r.onSuccess {
                        repo.setAnalysis(b.id, it.themes, it.pages, it.coverId)
                        done++
                        _analysis.value = AnalysisState(running = true, analyzedNow = done)
                    }
                    if (r.isFailure && ++failures >= 3) break@outer
                    kotlinx.coroutines.delay(1_100)
                }
            }
            _analysis.value = AnalysisState(running = false, analyzedNow = done)
        }
    }

    init {
        viewModelScope.launch {
            kotlinx.coroutines.delay(2_000)
            analyzeLibrary()
            kotlinx.coroutines.delay(1_500)
            refreshOnline()
        }
    }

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
            val weekStart = com.kitapkaydir.habit.HabitEngine.weekStart(LocalDate.now(clock))
                .atStartOfDay(clock.zone).toInstant().toEpochMilli()
            TodayState(
                habit = h,
                reading = reading,
                lastNotes = notes,
                goalChosen = chosen,
                minutesThisWeek = ses.filter { it.startedAt >= weekStart }.sumOf { it.minutes },
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayState())

    val settings: StateFlow<com.kitapkaydir.app.data.Settings> = repo.prefs.settings

    // ---- V3: alışkanlık döngüsü (günlük hedef, haftalık özet, mezuniyet, geri dönüş, tahmini bitiş) ----

    val dailyGoal: StateFlow<com.kitapkaydir.habit.DailyGoal> = repo.prefs.dailyGoal

    val habitLoop: StateFlow<com.kitapkaydir.app.domain.HabitLoopState> =
        combine(
            combine(sessions, habit, library) { s, h, l -> Triple(s, h, l) },
            combine(repo.prefs.weeklyGoal, repo.prefs.dailyGoal, repo.prefs.moments) { w, d, m -> Triple(w, d, m) },
        ) { (s, h, l), (w, d, m) ->
            val today = LocalDate.now(clock)
            com.kitapkaydir.app.domain.HabitLoop.state(
                sessions = s,
                readingDays = repo.readingDays(s),
                habit = h,
                weeklyGoal = w,
                dailyGoal = d,
                moments = m,
                reading = l.filter { it.status == ReadingStatus.READING },
                startDate = minOf(repo.prefs.startDate, today),
                today = today,
                zone = clock.zone,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), com.kitapkaydir.app.domain.HabitLoopState())

    fun todayDate(): LocalDate = LocalDate.now(clock)

    fun setDailyGoal(goal: com.kitapkaydir.habit.DailyGoal) = repo.prefs.setDailyGoal(goal)

    fun dismissWeeklySummary() = repo.prefs.updateMoments {
        it.copy(summaryDismissedWeek = com.kitapkaydir.habit.HabitEngine.weekStart(LocalDate.now(clock)))
    }

    fun celebrateGraduation() = repo.prefs.updateMoments { it.copy(graduationCelebrated = true) }

    /** "Yeni hafta" seçildi: geri dönüş ekranı bugün bir daha gösterilmez. */
    fun startFreshWeek() = repo.prefs.updateMoments { it.copy(welcomeBackDismissedOn = LocalDate.now(clock)) }

    fun updateSettings(transform: (com.kitapkaydir.app.data.Settings) -> com.kitapkaydir.app.data.Settings) =
        repo.prefs.updateSettings(transform)

    private val _archiveGrid = MutableStateFlow(true)
    /** "Okuduklarımı ekle"de 6'lı ekran (true) ya da kart kart kaydırma (false). */
    val archiveGrid: StateFlow<Boolean> = _archiveGrid.asStateFlow()

    private val mode = MutableStateFlow(SwipeMode.DISCOVER)
    private val category = MutableStateFlow<Category?>(null)
    private val extraCards = MutableStateFlow(repo.prefs.extraCardsToday())

    val discover: StateFlow<DiscoverState> =
        combine(
            combine(repo.books, userBooks) { b, u -> b to u },
            combine(mode, category, _archiveGrid) { m, c, quick -> Triple(m, c, quick) },
            repo.discoverCountToday(),
            combine(extraCards, repo.prefs.settings) { e, st -> e to st.cardBreak },
            habit,
        ) { (books, user), (m, c, quick), seen, (extra, cardBreak), h ->
            val early = (h?.totalReadingDays ?: 0) < 30
            val st = repo.prefs.settings.value
            val recs = if (m == SwipeMode.DISCOVER) {
                Recommender.discoverDeck(books, user, c, early, seed, st.categories, st.ageRange)
            } else {
                emptyList()
            }
            val deck = when (m) {
                SwipeMode.DISCOVER -> recs.map { it.book }
                SwipeMode.ARCHIVE -> Recommender.archiveDeck(
                    if (c == null) books else books.filter { it.category == c.id },
                    user,
                    seed,
                    repo.prefs.settings.value.ageRange,
                    repo.prefs.settings.value.categories,
                    quickScan = quick,
                )
            }
            DiscoverState(
                mode = m,
                category = c,
                deck = deck,
                reasons = recs.associate { it.book.id to it.reason },
                seenToday = seen,
                breakAt = cardBreak + extra,
                loaded = books.isNotEmpty(),
            )
        }.flowOn(hesap).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DiscoverState())

    val recommendations: StateFlow<RecommendationsState> =
        combine(repo.books, userBooks, habit) { books, user, h ->
            val early = (h?.totalReadingDays ?: 0) < 30
            val st = repo.prefs.settings.value
            val starters = Recommender.starters(books, user, seed, preferred = st.categories, ageRange = st.ageRange)
            val starterIds = starters.map { it.book.id }.toSet()
            RecommendationsState(
                starters = starters,
                forYou = Recommender.recommend(
                    books, user, early, seed,
                    preferred = repo.prefs.settings.value.categories,
                    ageRange = repo.prefs.settings.value.ageRange,
                ).filter { it.book.id !in starterIds },
                wantList = books.filter { user[it.id]?.statusEnum == ReadingStatus.WANT }
                    .sortedByDescending { user[it.id]?.updatedAt ?: 0 },
            )
        }.flowOn(hesap).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecommendationsState())

    val stats: StateFlow<LibraryStats> =
        combine(library, sessions) { lib, ses ->
            LibraryStats(
                readCount = Works.tekEser(lib.filter { it.status == ReadingStatus.READ }) { it.book }.size,
                readingDays = repo.readingDays(ses).size,
                totalMinutes = ses.sumOf { it.minutes },
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryStats())

    val fullStats: StateFlow<StatsState> =
        combine(library, sessions, repo.prefs.weeklyGoal) { lib, ses, goal ->
            val zone = java.time.ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val days = repo.readingDays(ses)
            val thisWeek = com.kitapkaydir.habit.HabitEngine.weekStart(today)
            val weeks = (7 downTo 0).map { back ->
                val start = thisWeek.minusWeeks(back.toLong())
                start to days.count { !it.isBefore(start) && it.isBefore(start.plusWeeks(1)) }
            }
            val monthStart = today.withDayOfMonth(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val read = Works.tekEser(lib.filter { it.status == ReadingStatus.READ }) { it.book }
            val categories = read.groupingBy { Category.from(it.book.category) }.eachCount()
                .toList().sortedByDescending { it.second }
            val authors = read.groupingBy { it.book.author }.eachCount()
                .toList().sortedByDescending { it.second }.take(5)
            val dayCount = days.size
            StatsState(
                readCount = read.size,
                readingDays = dayCount,
                totalMinutes = ses.sumOf { it.minutes },
                minutesThisMonth = ses.filter { it.startedAt >= monthStart }.sumOf { it.minutes },
                pagesTotal = ses.sumOf { it.pagesRead },
                weeks = weeks,
                categories = categories,
                authors = authors,
                weeklyGoal = goal,
                milestones = listOf(
                    Milestone(L.t("İlk okuma günü", "First reading day"), dayCount >= 1),
                    Milestone(L.t("7 okuma günü", "7 reading days"), dayCount >= 7),
                    Milestone(L.t("30 okuma günü", "30 reading days"), dayCount >= 30),
                    Milestone(L.t("66 okuma günü: alışkanlık oturdu", "66 reading days: the habit has settled"), dayCount >= 66),
                    Milestone(L.t("10 saat kitapla", "10 hours with books"), ses.sumOf { it.minutes } >= 600),
                    Milestone(L.t("Okur kimliğinde 25 kitap", "25 books in your reader identity"), read.size >= 25),
                    Milestone(L.t("Okur kimliğinde 100 kitap", "100 books in your reader identity"), read.size >= 100),
                ),
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsState())

    suspend fun exportJson(): String = repo.exportJson()
    suspend fun exportCsv(): String = repo.exportCsv()
    suspend fun importJson(text: String, mode: LibraryRepository.ImportMode = LibraryRepository.ImportMode.MERGE): Int =
        repo.importJson(text, mode)

    /** V5: cihazdaki otomatik yedekler. */
    suspend fun localBackups(): List<com.kitapkaydir.app.data.LocalBackups.Entry> =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repo.localBackups() }

    suspend fun restoreLocal(entry: com.kitapkaydir.app.data.LocalBackups.Entry, mode: LibraryRepository.ImportMode): Int =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repo.restoreLocal(entry, mode) }

    /** V5: kayıt yokken bulunan son iyi yedek (açılışta kurtarma önerisi); kullanıcı yanıtlayınca null. */
    val restoreOffer = kotlinx.coroutines.flow.MutableStateFlow<com.kitapkaydir.app.data.LocalBackups.Entry?>(null)

    fun checkRestoreOffer() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { restoreOffer.value = runCatching { repo.restoreOffer() }.getOrNull() }
    }

    fun answerRestoreOffer(restore: Boolean) {
        val entry = restoreOffer.value ?: return
        restoreOffer.value = null
        if (restore) {
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    repo.awaitCatalog()
                    repo.restoreLocal(entry, LibraryRepository.ImportMode.MERGE)
                }
            }
        }
    }

    fun deleteAllData(onDone: () -> Unit) {
        viewModelScope.launch {
            // Önce buluttaki izler (anonim katkı, grup üyelikleri, anonim kimlik), sonra telefondaki veriler.
            if (cloudAvailable) runCatching { com.kitapkaydir.app.cloud.Cloud.deleteEverything() }
            repo.deleteAllPersonalData()
            onDone()
        }
    }

    /** Soğuk başlangıç (V2): "En sevdiğin 1–3 kitabı ara" adımı için yerel katalog araması. */
    fun searchFavorites(query: String, books: List<Book> = library.value.map { it.book }): List<Book> {
        if (query.isBlank()) return emptyList()
        // Aynı eserin kopyaları (KARARLAR #78) tek sonuç: temsilci kayıt gösterilir.
        val canon = com.kitapkaydir.app.domain.Works.canonical(books)
        return com.kitapkaydir.app.domain.Search.rank(books.filter { (canon[it.id] ?: it.id) == it.id }, query) { it }.take(8)
    }

    /** Sevilen kitap: okudum + 5 yıldız (öneri ve tahmin motorunda en güçlü olumlu sinyal). */
    fun markFavorite(book: Book, on: Boolean) {
        viewModelScope.launch {
            if (on) {
                repo.setStatus(book.id, ReadingStatus.READ, trackDates = false)
                repo.setRating(book.id, 5)
            } else {
                repo.clearStatus(book.id)
            }
            analyzeLibrary()
        }
    }

    /** İlk açılışta seçilen kategorilerdeki başlangıç kitapları. */
    fun onboardingStarters(categories: Set<String>): List<Recommendation> {
        val books = library.value.map { it.book }
        val user = userBooks.value
        val pool = if (categories.isEmpty()) books else books.filter { it.category in categories }
        return Recommender.starters(pool, user, seed, limit = 3).ifEmpty { Recommender.starters(books, user, seed, limit = 3) }
    }

    fun completeOnboarding(transform: (com.kitapkaydir.app.data.Settings) -> com.kitapkaydir.app.data.Settings) {
        repo.prefs.updateSettings { transform(it).copy(onboarded = true) }
    }

    fun book(id: String): StateFlow<BookWithStatus?> =
        library.map { list -> list.firstOrNull { it.book.id == id } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), library.value.firstOrNull { it.book.id == id })

    fun sessionsFor(id: String): StateFlow<List<ReadingSession>> =
        sessions.map { list -> list.filter { it.bookId == id } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _online = MutableStateFlow(OnlineState())
    val online: StateFlow<OnlineState> = _online.asStateFlow()
    private val onlinePages = HashMap<String, Int>(repo.prefs.onlinePages)

    /** Okur profilinden çıkarılan internet sorgu planı (sevilen temalar, yazarlar, kategoriler). */
    private fun discoveryPlan(c: Category?): List<com.kitapkaydir.app.domain.DiscoveryPlan.Item> {
        val preferred = repo.prefs.settings.value.categories.mapNotNull { id -> Category.entries.firstOrNull { it.id == id } }
        val lib = library.value
        val authorCategory = lib.filter { it.status == ReadingStatus.READ || it.status == ReadingStatus.READING }
            .groupBy { it.book.author }
            .mapValues { (_, list) ->
                list.groupingBy { it.book.category }.eachCount().maxByOrNull { it.value }?.key
                    ?.let { id -> Category.entries.firstOrNull { it.id == id } } ?: Category.ROMAN
            }
        return com.kitapkaydir.app.domain.DiscoveryPlan.build(
            taste = taste.value,
            preferred = preferred,
            category = c,
            authorCategory = authorCategory,
            subjectQuery = com.kitapkaydir.app.data.OnlineCatalog::subjectQuery,
            yearFilter = com.kitapkaydir.app.data.OnlineCatalog::yearFilter,
        )
    }

    /** Seçili raf için internette getirilecek kitap kalıp kalmadığı. */
    fun hasMoreOnline(c: Category?): Boolean {
        if (!repo.prefs.settings.value.onlineDiscovery) return false
        val ex = _online.value.exhausted
        return discoveryPlan(c).any { it.key !in ex }
    }

    /**
     * Keşfet destesi azaldığında Open Library'den yeni eserler getirir. Ne aranacağını okur profili belirler
     * (bkz. DiscoveryPlan); gelen eserler destede yine profile göre sıralanır.
     */
    fun fetchMore() {
        if (!repo.prefs.settings.value.onlineDiscovery || _online.value.loading) return
        val ex = _online.value.exhausted
        // En az sayfası çekilmiş sorgu; eşitlikte plandaki sıra (tema, yazar, tema, kategori…).
        val item = discoveryPlan(category.value).filter { it.key !in ex }.minByOrNull { onlinePages[it.key] ?: 1 } ?: return
        val page = onlinePages[item.key] ?: 1
        _online.value = _online.value.copy(loading = true, error = false)
        viewModelScope.launch {
            val result = runCatching { com.kitapkaydir.app.data.OnlineCatalog.discoverQuery(item.query, item.fallback, page) }
            val books = result.getOrNull()
            val added = if (books != null) repo.addOnlineBooks(books) else 0
            setOnlinePage(item.key, page + 1)
            _online.value = _online.value.copy(
                loading = false,
                lastAdded = added,
                freshThisSession = _online.value.freshThisSession + added,
                error = result.isFailure,
                // Bir sayfada hiç sonuç yoksa bu sorgu tükendi sayılır; 4 sayfa üst üste yenisi yoksa da.
                exhausted = if (books != null && (books.isEmpty() || (added == 0 && page >= 4))) {
                    _online.value.exhausted + item.key
                } else {
                    _online.value.exhausted
                },
            )
        }
    }

    private fun setOnlinePage(key: String, page: Int) {
        onlinePages[key] = page
        repo.prefs.onlinePages = onlinePages.toMap()
    }

    private var refreshJob: kotlinx.coroutines.Job? = null
    private var discoverSwipes = 0

    /**
     * Etkin internet taraması: Keşfet açıldığında (en çok 6 saatte bir) okur profilinin ilk 4 sorgusundan
     * (sevilen temalar, yazarlar, kategoriler) yeni sayfa çekilir. Deste dolu olsa bile çalışır; böylece
     * yerel katalog bitmeden de her gün yeni kitaplar gelir.
     */
    fun refreshOnline(force: Boolean = false) {
        if (!repo.prefs.settings.value.onlineDiscovery || refreshJob?.isActive == true || _online.value.loading) return
        val now = System.currentTimeMillis()
        if (!force && now - repo.prefs.lastOnlineRefresh < 6 * 60 * 60 * 1000L) return
        val ex = _online.value.exhausted
        val items = discoveryPlan(null).filter { it.key !in ex }.take(4)
        if (items.isEmpty()) return
        refreshJob = viewModelScope.launch {
            _online.value = _online.value.copy(loading = true, error = false)
            var total = 0
            var ok = 0
            var exhausted = _online.value.exhausted
            for (item in items) {
                val page = onlinePages[item.key] ?: 1
                val books = runCatching { com.kitapkaydir.app.data.OnlineCatalog.discoverQuery(item.query, item.fallback, page) }.getOrNull()
                if (books != null) {
                    ok++
                    total += repo.addOnlineBooks(books)
                    setOnlinePage(item.key, page + 1)
                    if (books.isEmpty()) exhausted = exhausted + item.key
                }
                kotlinx.coroutines.delay(1_100) // Open Library'ye saniyede en fazla bir istek
            }
            if (ok > 0) repo.prefs.lastOnlineRefresh = now
            _online.value = _online.value.copy(
                loading = false,
                lastAdded = total,
                freshThisSession = _online.value.freshThisSession + total,
                error = ok == 0,
                exhausted = exhausted,
            )
        }
    }

    private val _onlineSearch = MutableStateFlow(OnlineSearchState())
    val onlineSearch: StateFlow<OnlineSearchState> = _onlineSearch.asStateFlow()
    private var searchJob: kotlinx.coroutines.Job? = null

    /** Katalogda bulunmayan kitaplar için çevrim içi arama (yazmayı bıraktıktan kısa süre sonra). */
    fun searchOnline(query: String) {
        searchJob?.cancel()
        val q = query.trim()
        // V8: 13 yaş altında internetten kitap aranmaz (sonuçların yaş sinyali yok).
        if (q.length < 3 || !repo.prefs.settings.value.onlineDiscovery || !com.kitapkaydir.app.domain.Ages.canSearchOnline(repo.prefs.settings.value.ageRange)) {
            _onlineSearch.value = OnlineSearchState(query = q)
            return
        }
        _onlineSearch.value = OnlineSearchState(query = q, loading = true)
        searchJob = viewModelScope.launch {
            kotlinx.coroutines.delay(600)
            val result = runCatching { com.kitapkaydir.app.data.OnlineCatalog.search(q) }
            val known = library.value.map { it.book.id }.toHashSet()
            _onlineSearch.value = OnlineSearchState(
                query = q,
                loading = false,
                results = result.getOrDefault(emptyList()).filter { it.id !in known },
                error = result.isFailure,
            )
        }
    }

    /** Çevrim içi sonucu kütüphaneye ekler ve kimliğini döndürür. */
    fun saveOnlineBook(book: Book, onDone: (String) -> Unit) {
        viewModelScope.launch { onDone(repo.saveOnlineBook(book)) }
    }

    // ---- Okuma grupları (Faz 4c) ----

    var groupNickname: String
        get() = repo.prefs.groupNickname
        set(value) { repo.prefs.groupNickname = value.trim() }

    fun myUid(): String? = if (cloudAvailable) com.kitapkaydir.app.cloud.Cloud.currentUid() else null

    fun groups(): kotlinx.coroutines.flow.Flow<List<com.kitapkaydir.app.cloud.Groups.Group>?> =
        kotlinx.coroutines.flow.flow<List<com.kitapkaydir.app.cloud.Groups.Group>?> {
            if (!cloudAvailable) { emit(emptyList()); return@flow }
            emit(null) // yükleniyor
            val uid = com.kitapkaydir.app.cloud.Cloud.uid()
            emitAll(com.kitapkaydir.app.cloud.Groups.observeMine(uid))
        }.catch { emit(emptyList()) }

    fun groupMembers(gid: String) = com.kitapkaydir.app.cloud.Groups.observeMembers(gid).catch { emit(emptyList()) }
    fun groupCheers(gid: String) = com.kitapkaydir.app.cloud.Groups.observeCheers(gid).catch { emit(emptyList()) }

    fun createGroup(name: String, nickname: String, goalDays: Int, onResult: (Result<String>) -> Unit) {
        groupNickname = nickname
        viewModelScope.launch {
            onResult(runCatching { com.kitapkaydir.app.cloud.Groups.create(name, nickname, goalDays, repo.weekProgress()) })
        }
    }

    fun joinGroup(code: String, nickname: String, onResult: (Result<String>) -> Unit) {
        groupNickname = nickname
        viewModelScope.launch {
            onResult(runCatching { com.kitapkaydir.app.cloud.Groups.join(code, nickname, repo.weekProgress()) })
        }
    }

    fun leaveGroup(gid: String, onDone: () -> Unit) {
        val uid = myUid() ?: return
        viewModelScope.launch {
            runCatching { com.kitapkaydir.app.cloud.Groups.leave(gid, uid) }
            onDone()
        }
    }

    fun cheer(gid: String, toUid: String, kind: com.kitapkaydir.app.cloud.Groups.Cheer, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            onResult(runCatching { com.kitapkaydir.app.cloud.Groups.cheer(gid, groupNickname.ifBlank { "?" }, toUid, kind) }.isSuccess)
        }
    }

    /** Bu haftanın ilerlemesini gruplara yazar (grup ekranı açılınca ve oturum kaydedilince). */
    fun publishGroupProgress() {
        if (!cloudAvailable) return
        viewModelScope.launch { runCatching { com.kitapkaydir.app.cloud.Groups.publishProgress(repo.weekProgress()) } }
    }

    fun setMode(m: SwipeMode) {
        if (_archiveBusy.value) return
        if (mode.value != m) { _archiveOverride.value = null; _gridSelected.value = emptySet(); _restored.value = emptyList() }
        mode.value = m
    }
    fun setCategory(c: Category?) {
        if (_archiveBusy.value) return
        _archiveOverride.value = null
        _gridSelected.value = emptySet()
        category.value = c
        if (_online.value.error) _online.value = _online.value.copy(error = false)
    }

    /** Kitap detayındaki "Buna benzer kitaplar". */
    fun similarTo(bookId: String): kotlinx.coroutines.flow.Flow<List<com.kitapkaydir.app.domain.Recommendation>> =
        combine(repo.books, userBooks, repo.prefs.settings) { books, user, st ->
            val target = books.firstOrNull { it.id == bookId } ?: return@combine emptyList()
            Recommender.similar(target, books, user, ageRange = st.ageRange)
        }.flowOn(hesap)

    private val _rateCandidate = MutableStateFlow<Book?>(null)

    /** "Okudum" denen son kitap: hızlı beğeni şeridinde sorulur (yanıt zorunlu değil). */
    val rateCandidate: StateFlow<Book?> = _rateCandidate.asStateFlow()

    fun quickRate(book: Book, rating: Int) {
        _rateCandidate.value = null
        setRating(book.id, rating)
    }

    fun dismissQuickRate() { _rateCandidate.value = null }

    // ---- Okuduklarını hızlı ekleme: 6'lı ekran ve seri/yazar sorusu (Faz 10) ----

    fun setArchiveGrid(on: Boolean) {
        if (_archiveBusy.value) return
        if (_archiveGrid.value != on) { _archiveOverride.value = null; _gridSelected.value = emptySet() }
        _archiveGrid.value = on
    }

    private val _archiveBusy = MutableStateFlow(false)
    val archiveBusy: StateFlow<Boolean> = _archiveBusy.asStateFlow()
    private val _archiveOverride = MutableStateFlow<List<Book>?>(null)
    val archiveOverride: StateFlow<List<Book>?> = _archiveOverride.asStateFlow()

    /** Kaydedilen yanıtların aynı DB anlık görüntüsünden yeni sabit sayfayı çıkar.
     * Compose/Flow yenilemesini bekleyerek ana iş akışını kilitlemez. */
    private suspend fun refreshArchivePage(snapshot: Pair<List<Book>, Map<String, UserBook>>) {
        val (books, statuses) = snapshot
        val c = category.value
        val st = repo.prefs.settings.value
        val quick = _archiveGrid.value
        val hidden = _gridHidden.value
        _archiveOverride.value = hesapla {
            Recommender.archiveDeck(
                if (c == null) books else books.filter { it.category == c.id },
                statuses, seed, st.ageRange, st.categories, quickScan = quick,
            ).filter { it.id !in hidden }.take(6)
        }
    }

    private val _gridSelected = MutableStateFlow<Set<String>>(emptySet())
    val gridSelected: StateFlow<Set<String>> = _gridSelected.asStateFlow()
    fun toggleGrid(book: Book) {
        if (_archiveBusy.value) return
        _gridSelected.value = _gridSelected.value.let { if (book.id in it) it - book.id else it + book.id }
    }

    private val _gridHidden = MutableStateFlow<Set<String>>(emptySet())
    /** Yanıtlanan kitaplar, veritabanı yazımı bitmeden ekrandan hemen kalkar (hızlı dokunuşta aynı ekran tekrar gelmesin). */
    val gridHidden: StateFlow<Set<String>> = _gridHidden.asStateFlow()

    /** 6'lı ekranda gösterilecek kitaplar. */
    fun archivePage(deck: List<Book>, hidden: Set<String> = _gridHidden.value,
                    overridePage: List<Book>? = _archiveOverride.value): List<Book> =
        (overridePage ?: deck).asSequence().filter { it.id !in hidden }.take(6).toList()

    private val scanTallies = ArrayList<ScanCoverage.Tally>()

    data class ScanProgress(val screens: Int, val found: Int, val coveragePercent: Int?, val suggestStop: Boolean)

    private val _scanProgress = MutableStateFlow(ScanProgress(0, 0, null, false))
    /** 6'lı taramada "≈ %X bulundu" göstergesi ve durma önerisi (bu oturumdaki tarama ekranlarından). */
    val scanProgress: StateFlow<ScanProgress> = _scanProgress.asStateFlow()
    private val _stopDismissedAt = MutableStateFlow(-1)
    val stopDismissedAt: StateFlow<Int> = _stopDismissedAt.asStateFlow()

    /** Durma kartı kapatıldı: aynı ekrana kadar yeniden gösterilmez (sonraki 3 ekranda yeniden değerlendirilir). */
    fun dismissStopSuggestion() { _stopDismissedAt.value = scanTallies.size }

    private fun updateScanProgress() {
        _scanProgress.value = ScanProgress(
            screens = scanTallies.size,
            found = scanTallies.sumOf { it.found },
            coveragePercent = ScanCoverage.estimate(scanTallies),
            suggestStop = ScanCoverage.suggestStop(scanTallies) && scanTallies.size >= _stopDismissedAt.value + 3,
        )
    }

    /** Ekrandaki 6 kitabı kaydeder: seçilenler okudum, diğerleri okumadım. */
    fun submitArchivePage(page: List<Book>) {
        if (_archiveBusy.value || _related.value != null || page.isEmpty()) return
        _archiveBusy.value = true
        val selected = _gridSelected.value
        val ids = page.map { it.id }.toSet()
        viewModelScope.launch {
            try {
                val snapshot = swipeLock.withLock { repo.recordArchivePage(page, selected) }
                val hits = page.count { it.id in selected }
                scanTallies += ScanCoverage.Tally(hits, hits)
                updateScanProgress()
                _gridSelected.value = emptySet()
                _gridHidden.value = _gridHidden.value + ids
                pushUndo(UndoStep(page, page.size, gridPage = page, tally = true, selected = selected))
                // Soru ve deste aynı atomik veriye dayanır; ikinci asenkron DB isteği yoktur.
                refreshArchivePage(snapshot)
                queueRelated(page.filter { it.id in selected }, snapshot)
                analyzeLibrary()
            } finally {
                _archiveBusy.value = false
            }
        }
    }

    data class RelatedPromptState(val title: String, val books: List<Book>, val selected: Set<String> = emptySet())

    private val _related = MutableStateFlow<RelatedPromptState?>(null)
    /** "Bu seriden/yazardan başka hangilerini okudun?" sorusu. */
    val related: StateFlow<RelatedPromptState?> = _related.asStateFlow()
    private val relatedQueue = ArrayDeque<RelatedPromptState>()
    private val askedGroups = HashSet<String>()

    private suspend fun queueRelated(readBooks: List<Book>) {
        if (readBooks.isNotEmpty()) queueRelated(readBooks, repo.snapshot())
    }

    private fun queueRelated(readBooks: List<Book>, snapshot: Pair<List<Book>, Map<String, UserBook>>) {
        if (readBooks.isEmpty()) return
        val (all, status) = snapshot
        for (b in readBooks) {
            val series = b.series
            val group: Pair<String, List<Book>>? = if (series != null) {
                val others = all.filter { it.series == series && it.id != b.id && status[it.id] == null }
                    .sortedBy { it.seriesIndex ?: Int.MAX_VALUE }.take(12)
                if (others.isNotEmpty()) ("s:$series" to others) else null
            } else {
                // Yazarın en bilinen, henüz yanıtlanmamış diğer kitapları (en az 2 tane varsa sor).
                val others = all.filter { it.author == b.author && it.id != b.id && status[it.id] == null }
                    .sortedByDescending { it.popularity }.take(8)
                if (others.size >= 2) ("a:${b.author}" to others) else null
            }
            if (group == null || !askedGroups.add(group.first)) continue
            val title = if (series != null) {
                val name = series.removeSuffix(" serisi").removeSuffix(" Serisi")
                L.t("$name serisinden başka hangilerini okudun?", "Which other books of $name have you read?")
            } else {
                L.t("${b.author.substringBefore(",")} kitaplarından başka hangilerini okudun?", "Which other books by ${b.author.substringBefore(",")} have you read?")
            }
            relatedQueue.addLast(RelatedPromptState(title, group.second))
        }
        if (_related.value == null) _related.value = nextRelated()
    }

    private fun nextRelated(): RelatedPromptState? {
        while (relatedQueue.isNotEmpty()) {
            val next = relatedQueue.removeFirst()
            val pending = next.books.filter { it.id !in _gridHidden.value }
            if (pending.isNotEmpty()) return next.copy(books = pending)
        }
        return null
    }

    /**
     * Soru listesindeki işaretleme yalnızca ekrandaki seçimi değiştirir; kayıt "Kaydet" ile yapılır. Bu yüzden
     * arka plandaki bir kayıt sürerken bile dokunuş yok sayılmaz (V2: "soruda dokunuş kayboldu" kök nedeni).
     */
    fun toggleRelated(book: Book) {
        val r = _related.value ?: return
        _related.value = r.copy(selected = if (book.id in r.selected) r.selected - book.id else r.selected + book.id)
    }

    fun relatedAll() {
        if (_archiveBusy.value) return
        val r = _related.value ?: return
        _related.value = r.copy(selected = r.books.map { it.id }.toSet())
        relatedDone()
    }

    /**
     * Seçilenler okudum, listede gösterilip seçilmeyenler okumadım olarak kaydedilir. (Kullanıcı denemesinde
     * Shakespeare sorusundan sonra 3 ekran boyunca Shakespeare oyunları gelmişti; listeyi gören kişi
     * işaretlemediklerini okumamıştır.)
     */
    fun relatedDone() {
        if (_archiveBusy.value) return
        val r = _related.value ?: return
        _archiveBusy.value = true
        val ids = r.books.map { it.id }.toSet()
        viewModelScope.launch {
            try {
                val snapshot = swipeLock.withLock { repo.recordArchivePage(r.books, r.selected) }
                val tallied = scanTallies.isNotEmpty() && r.selected.isNotEmpty()
                if (tallied) {
                    val last = scanTallies.removeAt(scanTallies.lastIndex)
                    scanTallies += last.copy(found = last.found + r.books.count { it.id in r.selected })
                    updateScanProgress()
                }
                _gridHidden.value = _gridHidden.value + ids
                pushUndo(UndoStep(r.books, r.books.size, related = r, found = if (tallied) r.books.count { it.id in r.selected } else 0))
                r.books.filter { it.id in r.selected }.forEach { askedGroups += "a:${it.author}" }
                refreshArchivePage(snapshot)
                _related.value = nextRelated()
            } finally {
                _archiveBusy.value = false
            }
        }
    }

    fun swipe(book: Book, status: ReadingStatus) {
        if (mode.value == SwipeMode.ARCHIVE && status == ReadingStatus.READ) {
            viewModelScope.launch { kotlinx.coroutines.delay(300); queueRelated(listOf(book)) }
        }
        // Keşfet'te her 15 kartta bir, profilin sıradaki sorgusundan yeni kitap getirilir (deste dolu olsa bile).
        if (mode.value == SwipeMode.DISCOVER && ++discoverSwipes % 15 == 0) fetchMore()
        // Okundu işaretlenen kitap için tek dokunuşla beğeni sorulur; başka yöne kaydırmada önceki soru kalkar.
        _rateCandidate.value = if (status == ReadingStatus.READ) book else null
        if (_restored.value.any { it.id == book.id }) _restored.value = _restored.value.filter { it.id != book.id }
        val m = mode.value
        pushUndo(UndoStep(listOf(book), 1))
        viewModelScope.launch {
            swipeLock.withLock { repo.recordSwipe(book.id, status, m) }
            analyzeLibrary()
        }
    }

    // ---- Çok adımlı geri al (Ekrem'in notu 21.12.2026: "tek adım geri sarmak yetersiz") ----

    /**
     * Bir kullanıcı eylemi: tek kart kaydırma (1 olay), 6'lı ekran (sayfadaki kitap sayısı kadar olay) ya da seri/yazar
     * sorusu. Geri al bir eylemi bütünüyle geri sarar; art arda basıldıkça daha eskiye gider.
     */
    private class UndoStep(
        val books: List<Book>,
        val events: Int,
        val gridPage: List<Book>? = null,
        val tally: Boolean = false,
        val related: RelatedPromptState? = null,
        val selected: Set<String> = emptySet(),
        /** Seri sorusunun tarama göstergesine eklediği bulunan sayısı (geri alınca düşülür). */
        val found: Int = 0,
    )

    // (UNDO_LIMIT tepedeki companion nesnesinde)

    private val undoStack = ArrayDeque<UndoStep>()
    /** Kayıt ve geri alma aynı sırayla işlenir (hızlı kaydır-geri al-kaydır dizisinde olaylar karışmaz). */
    private val swipeLock = kotlinx.coroutines.sync.Mutex()
    private val _undoDepth = MutableStateFlow(0)
    /** Geri alınabilecek eylem sayısı (bu oturumda, en çok [UNDO_LIMIT]). */
    val undoDepth: StateFlow<Int> = _undoDepth.asStateFlow()
    val undoAvailable: StateFlow<Boolean> = _undoDepth.map { it > 0 }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _restored = MutableStateFlow<List<Book>>(emptyList())
    /** Geri alınan kartlar destenin en üstüne döner (en son geri alınan en üstte). */
    val restored: StateFlow<List<Book>> = _restored.asStateFlow()

    private fun pushUndo(step: UndoStep) {
        undoStack.addLast(step)
        while (undoStack.size > UNDO_LIMIT) undoStack.removeFirst()
        _undoDepth.value = undoStack.size
    }

    /** Desteyi geri alınan kartlarla başlatır: yanıtı silinmiş kitap, motorun sırasından bağımsız olarak üstte görünür. */
    fun withRestored(deck: List<Book>, answered: Set<String> = emptySet()): List<Book> {
        val back = _restored.value.filter { it.id !in answered }
        if (back.isEmpty()) return deck
        val ids = back.mapTo(HashSet()) { it.id }
        return back + deck.filter { it.id !in ids }
    }

    fun undo() {
        if (_archiveBusy.value) return
        val step = undoStack.removeLastOrNull() ?: return
        _undoDepth.value = undoStack.size
        _rateCandidate.value = null
        val ids = step.books.mapTo(HashSet()) { it.id }
        // Tek kart: geri alınan kart hemen destenin üstüne alınır (veritabanı yanıtı beklenmeden; kart, yanıtı
        // silinince görünür hâle gelir ve yanlış sırada bir an bile belirmez).
        if (step.gridPage == null && step.related == null) {
            _restored.value = step.books + _restored.value.filter { it.id !in ids }
        }
        viewModelScope.launch {
            swipeLock.withLock { repo.undoSwipes(step.events) }
            when {
                step.gridPage != null -> {
                    // 6'lı ekran: aynı sayfa aynı seçimlerle geri gelir.
                    _gridHidden.value = _gridHidden.value - ids
                    _archiveOverride.value = step.gridPage
                    _gridSelected.value = step.selected
                    if (step.tally && scanTallies.isNotEmpty()) { scanTallies.removeAt(scanTallies.lastIndex); updateScanProgress() }
                }
                step.related != null -> {
                    _gridHidden.value = _gridHidden.value - ids
                    if (step.found > 0 && scanTallies.isNotEmpty()) {
                        val last = scanTallies.removeAt(scanTallies.lastIndex)
                        scanTallies += last.copy(found = (last.found - step.found).coerceAtLeast(0))
                        updateScanProgress()
                    }
                    _related.value?.let { relatedQueue.addFirst(it) }
                    _related.value = step.related
                }
                else -> Unit
            }
            analyzeLibrary()
        }
    }

    fun moreCards() {
        repo.prefs.addExtraCards(repo.prefs.settings.value.cardBreak)
        extraCards.value = repo.prefs.extraCardsToday()
    }

    fun setWeeklyGoal(days: Int) = repo.prefs.setWeeklyGoal(days)

    fun setStatus(bookId: String, status: ReadingStatus) {
        viewModelScope.launch {
            repo.setStatus(bookId, status)
            analyzeLibrary()
        }
    }

    // ---- V9.2: zevk geri bildirimi ve öneri denetimi ----

    /** "Bana göre değil" (neden: yazar, tür, konu ya da yalnızca bu kitap). */
    fun banaGoreDegil(bookId: String, neden: com.kitapkaydir.app.domain.ZevkGeriBildirimi.Neden, tema: String? = null) {
        viewModelScope.launch { repo.banaGoreDegil(bookId, neden, tema) }
    }

    /** "İlgimi çeker": okuma listesine. */
    fun ilgimiCeker(bookId: String) = setStatus(bookId, ReadingStatus.WANT)

    val denetimler: StateFlow<List<com.kitapkaydir.app.data.OneriDenetimi.Tur>> = repo.prefs.denetimler

    /**
     * Öneri denetimi listesi: şu anki ilk 20 öneri (Önerilenler ile aynı motor ve ayarlar; başlangıç rafı ayrılmadan),
     * karışık sırada. Hesap arka plan iş parçacığında.
     */
    suspend fun denetimListesi(): List<Pair<Int, Book>> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        val (books, user) = repo.snapshot()
        val st = repo.prefs.settings.value
        val early = repo.habit.first().totalReadingDays < 30
        val recs = Recommender.recommend(books, user, early, seed, limit = com.kitapkaydir.app.data.OneriDenetimi.BOYUT, preferred = st.categories, ageRange = st.ageRange)
        com.kitapkaydir.app.data.OneriDenetimi.korSira(recs.map { it.book }, System.nanoTime())
    }

    fun denetimiKaydet(tur: com.kitapkaydir.app.data.OneriDenetimi.Tur) {
        viewModelScope.launch { repo.denetimiKaydet(tur) }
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

    // ---- V7: okuma içgörüleri (hesaplar domain/Insights.kt'de, cihazda) ----

    val yearlyGoal: StateFlow<Int> = repo.prefs.yearlyGoal

    fun setYearlyGoal(books: Int) = repo.prefs.setYearlyGoal(books)

    private val insightInputs = combine(library, sessions, repo.allPeriods) { lib, ses, per ->
        val books = lib.associate { b ->
            b.book.id to com.kitapkaydir.app.domain.Insights.BookInfo(
                id = b.book.id, title = b.book.title, author = b.book.author, category = b.book.category,
                pages = b.book.pages, themes = b.book.themeIds, rating = b.user?.rating,
            )
        }
        Triple(
            books,
            per.map { com.kitapkaydir.app.domain.Insights.Period(it.bookId, it.startedAt, it.finishedAt) },
            ses.map { com.kitapkaydir.app.domain.Insights.Session(it.startedAt, it.minutes, it.pagesRead) },
        )
    }

    data class InsightsState(
        val goal: com.kitapkaydir.app.domain.Insights.GoalProgress,
        val calendar: com.kitapkaydir.app.domain.Insights.Calendar,
        val years: List<Int>,
    )

    val insights: StateFlow<InsightsState?> =
        combine(insightInputs, repo.prefs.yearlyGoal) { (books, periods, ses), goal ->
            val zone = java.time.ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            InsightsState(
                goal = com.kitapkaydir.app.domain.Insights.goal(today.year, goal, today, periods, books, zone),
                calendar = com.kitapkaydir.app.domain.Insights.calendar(ses, today, zone),
                years = com.kitapkaydir.app.domain.Insights.years(periods, ses, zone),
            )
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun yearSummary(year: Int): StateFlow<com.kitapkaydir.app.domain.Insights.YearSummary?> =
        insightInputs.map { (books, periods, ses) ->
            com.kitapkaydir.app.domain.Insights.year(year, periods, ses, books, java.time.ZoneId.systemDefault())
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // ---- V6: raflar, alıntılar, okuma tarihleri ----

    val shelves: StateFlow<List<com.kitapkaydir.app.data.Shelf>> =
        repo.shelves.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val shelfMembership: StateFlow<Map<String, Set<Long>>> =
        repo.shelfMembership.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun createShelf(name: String, addBookId: String? = null) {
        viewModelScope.launch {
            val id = repo.createShelf(name) ?: return@launch
            if (addBookId != null) repo.setOnShelf(addBookId, id, true)
        }
    }

    fun renameShelf(id: Long, name: String) { viewModelScope.launch { repo.renameShelf(id, name) } }

    fun deleteShelf(id: Long) { viewModelScope.launch { repo.deleteShelf(id) } }

    fun setOnShelf(bookId: String, shelfId: Long, on: Boolean) { viewModelScope.launch { repo.setOnShelf(bookId, shelfId, on) } }

    fun quotesFor(bookId: String): StateFlow<List<com.kitapkaydir.app.data.Quote>> =
        repo.quotesFor(bookId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun addQuote(bookId: String, text: String, page: Int?) { viewModelScope.launch { repo.addQuote(bookId, text, page) } }

    fun deleteQuote(id: Long) { viewModelScope.launch { repo.deleteQuote(id) } }

    fun periodsFor(bookId: String): StateFlow<List<com.kitapkaydir.app.data.ReadingPeriod>> =
        repo.periodsFor(bookId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun updatePeriod(period: com.kitapkaydir.app.data.ReadingPeriod) { viewModelScope.launch { repo.updatePeriod(period) } }

    fun deletePeriod(id: Long) { viewModelScope.launch { repo.deletePeriod(id) } }

    fun reread(bookId: String) { viewModelScope.launch { repo.reread(bookId) } }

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
                // V6: sağlama basamağı tutmayan numara (yazım hatası) internete sorulmaz.
                com.kitapkaydir.app.domain.Isbn.forms(isbn).isEmpty() -> IsbnLookup.Invalid
                // V8: 13 yaş altında internete sorulmaz; elle ekleme formu ISBN dolu açılır.
                !com.kitapkaydir.app.domain.Ages.canSearchOnline(repo.prefs.settings.value.ageRange) -> IsbnLookup.NotFound(isbn)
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
            publishGroupProgress()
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
            publishGroupProgress()
        }
    }
}
