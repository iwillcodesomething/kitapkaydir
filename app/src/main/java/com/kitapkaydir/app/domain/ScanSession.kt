package com.kitapkaydir.app.domain

import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.ui.L

/**
 * "Okuduklarımı ekle" 6'lı hızlı tarama oturumunun durumu (V3.5): yanıtlanan kartlar, seri/yazar soruları, kapsam
 * göstergesi ve durma önerisi. Saf Kotlin; veritabanı yazımı çağırana aittir. Uygulama (AppViewModel) ve tekrar
 * oynatma testleri aynı sınıfı kullanır; böylece ölçülen akış ekrandaki akışla birebir aynıdır.
 */
class ScanSession {

    /** Seri/yazar sorusu: "Bu seriden/yazardan başka hangilerini okudun?" */
    data class Question(val key: String, val title: String, val books: List<Book>)

    /** Yanıtlanan (ekrandan kalkan) kitaplar. */
    val hidden: MutableSet<String> = LinkedHashSet()
    val tallies: MutableList<ScanCoverage.Tally> = ArrayList()
    private val asked = HashSet<String>()
    private val queue = ArrayDeque<Question>()
    var stopDismissedAt: Int = -1
        private set

    /** Sıralı desteden ekrandaki 6 kart. */
    fun page(deck: List<Book>): List<Book> = deck.asSequence().filter { it.id !in hidden }.take(6).toList()

    /** Ekran kaydedildi: seçilenler okudum, diğerleri okumadım. Okunanlar için sorular kuyruğa girer. */
    fun pageSaved(page: List<Book>, selected: Set<String>, all: List<Book>, status: Map<String, UserBook>) {
        val hits = page.count { it.id in selected }
        tallies += ScanCoverage.Tally(hits, hits)
        hidden += page.map { it.id }
        enqueue(page.filter { it.id in selected }, all, status)
    }

    /**
     * Soru kaydedildi: seçilenler okudum, listede gösterilip seçilmeyenler okumadım. Serinin sıradaki cildi okunduysa
     * bir sonraki cilt hemen sorulur (seri zinciri); okunmadıysa seri orada kapanır.
     */
    fun questionSaved(q: Question, selected: Set<String>, all: List<Book>, status: Map<String, UserBook>) {
        if (tallies.isNotEmpty() && selected.isNotEmpty()) {
            val last = tallies.removeAt(tallies.lastIndex)
            tallies += last.copy(found = last.found + q.books.count { it.id in selected })
        }
        hidden += q.books.map { it.id }
        q.books.filter { it.id in selected }.forEach { asked += "a:${it.author}" }
        val read = q.books.filter { it.id in selected }
        if (q.key.startsWith("s:")) {
            for (b in read) {
                val next = questionFor(b, all, status) ?: continue
                if (asked.add(next.key)) queue.addFirst(next)
            }
        } else if (q.key.startsWith("a:") && read.isNotEmpty()) {
            // Yazar zinciri: tanınmış eserlerden en az biri okunduysa sıradaki tanınmış 3 eser sorulur; hiçbiri
            // okunmadıysa yazar burada kapanır (yazar doygunluğu).
            val next = authorQuestion(read.first(), all, status, q.key.substringAfterLast('#', "0").toIntOrNull()?.plus(1) ?: 1)
            if (next != null && asked.add(next.key)) queue.addFirst(next)
        }
    }

    /** Okunan kitaplar için seri ya da yazar sorusunu kuyruğa ekler (aynı grup bir kez sorulur). */
    fun enqueue(readBooks: List<Book>, all: List<Book>, status: Map<String, UserBook>) {
        for (b in readBooks) {
            val q = questionFor(b, all, status) ?: continue
            if (!asked.add(q.key)) continue
            queue.addLast(q)
        }
    }

