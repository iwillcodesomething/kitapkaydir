package com.kitapkaydir.app.data

import androidx.room.withTransaction
import com.kitapkaydir.habit.HabitEngine
import com.kitapkaydir.habit.HabitSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class SwipeMode(val key: String) { DISCOVER("discover"), ARCHIVE("archive") }

class LibraryRepository(
    private val db: AppDatabase,
    val prefs: Prefs,
    /** V3: tarih hesapları için saat (testlerde sabit). */
    val clock: java.time.Clock = java.time.Clock.systemDefaultZone(),
    /** V5: otomatik yerel yedeklerin dizini; null ise yedek alınmaz (eski testler). */
    val backupDir: java.io.File? = null,
) {
    /** V5: içe aktarmanın nasıl uygulanacağı. */
    enum class ImportMode { MERGE, REPLACE }

    /** V5 testleri için: içe aktarmada her yazmadan sonra çağrılır (yarıda kesilme benzetimi). */
    @androidx.annotation.VisibleForTesting
    internal var importFault: ((Int) -> Unit)? = null

    private val zone: ZoneId get() = clock.zone

    val books: Flow<List<Book>> = db.bookDao().observeAll()

    val userBooks: Flow<Map<String, UserBook>> =
        db.userBookDao().observeAll().map { list -> list.associateBy { it.bookId } }

    val sessions: Flow<List<ReadingSession>> = db.sessionDao().observeAll()

    val library: Flow<List<BookWithStatus>> =
        combine(books, userBooks) { b, u -> b.map { BookWithStatus(it, u[it.id]) } }

    val habit: Flow<HabitSnapshot> =
        combine(sessions, prefs.weeklyGoal) { list, goal ->
            HabitEngine.compute(
                readingDays = readingDays(list),
                weeklyGoal = goal,
                startDate = minOf(prefs.startDate, LocalDate.now(clock)),
                today = LocalDate.now(clock),
            )
        }

    fun readingDays(list: List<ReadingSession>): Set<LocalDate> =
        list.filter { HabitEngine.countsAsReadingDay(it.minutes, it.pagesRead) }
            .map { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() }
            .toSet()

    fun discoverCountToday(): Flow<Int> {
        val since = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
        return db.swipeEventDao().observeCountSince(since, SwipeMode.DISCOVER.key)
    }

    suspend fun seedIfEmpty() {
        if (db.bookDao().count() == 0) db.bookDao().insertAll(SampleCatalog.books)
    }

    /**
     * Gömülü katalog varsa ve sürümü değiştiyse kurar; yoksa örnek kataloğa düşer.
     * Kullanıcının durumları ve kendi eklediği kitaplar korunur.
     */
    suspend fun installCatalog(read: () -> CatalogInstaller.Catalog?) {
        val catalog = read()
        if (catalog == null || catalog.books.isEmpty()) {
            seedIfEmpty()
            return
        }
        if (prefs.catalogVersion >= catalog.version && db.bookDao().count() > 0) return
        db.withTransaction {
            // Katalogda teması olmayan eserlerde cihazda yapılmış analiz korunur.
            val analyzed = db.bookDao().analyzedThemes().associate { it.id to it.themes }
            db.bookDao().upsertAll(
                catalog.books.map { b -> if (b.themes == null && analyzed[b.id] != null) b.copy(themes = analyzed[b.id]) else b },
            )
            mergeIntoCatalog(catalog.books)
            db.bookDao().deleteUnusedSamples()
        }
        prefs.catalogVersion = catalog.version
    }

    /**
     * Katalogda karşılığı olan örnek ve çevrim içi kayıtları katalog eserine bağlar: okuma durumu, oturumlar ve
     * kaydırma geçmişi katalog kimliğine taşınır, yinelenen kayıt silinir. (Ör. örnek listedeki "1984" ya da
     * internetten gelen "Harry Potter büyülü taş" → katalogdaki eser.) Eşleşme: ad + yazar ya da ortak ISBN.
     */
    private suspend fun mergeIntoCatalog(catalog: List<Book>) {
        val byKey = HashMap<String, String>()
        val byIsbn = HashMap<String, String>()
        for (b in catalog) {
            byKey.putIfAbsent(dedupeKey(b), b.id)
            isbnList(b).forEach { byIsbn.putIfAbsent(it, b.id) }
        }
        val catalogIds = catalog.map { it.id }.toHashSet()
        val candidates = db.bookDao().all().filter { (it.isSample || it.source == SOURCE_ONLINE) && it.id !in catalogIds }
        for (b in candidates) {
            val target = SAMPLE_TO_CATALOG[b.id]?.takeIf { it in catalogIds }
                ?: byKey[dedupeKey(b)]
                ?: isbnList(b).firstNotNullOfOrNull { byIsbn[it] }
                ?: continue
            val existing = db.userBookDao().get(target)
            if (existing == null) db.userBookDao().moveTo(b.id, target) else db.userBookDao().delete(b.id)
            db.sessionDao().moveTo(b.id, target)
            db.swipeEventDao().moveTo(b.id, target)
            db.bookDao().deleteById(b.id)
        }
    }

    private companion object {
        /** Adı katalogdakinden farklı olan örnek kitaplar ("1984" ↔ "Bin Dokuz Yüz Seksen Dört"). */
        val SAMPLE_TO_CATALOG = mapOf(
            "bin-dokuz-yuz-seksen-dort" to "Q208460",
            "ince-memed" to "Q1919989",
            "ask-i-memnu" to "Q2876569",
            "mai-ve-siyah" to "Q6104838",
            "cikolata-fabrikasi" to "Q466605",
            "dune" to "Q190192",
            "ve-sonra-hic-kimse" to "Q214132",
            "sapiens" to "Q12411055",
            "zamanin-kisa-tarihi" to "Q471726",
            "kozmos" to "Q1194705",
        )
    }

    suspend fun needingAnalysis(limit: Int): List<Book> = db.bookDao().needingAnalysis(limit)

    suspend fun setAnalysis(id: String, themes: List<String>, pages: Int?, coverId: Long?) =
        db.bookDao().setAnalysis(id, themes.joinToString("|"), pages, coverId)

    suspend fun findByIsbn(isbn: String): Book? = db.bookDao().findByIsbn(isbn)

    /**
     * Çevrim içi gelen eserleri ekler; zaten olanları (aynı kimlik ya da aynı ad + yazar) atlar.
     * Eklenen eser sayısını döndürür.
     */
    suspend fun addOnlineBooks(books: List<Book>): Int {
        if (books.isEmpty()) return 0
        val existing = db.bookDao().all()
        val ids = existing.map { it.id }.toHashSet()
        val keys = existing.map { dedupeKey(it) }.toHashSet()
        // Aynı eser farklı adla gelebilir ("1984" ↔ "Bin Dokuz Yüz Seksen Dört"): ortak ISBN de eşleşme sayılır.
        val isbns = existing.flatMap { isbnList(it) }.toHashSet()
        val fresh = books
            .filter { it.id !in ids && dedupeKey(it) !in keys && isbnList(it).none { i -> i in isbns } }
            .distinctBy { dedupeKey(it) }
        db.bookDao().insertAll(fresh)
        return fresh.size
    }

    /** Tek bir çevrim içi eseri kaydeder (zaten varsa mevcut kimliği döndürür). */
    suspend fun saveOnlineBook(book: Book): String {
        val existing = db.bookDao().all().firstOrNull { it.id == book.id || dedupeKey(it) == dedupeKey(book) }
        if (existing != null) return existing.id
        db.bookDao().upsert(book)
        return book.id
    }

    private fun isbnList(b: Book): List<String> =
        b.isbns.orEmpty().split(',', ' ', '|').map { it.trim() }.filter { it.length >= 10 }

    private fun dedupeKey(b: Book): String =
        normalizeKey(b.title) + "|" + normalizeKey(b.author.substringBefore(","))

    private fun normalizeKey(s: String): String {
        val lower = s.replace('İ', 'i').replace('I', 'ı').lowercase(java.util.Locale.forLanguageTag("tr")).replace('ı', 'i')
        return java.text.Normalizer.normalize(lower, java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
    }

    /** Kullanıcının elle ya da ISBN ile eklediği kitap; yalnızca kendi kütüphanesinde görünür. */
    suspend fun addUserBook(
        title: String,
        author: String,
        category: Category,
        pages: Int?,
        year: Int?,
        isbn: String?,
        coverId: Long?,
    ): String {
        val id = "user-" + (isbn ?: System.currentTimeMillis().toString())
        db.bookDao().upsert(
            Book(
                id = id,
                title = title.trim(),
                author = author.trim(),
                year = year,
                category = category.id,
                pages = pages,
                description = null,
                coverId = coverId,
                series = null,
                seriesIndex = null,
                easyEntry = false,
                isSample = false,
                popularity = 0,
                isbns = isbn,
                source = SOURCE_USER,
            ),
        )
        return id
    }

    suspend fun recordSwipe(bookId: String, status: ReadingStatus, mode: SwipeMode) {
        db.withTransaction { recordSwipeInTransaction(bookId, status, mode) }
    }

    /** Bir tarama ekranının tüm yanıtları tek işlemde kaydedilir; yarım katalog sıralaması oluşmaz. */
    suspend fun recordArchivePage(page: List<Book>, selected: Set<String>): Pair<List<Book>, Map<String, UserBook>> = db.withTransaction {
        for (b in page) {
            recordSwipeInTransaction(b.id, if (b.id in selected) ReadingStatus.READ else ReadingStatus.NOT_READ, SwipeMode.ARCHIVE)
        }
        // Kaydetme ve sonraki sıralama aynı tutarlı DB anından beslenir.
        db.bookDao().all() to db.userBookDao().all().associateBy { it.bookId }
    }

    private suspend fun recordSwipeInTransaction(bookId: String, status: ReadingStatus, mode: SwipeMode) {
        val previous = db.userBookDao().get(bookId)
        db.swipeEventDao().insert(
            SwipeEvent(
                bookId = bookId,
                action = status.name,
                previousStatus = previous?.status,
                timestamp = System.currentTimeMillis(),
                mode = mode.key,
            ),
        )
        upsertStatus(bookId, status, previous)
    }

    /** Son kaydırmayı geri alır; geri alınan kitabın kimliğini döndürür. */
    suspend fun undoLastSwipe(): String? = db.withTransaction {
        val last = db.swipeEventDao().last() ?: return@withTransaction null
        val previous = ReadingStatus.from(last.previousStatus)
        if (previous == null) {
            db.userBookDao().delete(last.bookId)
        } else {
            upsertStatus(last.bookId, previous, db.userBookDao().get(last.bookId))
        }
        db.swipeEventDao().delete(last.id)
        last.bookId
    }

    suspend fun setStatus(bookId: String, status: ReadingStatus) {
        upsertStatus(bookId, status, db.userBookDao().get(bookId))
    }

    suspend fun clearStatus(bookId: String) = db.userBookDao().delete(bookId)

    suspend fun drop(bookId: String, reason: String) {
        val current = db.userBookDao().get(bookId)
        db.userBookDao().upsert(
            (current ?: UserBook(bookId = bookId, status = ReadingStatus.DROPPED.name, updatedAt = now()))
                .copy(status = ReadingStatus.DROPPED.name, dropReason = reason, updatedAt = now()),
        )
    }

    suspend fun setRating(bookId: String, rating: Int?) {
        val current = db.userBookDao().get(bookId) ?: return
        db.userBookDao().upsert(current.copy(rating = rating, updatedAt = now()))
    }

    suspend fun setNote(bookId: String, note: String?) {
        val current = db.userBookDao().get(bookId) ?: return
        db.userBookDao().upsert(current.copy(note = note?.takeIf { it.isNotBlank() }, updatedAt = now()))
    }

    suspend fun saveSession(
        bookId: String?,
        startedAt: Long,
        endedAt: Long,
        minutes: Int,
        pagesRead: Int,
        endPage: Int?,
        note: String?,
        mood: Int?,
    ) {
        db.withTransaction {
            db.sessionDao().insert(
                ReadingSession(
                    bookId = bookId,
                    startedAt = startedAt,
                    endedAt = endedAt,
                    minutes = minutes,
                    pagesRead = pagesRead,
                    endPage = endPage,
                    note = note?.takeIf { it.isNotBlank() },
                    mood = mood,
                ),
            )
            if (bookId != null) {
                val current = db.userBookDao().get(bookId)
                val base = current ?: UserBook(bookId = bookId, status = ReadingStatus.READING.name, updatedAt = now())
                db.userBookDao().upsert(
                    base.copy(
                        status = if (base.statusEnum == ReadingStatus.READ) base.status else ReadingStatus.READING.name,
                        currentPage = endPage ?: base.currentPage,
                        updatedAt = now(),
                    ),
                )
            }
        }
    }

    /** Durum verilmiş eserler ve durumları (anonim katkı ve grup ilerlemesi için). */
    /** Tüm kitaplar ve durum haritası (tek seferlik okuma). */
    suspend fun snapshot(): Pair<List<Book>, Map<String, UserBook>> =
        db.bookDao().all() to db.userBookDao().all().associateBy { it.bookId }

    suspend fun allBooksWithStatus(): List<Pair<Book, UserBook>> {
        val books = db.bookDao().all().associateBy { it.id }
        return db.userBookDao().all().mapNotNull { ub -> books[ub.bookId]?.let { it to ub } }
    }

    /** Bu hafta (Pazartesiden beri) okuma yapılan gün sayısı ve toplam dakika. */
    suspend fun weekProgress(): Pair<Int, Int> {
        val monday = java.time.LocalDate.now().with(java.time.DayOfWeek.MONDAY)
        val since = monday.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val sessions = db.sessionDao().all().filter { it.startedAt >= since }
        val days = sessions.map {
            java.time.Instant.ofEpochMilli(it.startedAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        }.toSet().size
        val minutes = sessions.sumOf { it.minutes }
        return days to minutes
    }

    suspend fun exportJson(): String =
        DataPorter.exportJson(db.bookDao().all(), db.userBookDao().all(), db.sessionDao().all())

    suspend fun exportCsv(): String = DataPorter.exportCsvFile(db.bookDao().all(), db.userBookDao().all())

    /**
     * Yedeği içe aktarır ve eklenen durum sayısını döndürür. Tek transaction: herhangi bir hata olursa veritabanı
     * işlem öncesiyle aynı kalır (V5).
     *  - [ImportMode.MERGE]: mevcut kayıtların üzerine yazar, oturumları tekrar eklemez.
     *  - [ImportMode.REPLACE]: önce güvenlik yedeği alır, sonra kişisel kayıtları yedektekilerle değiştirir.
     */
    suspend fun importJson(text: String, mode: ImportMode = ImportMode.MERGE): Int {
        val data = DataPorter.parseJson(text)
        if (mode == ImportMode.REPLACE) backupDir?.let { LocalBackups.saveSafety(it, System.currentTimeMillis(), exportJson()) }
        return db.withTransaction {
            var writes = 0
            fun step() {
                writes++
                importFault?.invoke(writes)
            }
            if (mode == ImportMode.REPLACE) {
                db.userBookDao().deleteAll()
                db.sessionDao().deleteAll()
                db.bookDao().deleteUserAdded()
            }
            data.books.forEach { db.bookDao().upsert(it); step() }
            val known = db.bookDao().all().map { it.id }.toSet()
            val statuses = data.statuses.filter { it.bookId in known }
            statuses.forEach { db.userBookDao().upsert(it); step() }
            val existing = db.sessionDao().all().map { it.bookId to it.startedAt }.toSet()
            data.sessions.filter { (it.bookId to it.startedAt) !in existing }.forEach { db.sessionDao().insert(it); step() }
            statuses.size
        }
    }

    /** V5: kişisel kayıt (durum ya da oturum) var mı? */
    suspend fun hasPersonalData(): Boolean = db.userBookDao().all().isNotEmpty() || db.sessionDao().all().isNotEmpty()

    /** V5: bugünün otomatik yedeğini gerekiyorsa yazar (içerik değiştiyse, boş değilse). */
    suspend fun backupIfChanged(today: LocalDate = LocalDate.now(clock)): Boolean {
        val dir = backupDir ?: return false
        return LocalBackups.saveDaily(dir, today, exportJson())
    }

    /** V5: cihazdaki otomatik yedekler, en yeni önce. */
    fun localBackups(): List<LocalBackups.Entry> = backupDir?.let { LocalBackups.list(it) }.orEmpty()

    /** V5: kayıt yokken geri yüklemeye değer bir yedek varsa onu döndürür (bozulma/silinme sonrası kurtarma). */
    suspend fun restoreOffer(): LocalBackups.Entry? {
        val dir = backupDir ?: return null
        if (hasPersonalData()) return null
        return LocalBackups.latestUseful(dir)
    }

    suspend fun restoreLocal(entry: LocalBackups.Entry, mode: ImportMode): Int = importJson(entry.file.readText(), mode)

    /**
     * V5: veritabanı yeniden kurulduysa katalog kurulumu bitene kadar bekler (en çok [timeoutMs]); yoksa katalog
     * eserlerine ait durumlar içe aktarmada "bilinmeyen kitap" sayılıp düşerdi.
     */
    suspend fun awaitCatalog(timeoutMs: Long = 30_000) {
        val until = System.currentTimeMillis() + timeoutMs
        while (db.bookDao().count() < 100 && System.currentTimeMillis() < until) kotlinx.coroutines.delay(250)
    }

    /** Hesap ve veri silme: tüm kişisel veriler ve ayarlar silinir, katalog kalır. */
    suspend fun deleteAllPersonalData() {
        db.withTransaction {
            db.userBookDao().deleteAll()
            db.sessionDao().deleteAll()
            db.swipeEventDao().deleteAll()
            db.bookDao().deleteUserAdded()
        }
        // V5: cihazdaki otomatik yedekler de kişisel veridir; "tüm verilerimi sil" onları da siler.
        backupDir?.let { LocalBackups.deleteAll(it) }
        prefs.resetPersonal()
    }

    suspend fun readingDaysThisWeek(): Int {
        val weekStart = HabitEngine.weekStart(LocalDate.now(zone))
        return readingDays(db.sessionDao().all()).count { !it.isBefore(weekStart) }
    }

    suspend fun hasReadToday(): Boolean {
        val since = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
        return db.sessionDao().countReadingSince(since) > 0
    }

    // ---- V3: widget ve hatırlatma için tek seferlik okumalar (ağ yok) ----

    suspend fun allSessions(): List<ReadingSession> = db.sessionDao().all()

    /** Şu an okunan kitaplar, en son güncellenen önce. */
    suspend fun readingBooks(): List<BookWithStatus> =
        allBooksWithStatus()
            .filter { it.second.statusEnum == ReadingStatus.READING }
            .sortedByDescending { it.second.updatedAt }
            .map { BookWithStatus(it.first, it.second) }

    /** Widget'ın gösterdiği durum; [today] dışarıdan verilir (test için sabit saat). */
    suspend fun widgetState(today: LocalDate, zone: ZoneId = this.zone): com.kitapkaydir.app.domain.WidgetState {
        val sessions = allSessions()
        val days = readingDays(sessions)
        val habit = HabitEngine.compute(days, prefs.weeklyGoal.value, minOf(prefs.startDate, today), today)
        val reading = readingBooks()
        val loop = com.kitapkaydir.app.domain.HabitLoop.state(
            sessions, days, habit, prefs.weeklyGoal.value, prefs.dailyGoal.value, prefs.moments.value,
            reading.take(1), minOf(prefs.startDate, today), today, zone,
        )
        return com.kitapkaydir.app.domain.HabitLoop.widget(habit, loop, reading.firstOrNull())
    }

    private suspend fun upsertStatus(bookId: String, status: ReadingStatus, current: UserBook?) {
        db.userBookDao().upsert(
            (current ?: UserBook(bookId = bookId, status = status.name, updatedAt = now()))
                .copy(status = status.name, updatedAt = now()),
        )
    }

    private fun now() = System.currentTimeMillis()
}
