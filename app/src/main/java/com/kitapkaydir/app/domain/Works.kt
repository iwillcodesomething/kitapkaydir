package com.kitapkaydir.app.domain

import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.SOURCE_ONLINE
import com.kitapkaydir.app.data.SOURCE_USER
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.data.statusEnum

/**
 * Aynı eserin farklı kayıtları (KARARLAR #78): "1984" ile "Bin Dokuz Yüz Seksen Dört", bir çevirinin başka yazıdaki
 * kopyası ya da internetten eklenen baskı. Kural: yazarın soyadı aynı ve iki kaydın başlık/takma adlarından biri
 * (katlanmış hâliyle, en az 4 karakter) ortak. Cilt numarası taşıyan adlar (I, II, 4, …) ve farklı seri sırası
 * eşleşmeyi engeller (İnce Memed I ≠ II); tek kelimelik ortak ad ancak kayıtlardan birinin asıl başlığıysa sayılır.
 *
 * Motor ([Recommender], [ReadPredictor]) her grubu tek eser sayar: kayıtlardan birine verilen yanıt gruba verilmiş
 * sayılır, öneride ve destede grubun yalnızca temsilcisi (katalog kaydı, en bilinen) görünür.
 */
object Works {
    private val VOLUME = Regex("^(?:[ivx]{1,4}|\\d{1,2})$")

    private fun authorKey(author: String): String =
        Search.fold(author.substringBefore(',')).split(' ').lastOrNull().orEmpty()

    private fun titleKeys(b: Book): List<String> =
        (listOf(b.title) + b.aliases.orEmpty().split('|')).map(Search::fold)
            .filter { k -> k.length >= 4 && k.split(' ').none { VOLUME.matches(it) } }
            .distinct()

    private fun rank(b: Book): Int =
        (if (b.source == SOURCE_ONLINE || b.source == SOURCE_USER) 0 else 2_000_000) +
            (if (b.id.startsWith("Q")) 1_000_000 else 0) + b.popularity

    @Volatile private var cacheKey: List<Book>? = null
    @Volatile private var cache: Map<String, String> = emptyMap()

    /** Kayıt kimliği → temsilci kimliği; yalnız çoğul gruplar yer alır. */
    fun canonical(books: List<Book>): Map<String, String> {
        if (cacheKey === books) return cache
        val out = compute(books)
        cache = out; cacheKey = books
        return out
    }

    /**
     * Kullanıcının kendi listesindeki (okunanlar gibi) öğeleri eser başına bire indirir; sıra korunur, gruptan ilk
     * görülen kalır. Sayaçlar "1984" ile "Bin Dokuz Yüz Seksen Dört"ü iki kitap saymasın diye. Motorun büyük
     * katalog önbelleğini bozmamak için [canonical] önbelleğine dokunmaz.
     */
    fun <T> tekEser(items: List<T>, book: (T) -> Book): List<T> {
        if (items.size < 2) return items
        val canon = compute(items.map(book))
        if (canon.isEmpty()) return items
        val seen = HashSet<String>()
        return items.filter { val b = book(it); seen.add(canon[b.id] ?: b.id) }
    }

    private fun compute(books: List<Book>): Map<String, String> {
        val parent = HashMap<String, String>()
        fun find(x: String): String {
            var r = x
            while (true) { val p = parent[r] ?: return r; if (p == r) return r; r = p }
        }
        val byKey = HashMap<String, Book>()
        for (b in books) {
            val a = authorKey(b.author)
            if (a.isEmpty()) continue
            for (k in titleKeys(b)) {
                val other = byKey.putIfAbsent("$a|$k", b) ?: continue
                if (other.id == b.id) continue
                // Tek kelimelik ortak ad ("Plays", "Asterix") ancak kayıtlardan birinin asıl başlığıysa eşleştirir.
                if (' ' !in k && k != Search.fold(b.title) && k != Search.fold(other.title)) continue
                if (other.series != null && b.series != null && other.seriesIndex != b.seriesIndex) continue
                val ra = find(other.id); val rb = find(b.id)
                if (ra != rb) parent[rb] = ra
            }
        }
        val byId = books.associateBy { it.id }
        val members = HashMap<String, MutableList<Book>>()
        val linked = HashSet<String>(parent.keys).apply { addAll(parent.values) }
        for (b in books) if (b.id in linked) members.getOrPut(find(b.id)) { ArrayList() } += b
        val out = HashMap<String, String>()
        for ((_, list) in members) {
            if (list.size < 2) continue
            val head = list.maxBy { rank(it) }.id
            for (m in list) if (byId.containsKey(m.id)) out[m.id] = head
        }
        return out
    }

    private val STRENGTH = listOf(
        ReadingStatus.READ, ReadingStatus.READING, ReadingStatus.DROPPED, ReadingStatus.WANT,
        ReadingStatus.NOT_INTERESTED, ReadingStatus.UNSURE, ReadingStatus.NOT_READ,
    )

    /** Grupları tek esere indirir: temsilci olmayan kayıtlar listeden çıkar, yanıtları temsilciye taşınır. */
    fun collapse(books: List<Book>, user: Map<String, UserBook>): Pair<List<Book>, Map<String, UserBook>> {
        val canon = canonical(books)
        if (canon.isEmpty()) return books to user
        val outBooks = books.filter { (canon[it.id] ?: it.id) == it.id }
        val outUser = HashMap<String, UserBook>(user.size)
        for ((id, u) in user) {
            val head = canon[id] ?: id
            val prev = outUser[head]
            outUser[head] = if (prev == null) u.copy(bookId = head) else stronger(prev, u).copy(bookId = head)
        }
        return outBooks to outUser
    }

    private fun stronger(a: UserBook, b: UserBook): UserBook {
        val ia = STRENGTH.indexOf(a.statusEnum).let { if (it < 0) 99 else it }
        val ib = STRENGTH.indexOf(b.statusEnum).let { if (it < 0) 99 else it }
        val win = if (ib < ia) b else a
        return win.copy(rating = listOfNotNull(a.rating, b.rating).maxOrNull())
    }
}