    /** Sıradaki soru (yanıtlanmış kitaplar çıkarılmış); yoksa null. */
    fun next(): Question? {
        while (queue.isNotEmpty()) {
            val q = queue.removeFirst()
            val pending = q.books.filter { it.id !in hidden }
            if (pending.isNotEmpty()) return q.copy(books = pending)
        }
        return null
    }

    fun dismissStop() { stopDismissedAt = tallies.size }

    val screens: Int get() = tallies.size
    val found: Int get() = tallies.sumOf { it.found }
    val coveragePercent: Int? get() = ScanCoverage.estimate(tallies)
    val suggestStop: Boolean get() = ScanCoverage.suggestStop(tallies) && tallies.size >= stopDismissedAt + 3

    companion object {
        /**
         * Okunan bir kitap için sorulacak grup (V3.5):
         * - sıralı seri (≤ [ScanRanker.MAX_SEQUENTIAL_SERIES] cilt): yalnızca **sıradaki cilt** (okunan en büyük
         *   sıranın bir sonrakisi); okurun izlediği seride bir cilt "okumadım" denmişse seri kapanır, soru yok;
         * - sırasız seri: serinin yanıtlanmamış kitapları (en çok 12);
         * - diğer (uzun "seriler" dahil): yazarın **tanınmış** eserleri — yanıtlanmamışlardan yazar içi popülerlikte
         *   ilk 3 (en az 2 tane varsa).
         */
        fun questionFor(b: Book, all: List<Book>, status: Map<String, UserBook>): Question? {
            val series = b.series
            val seriesSize = if (series == null) 0 else all.count { it.series == series }
            if (series != null && b.seriesIndex != null && seriesSize <= ScanRanker.MAX_SEQUENTIAL_SERIES) {
                val vols = all.filter { it.series == series && it.seriesIndex != null }
                fun read(x: Book) = x.id == b.id || status[x.id]?.let { ReadPredictor.isHit(it) } == true
                val lastRead = vols.filter { read(it) }.maxOf { it.seriesIndex!! }
                val firstRead = vols.filter { read(it) }.minOf { it.seriesIndex!! }
                val closed = vols.any { !read(it) && status[it.id] != null && it.seriesIndex!! > firstRead }
                if (closed) return null
                val next = vols.filter { status[it.id] == null && it.id != b.id && it.seriesIndex!! > lastRead }
                    .minByOrNull { it.seriesIndex!! } ?: return null
                val name = series.removeSuffix(" serisi").removeSuffix(" Serisi")
                return Question("s:$series:${next.seriesIndex}",
                    L.t("$name serisinin sıradaki kitabını da okudun mu?", "Have you also read the next book of $name?"), listOf(next))
            }
            return if (series != null && seriesSize <= ScanRanker.MAX_SEQUENTIAL_SERIES) {
                val others = all.filter { it.series == series && it.id != b.id && status[it.id] == null }
                    .sortedBy { it.seriesIndex ?: Int.MAX_VALUE }.take(12)
                if (others.isEmpty()) return null
                val name = series.removeSuffix(" serisi").removeSuffix(" Serisi")
                Question("s:$series", L.t("$name serisinden başka hangilerini okudun?", "Which other books of $name have you read?"), others)
            } else authorQuestion(b, all, status, 0)
        }

        /** Yazarın yanıtlanmamış eserlerinden yazar içi popülerlikte ilk 3'ü (en az 2 tane varsa). */
        fun authorQuestion(b: Book, all: List<Book>, status: Map<String, UserBook>, round: Int): Question? {
            val others = all.filter { it.author == b.author && it.id != b.id && status[it.id] == null }
                .sortedByDescending { it.popularity }.take(3)
            if (others.size < 2) return null
            val a = b.author.substringBefore(",")
            return Question("a:${b.author}" + (if (round > 0) "#$round" else ""),
                L.t("$a kitaplarından başka hangilerini okudun?", "Which other books by $a have you read?"), others)
        }
    }
}
