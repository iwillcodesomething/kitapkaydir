package com.kitapkaydir.app.domain

import com.kitapkaydir.app.data.Book
import java.text.Normalizer
import java.util.Locale

/** Tamamen yerel, deterministik katalog araması. */
object Search {
    // Düzenli ifadeler bir kez derlenir: fold kataloğun her eseri için çağrılır.
    private val ISARET = Regex("\\p{M}+")
    private val HARF_DISI = Regex("[^\\p{L}\\p{N}]+")

    fun fold(text: String): String = Normalizer.normalize(
        text.replace('İ', 'i').replace('I', 'ı').lowercase(Locale.ROOT).replace('ı', 'i'),
        Normalizer.Form.NFKD,
    ).replace(ISARET, "").replace(HARF_DISI, " ").trim()

    private fun aliases(book: Book): List<String> {
        val result = book.aliases.orEmpty().split('|').map(::fold).filter { it.isNotEmpty() }.toMutableList()
        if (book.seriesIndex != null && !book.series.isNullOrBlank()) {
            val series = fold(book.series).removeSuffix(" serisi").removeSuffix(" series")
            result += "$series ${book.seriesIndex}"
        }
        return result
    }

    /** Gerçek Damerau-Levenshtein (komşu harf değişimi dahil); uzunluk farkıyla erken eleme. */
    internal fun distance(a: String, b: String): Int {
        if (kotlin.math.abs(a.length - b.length) > 2) return 3
        val max = a.length + b.length
        val d = Array(a.length + 2) { IntArray(b.length + 2) }
        d[0][0] = max
        for (i in 0..a.length) { d[i + 1][0] = max; d[i + 1][1] = i }
        for (j in 0..b.length) { d[0][j + 1] = max; d[1][j + 1] = j }
        val last = mutableMapOf<Char, Int>()
        for (i in 1..a.length) {
            var db = 0
            for (j in 1..b.length) {
                val i1 = last[b[j - 1]] ?: 0
                val j1 = db
                val cost = if (a[i - 1] == b[j - 1]) { db = j; 0 } else 1
                d[i + 1][j + 1] = minOf(
                    d[i][j] + cost, d[i + 1][j] + 1, d[i][j + 1] + 1,
                    d[i1][j1] + (i - i1 - 1) + 1 + (j - j1 - 1),
                )
            }
            last[a[i - 1]] = i
        }
        return d[a.length + 1][b.length + 1]
    }

    private fun score(book: Book, q: String): Int? {
        val title = fold(book.title)
        val author = fold(book.author)
        val authorWords = author.split(' ')
        val aliases = aliases(book)
        val isbn = q.replace(" ", "")
        if (title == q || author == q || q in authorWords ||
            book.isbns.orEmpty().split(',').any { it.trim() == isbn }) return 0
        // Tam bir takma ad da eser kimliğidir; ilgisiz ve yalnızca önek eşleşmesi onu geçemez.
        if (q in aliases) return 1
        if (title.startsWith(q) || author.startsWith(q)) return 2
        if (aliases.any { it.startsWith(q) }) return 3
        if (title.contains(q) || author.contains(q) || aliases.any { it.contains(q) }) return 4
        if (q.length < 6) return null
        val fields = listOf(title, author) + aliases
        val count = q.split(' ').size
        val candidates = fields.flatMap { field ->
            listOf(field) + field.split(' ').windowed(count).map { it.joinToString(" ") }
        }
        val best = candidates.filter { kotlin.math.abs(it.length - q.length) <= 2 }
            .minOfOrNull { distance(q, it) } ?: return null
        return if (best <= 2) 4 + best else null
    }

    fun <T> rank(items: List<T>, query: String, book: (T) -> Book): List<T> {
        val q = fold(query)
        if (q.isEmpty()) return items
        return items.mapNotNull { item -> score(book(item), q)?.let { Triple(item, it, book(item)) } }
            .sortedWith(compareBy<Triple<T, Int, Book>> { it.second }
                .thenByDescending { it.third.popularity }.thenBy { it.third.id })
            .map { it.first }
    }
}
