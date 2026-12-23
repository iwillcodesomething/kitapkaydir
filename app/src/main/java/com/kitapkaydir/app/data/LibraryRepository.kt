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
    /** Katalog kurulumu her zaman arka planda (V9.4): çağıran ana iş parçacığında olsa da ayrıştırma ve yazma IO'da. */
    suspend fun installCatalog(read: () -> CatalogInstaller.Catalog?) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        com.kitapkaydir.app.domain.IsIzleyici.bildir("katalog-kurulumu")
        installCatalogNow(read)
    }

    private suspend fun installCatalogNow(read: () -> CatalogInstaller.Catalog?) {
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
            // V6: raf, alıntı ve okuma tarihleri de katalog eserine taşınır (aynı rafta zaten varsa yinelenen silinir).
            db.libraryDao().moveShelfBooks(b.id, target)
            db.libraryDao().deleteShelfBooksOf(b.id)
            db.libraryDao().moveQuotes(b.id, target)
            db.libraryDao().movePeriods(b.id, target)
            db.bookDao().deleteById(b.id)
        }
    }

    private companion object {
        val ISARET = Regex("\\p{Mn}+")
        val HARF_DISI = Regex("[^a-z0-9]+")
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

    /**
     * V6: ISBN ile kitap. ISBN-10 ve ISBN-13 karşılıkları birlikte aranır; aday kayıtta numaranın tam olarak
     * geçtiği doğrulanır (LIKE başka bir numaranın içinde geçen parçayı da bulabilirdi).
     */
    suspend fun findByIsbn(isbn: String): Book? {
        val forms = com.kitapkaydir.app.domain.Isbn.forms(isbn).ifEmpty { listOfNotNull(com.kitapkaydir.app.domain.Isbn.clean(isbn)) }
        for (f in forms) {
            db.bookDao().findAllByIsbn(f).firstOrNull { b -> f in com.kitapkaydir.app.domain.Isbn.tokens(b.isbns) }?.let { return it }
        }
        return null
    }

    /**
     * Çevrim içi gelen eserleri ekler; zaten olanları (aynı kimlik ya da aynı ad + yazar) atlar.
     * Eklenen eser sayısını döndürür.
     */
    suspend fun addOnlineBooks(books: List<Book>): Int = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        // Kataloğun tamamı üzerinde eşleştirme: ana iş parçacığında değil (R8 duman testindeki ANR'nin kaynağı).
        com.kitapkaydir.app.domain.IsIzleyici.bildir("cevrimici-ekleme")
        addOnlineBooksNow(books)
    }

    private suspend fun addOnlineBooksNow(books: List<Book>): Int {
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
    suspend fun saveOnlineBook(book: Book): String = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        saveOnlineBookNow(book)
    }

    private suspend fun saveOnlineBookNow(book: Book): String {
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
            .replace(ISARET, "")
            .replace(HARF_DISI, " ")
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

    /**
     * Çok adımlı geri al: son [count] kaydırma olayını en yeniden eskiye tek işlemde geri sarar (6'lı ekran ya da
     * seri sorusu tek eylemde birden çok olay yazar). Geri alınan kitap kimliklerini döndürür.
     */
    suspend fun undoSwipes(count: Int): List<String> = db.withTransaction {
        val ids = ArrayList<String>(count)
        repeat(count) { undoLastSwipe()?.let { ids += it } }
        ids
    }

    /** [trackDates] false: geçmişte okunmuş kitabın işaretlenmesi (ör. ilk açılıştaki sevilen kitaplar); tarih yazılmaz. */
    suspend fun setStatus(bookId: String, status: ReadingStatus, trackDates: Boolean = true) = db.withTransaction {
        val previous = db.userBookDao().get(bookId)
        upsertStatus(bookId, status, previous)
        if (trackDates) trackPeriod(bookId, previous?.statusEnum, status)
    }

    /**
     * V6: okuma tarihleri. "Okuyorum"a geçiş açık bir okuma başlatır; "okudum"a geçiş açık okumayı bitirir, açık okuma
     * yoksa bugün bitmiş bir okuma ekler (tarih ayrıntıdan düzeltilebilir). Keşfet/tarama işaretlemeleri tarih yazmaz.
     */
    private suspend fun trackPeriod(bookId: String, previous: ReadingStatus?, status: ReadingStatus, at: Long = now()) {
        if (previous == status) return
        val lib = db.libraryDao()
        val open = lib.periodsFor(bookId).firstOrNull { it.finishedAt == null }
        when (status) {
            ReadingStatus.READING -> if (open == null) lib.insertPeriod(ReadingPeriod(bookId = bookId, startedAt = at, finishedAt = null))
            ReadingStatus.READ ->
                if (open != null) lib.upsertPeriod(open.copy(finishedAt = now()))
                else lib.insertPeriod(ReadingPeriod(bookId = bookId, startedAt = null, finishedAt = now()))
            else -> Unit
        }
    }

    /** V6: okunmuş kitabı yeniden okumaya başla (yeni bir okuma kaydı). */
    suspend fun reread(bookId: String) = db.withTransaction {
        val previous = db.userBookDao().get(bookId)
        upsertStatus(bookId, ReadingStatus.READING, previous)
        val lib = db.libraryDao()
        if (lib.periodsFor(bookId).none { it.finishedAt == null }) {
            lib.insertPeriod(ReadingPeriod(bookId = bookId, startedAt = now(), finishedAt = null))
        }
    }

    // ---- V6: raflar, alıntılar, okuma tarihleri ----

    val shelves: Flow<List<Shelf>> = db.libraryDao().observeShelves()

    /** Kitap → bulunduğu raf kimlikleri. */
    val shelfMembership: Flow<Map<String, Set<Long>>> =
        db.libraryDao().observeShelfBooks().map { list -> list.groupBy { it.bookId }.mapValues { e -> e.value.map { it.shelfId }.toSet() } }

    val allPeriods: Flow<List<ReadingPeriod>> = db.libraryDao().observeAllPeriods()

    val allQuotes: Flow<List<Quote>> = db.libraryDao().observeAllQuotes()

    /** Yedek tetikleyicisi için: raf, alıntı ya da tarih değişince değişen özet. */
    val libraryChanges: Flow<Int> = combine(shelves, db.libraryDao().observeShelfBooks(), allQuotes, allPeriods) { a, b, c, d ->
        listOf(a, b, c, d).hashCode()
    }

    suspend fun createShelf(name: String): Long? {
        val n = name.trim().take(40)
        if (n.isEmpty()) return null
        val lib = db.libraryDao()
        return lib.shelves().firstOrNull { it.name.equals(n, ignoreCase = true) }?.id ?: lib.insertShelf(Shelf(name = n, createdAt = now()))
    }

    suspend fun renameShelf(id: Long, name: String) {
        val n = name.trim().take(40)
        if (n.isNotEmpty()) db.libraryDao().renameShelf(id, n)
    }

    suspend fun deleteShelf(id: Long) = db.withTransaction {
        db.libraryDao().clearShelf(id)
        db.libraryDao().deleteShelf(id)
    }

    suspend fun setOnShelf(bookId: String, shelfId: Long, on: Boolean) {
        if (on) db.libraryDao().addToShelf(ShelfBook(shelfId, bookId, now())) else db.libraryDao().removeFromShelf(shelfId, bookId)
    }

    fun quotesFor(bookId: String): Flow<List<Quote>> = db.libraryDao().observeQuotes(bookId)

    suspend fun addQuote(bookId: String, text: String, page: Int?): Long? {
        val t = text.trim()
        if (t.isEmpty()) return null
        return db.libraryDao().insertQuote(Quote(bookId = bookId, text = t.take(2000), page = page?.takeIf { it > 0 }, createdAt = now()))
    }

    suspend fun deleteQuote(id: Long) = db.libraryDao().deleteQuote(id)

    fun periodsFor(bookId: String): Flow<List<ReadingPeriod>> = db.libraryDao().observePeriods(bookId)

    suspend fun updatePeriod(period: ReadingPeriod) = db.libraryDao().upsertPeriod(period)

    suspend fun deletePeriod(id: Long) = db.libraryDao().deletePeriod(id)

    private suspend fun clearLibraryTables() {
        val lib = db.libraryDao()
        lib.deleteAllShelfBooks()
        lib.deleteAllShelves()
        lib.deleteAllQuotes()
        lib.deleteAllPeriods()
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
                // V6: okuma oturumu açık bir okuma kaydı yoksa başlatır (başlangıç = oturumun başlangıcı).
                if (current?.statusEnum != ReadingStatus.READ) trackPeriod(bookId, null, ReadingStatus.READING, at = startedAt)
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

    suspend fun exportJson(): String {
        val lib = db.libraryDao()
        return DataPorter.exportJson(
            db.bookDao().all(), db.userBookDao().all(), db.sessionDao().all(),
            library = DataPorter.LibraryData(lib.shelves(), lib.shelfBooks(), lib.quotes(), lib.periods()),
            denetimler = prefs.denetimler.value,
        )
    }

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
                clearLibraryTables()
            }
            data.books.forEach { db.bookDao().upsert(it); step() }
            val known = db.bookDao().all().map { it.id }.toSet()
            val statuses = data.statuses.filter { it.bookId in known }
            statuses.forEach { db.userBookDao().upsert(it); step() }
            val existing = db.sessionDao().all().map { it.bookId to it.startedAt }.toSet()
            data.sessions.filter { (it.bookId to it.startedAt) !in existing }.forEach { db.sessionDao().insert(it); step() }
            // V6: raflar ada göre birleşir; alıntı ve okuma tarihleri yinelenmeden eklenir.
            val lib = db.libraryDao()
            val shelfIds = HashMap<Long, Long>()
            val byName = lib.shelves().associateBy { it.name }
            data.shelves.forEach { sh ->
                shelfIds[sh.id] = byName[sh.name]?.id ?: lib.insertShelf(sh.copy(id = 0)).also { step() }
            }
            data.shelfBooks.forEach { sb ->
                val sid = shelfIds[sb.shelfId] ?: return@forEach
                if (sb.bookId in known) { lib.addToShelf(sb.copy(shelfId = sid)); step() }
            }
            val quoteKeys = lib.quotes().map { Triple(it.bookId, it.text, it.createdAt) }.toHashSet()
            data.quotes.filter { it.bookId in known && Triple(it.bookId, it.text, it.createdAt) !in quoteKeys }
                .forEach { lib.insertQuote(it.copy(id = 0)); step() }
            val periodKeys = lib.periods().map { Triple(it.bookId, it.startedAt, it.finishedAt) }.toHashSet()
            data.periods.filter { it.bookId in known && Triple(it.bookId, it.startedAt, it.finishedAt) !in periodKeys }
                .forEach { lib.insertPeriod(it.copy(id = 0)); step() }
            statuses.size
        }.also {
            // V9.2: öneri denetimi turları ayarlarda; veritabanı işlemi başarıyla bittikten sonra yazılır.
            if (mode == ImportMode.REPLACE) prefs.setDenetimler(data.denetimler)
            else if (data.denetimler.isNotEmpty()) prefs.setDenetimler(OneriDenetimi.birlestir(prefs.denetimler.value, data.denetimler))
        }
    }

    /**
     * V9.2 "Bana göre değil": kitap önerilerden çıkar ve okurun seçtiği neden ([ZevkGeriBildirimi]) kaydedilir.
     * Kayıt "ilgimi çekmedi" durumudur; neden `dropReason` alanında kodludur (yedeğe girer).
     */
    suspend fun banaGoreDegil(bookId: String, neden: com.kitapkaydir.app.domain.ZevkGeriBildirimi.Neden, tema: String? = null) {
        val current = db.userBookDao().get(bookId)
        val kod = com.kitapkaydir.app.domain.ZevkGeriBildirimi.kodla(neden, tema)
        db.userBookDao().upsert(
            (current ?: UserBook(bookId = bookId, status = ReadingStatus.NOT_INTERESTED.name, updatedAt = now()))
                .copy(status = ReadingStatus.NOT_INTERESTED.name, dropReason = kod, updatedAt = now()),
        )
    }

    /**
     * V9.2 öneri denetimi turunu kaydeder ve işaretleri kayda geçirir: okudum → okudum (tarih yazılmaz, geçmiş okuma),
     * ilgimi çeker → okuma listesi, alakasız → yalnızca o kitap gizlenir ("neden:denetim"), tanıyorum → değişmez.
     */
    suspend fun denetimiKaydet(tur: OneriDenetimi.Tur) {
        db.withTransaction {
            for (k in tur.kayitlar) {
                when (k.isaret) {
                    OneriDenetimi.Isaret.OKUDUM -> setStatus(k.bookId, ReadingStatus.READ, trackDates = false)
                    OneriDenetimi.Isaret.ILGIMI_CEKER -> setStatus(k.bookId, ReadingStatus.WANT)
                    OneriDenetimi.Isaret.ALAKASIZ -> banaGoreDegil(k.bookId, com.kitapkaydir.app.domain.ZevkGeriBildirimi.Neden.DENETIM)
                    OneriDenetimi.Isaret.TANIYORUM -> Unit
                }
            }
        }
        prefs.addDenetim(tur)
    }

    /** V5: kişisel kayıt (durum ya da oturum) var mı? */
    suspend fun hasPersonalData(): Boolean =
        db.userBookDao().all().isNotEmpty() || db.sessionDao().all().isNotEmpty() || db.libraryDao().quotes().isNotEmpty()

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
            clearLibraryTables()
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
