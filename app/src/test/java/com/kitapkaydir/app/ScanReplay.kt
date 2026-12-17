package com.kitapkaydir.app

import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.domain.Recommender
import com.kitapkaydir.app.domain.ScanRanker
import com.kitapkaydir.app.domain.ScanSession

/**
 * 6'lı hızlı taramanın ekransız tekrar oynatması (V3.5). Motor sıfırdan başlar; her ekranda uygulamadaki gibi
 * `Recommender.archiveDeck(quickScan = true)` sırasıyla 6 kart gösterilir, kahin (okurun gerçek yanıtları)
 * okuduklarını seçer, ardından seri/yazar soruları aynı `ScanSession` mantığıyla sorulur. Her gösterilen kart
 * (ızgara ya da soru listesi) bir karttır. Motorun hiçbir iç değeri kahine verilmez.
 */
object ScanReplay {

    /** Gösterilen bir kart: kitap, okunmuş mu, soru listesinden mi geldi, kaçıncı ekranda. */
    data class Card(val book: Book, val hit: Boolean, val viaQuestion: Boolean, val screen: Int, val source: String? = null)

    class Result(val cards: List<Card>, val stopAtCard: Int?, val stopAtScreen: Int?, val screens: Int) {
        val hits: List<Int> get() = cards.mapIndexedNotNull { i, c -> if (c.hit) i + 1 else null }

        /** N. okunanın bulunduğu kart (1'den başlar) ya da null. */
        fun nthHit(n: Int): Int? = hits.getOrNull(n - 1)

        /** İlk [upToHits] okunan bulunana kadar en uzun okunmasız kart serisi. */
        fun longestDry(upToHits: Int): Int {
            val end = nthHit(upToHits) ?: cards.size
            var best = 0
            var run = 0
            for (i in 0 until end) {
                if (cards[i].hit) run = 0 else { run++; if (run > best) best = run }
            }
            return best
        }

        fun foundWithin(n: Int): Int = cards.take(n).count { it.hit }

        /**
         * Kullanıcı denemesindeki "k. ekranda bulunan" ile aynı an: k. ekranın ızgarası kaydedildiğinde bulunanlar
         * (ilk k ekranın ızgara isabetleri + ilk k−1 ekranın ardından sorulan sorulardaki isabetler).
         */
        fun foundAtScreen(k: Int): Int = cards.count { it.hit && (it.screen < k || (it.screen == k && !it.viaQuestion)) }

        /** Ekran başına bulunan (ızgara + ardından gelen sorular). */
        fun perScreen(): List<Int> = (1..screens).map { s -> cards.count { it.hit && it.screen == s } }

        /** En uzun okunmasız ekran serisi (ızgara + soru); ilk [upToScreens] ekran içinde. */
        fun longestDryScreens(upToScreens: Int = screens): Int {
            var best = 0
            var run = 0
            for (n in perScreen().take(upToScreens)) { if (n == 0) { run++; best = maxOf(best, run) } else run = 0 }
            return best
        }
    }

    /**
     * @param read okurun okuduğu kitaplar (kahin)
     * @param maxCards bu kadar kart gösterilince durur
     */
    fun run(
        books: List<Book>,
        read: Set<String>,
        maxCards: Int,
        ageRange: String? = null,
        seed: Long = MEASURE_SEED,
        maxScreens: Int = Int.MAX_VALUE,
        withSources: Boolean = false,
    ): Result {
        // Veritabanındaki gibi ekleme sırası korunur (`SELECT * FROM user_books`): motorun model kurulumu bu sırayı izler.
        val status = LinkedHashMap<String, UserBook>()
        val session = ScanSession()
        val cards = ArrayList<Card>()
        var stopAtCard: Int? = null
        var stopAtScreen: Int? = null
        var clock = 0L
        fun record(list: List<Book>, selected: Set<String>) {
            for (b in list) {
                clock++
                status[b.id] = UserBook(b.id, if (b.id in selected) ReadingStatus.READ.name else ReadingStatus.NOT_READ.name, updatedAt = clock)
            }
        }
        fun checkStop() {
            if (stopAtCard == null && session.suggestStop) { stopAtCard = cards.size; stopAtScreen = session.screens }
        }
        while (cards.size < maxCards && session.screens < maxScreens) {
            val deck = Recommender.archiveDeck(books, status, seed, ageRange, emptySet(), quickScan = true)
            val page = session.page(deck)
            if (page.isEmpty()) break
            val selected = page.filter { it.id in read }.map { it.id }.toSet()
            // Ölçüm için: ekran kurulduğu andaki geçmişle her kartı öneren kaynak (sıralamayı etkilemez).
            val src = if (withSources) ScanRanker.sources(books, status, seed, ageRange) else emptyMap()
            record(page, selected)
            val screen = session.screens + 1
            page.forEach { cards += Card(it, it.id in selected, false, screen, src[it.id]) }
            session.pageSaved(page, selected, books, status)
            checkStop()
            var q = session.next()
            while (q != null && cards.size < maxCards) {
                val sel = q.books.filter { it.id in read }.map { it.id }.toSet()
                record(q.books, sel)
                q.books.forEach { cards += Card(it, it.id in sel, true, screen) }
                session.questionSaved(q, sel, books, status)
                checkStop()
                q = session.next()
            }
        }
        return Result(cards.take(maxCards), stopAtCard?.coerceAtMost(maxCards), stopAtScreen, session.screens)
    }
}
