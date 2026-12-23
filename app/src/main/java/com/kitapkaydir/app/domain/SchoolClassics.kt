package com.kitapkaydir.app.domain

import com.kitapkaydir.app.data.Book
import java.text.Normalizer

/**
 * Okul yıllarında sık okunan eserler (resources/school_classics.txt). "Okumuş olabileceklerin" destesinde
 * öne alınır: Türkiye'de bir okurun büyük olasılıkla okuduğu kitaplar ilk kartlarda çıkarsa kullanıcı geçmişini
 * çok daha hızlı kaydeder.
 */
object SchoolClassics {
    // Düzenli ifadeler bir kez derlenir (norm her eser için çağrılır); diğer alanlardan önce kurulmalı.
    private val ISARET = Regex("\\p{Mn}+")
    private val HARF_DISI = Regex("[^a-z0-9 ]")
    private val BOSLUK = Regex("\\s+")


    private data class Entry(val title: String, val author: String)

    private val entries: List<Entry> by lazy {
        val text = SchoolClassics::class.java.getResourceAsStream("/school_classics.txt")
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: return@lazy emptyList()
        text.lines()
            .filter { it.isNotBlank() && !it.trimStart().startsWith("#") }
            .mapNotNull { line ->
                val parts = line.split("|")
                if (parts.size != 2) null else Entry(norm(parts[0]), norm(parts[1]))
            }
    }

    fun norm(s: String): String =
        Normalizer.normalize(s.replace("İ", "i").replace("I", "ı").lowercase().replace('ı', 'i'), Normalizer.Form.NFD)
            .replace(ISARET, "")
            .replace(HARF_DISI, " ")
            .replace(BOSLUK, " ")
            .trim()

    private val memo = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    fun contains(book: Book): Boolean = memo.getOrPut(book.id + "|" + book.title) { compute(book) }

    private fun compute(book: Book): Boolean {
        val t = norm(book.title)
        val a = norm(book.author)
        return entries.any { e -> (t == e.title || t.startsWith(e.title + " ")) && e.author in a }
    }
}
