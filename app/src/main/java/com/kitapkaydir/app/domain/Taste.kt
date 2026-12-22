package com.kitapkaydir.app.domain

import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.data.statusEnum
import com.kitapkaydir.app.data.themeIds
import com.kitapkaydir.app.ui.L
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/** Eserin yazıldığı dönem (okur profilinde dönem eğilimi için). */
enum class Era(val tr: String, val en: String) {
    OLD("1800 öncesi", "before 1800"),
    C19("19. yüzyıl", "19th century"),
    EARLY20("1900–1949", "1900–1949"),
    MODERN("1950–1999", "1950–1999"),
    NOW("2000 sonrası", "2000 onwards"),
    ;

    val label: String get() = L.t(tr, en)

    companion object {
        fun of(year: Int?): Era? = when {
            year == null -> null
            year < 1800 -> OLD
            year < 1900 -> C19
            year < 1950 -> EARLY20
            year < 2000 -> MODERN
            else -> NOW
        }
    }
}

/**
 * Okur profili: kullanıcının okuduğu, okuduğu sırada olduğu, okumak istediği ve bıraktığı kitaplardan
 * çıkarılır. Puan (yıldız) verilen kitaplar daha güçlü sinyaldir; bırakılan ve düşük puanlı kitaplar
 * temaları geri iter.
 *
 * - themes: tema → tercih (-1…1)
 * - pageCenter/pageSpread: rahat edilen uzunluk (log ölçekte, yalnızca bitirilen ve beğenilen kitaplardan)
 * - era: dönemlerin beğenilen kitaplar içindeki payı
 */
data class TasteProfile(
    val themes: Map<String, Double>,
    val categories: Map<String, Double>,
    val authors: Map<String, Double>,
    val pageCenter: Double?,
    val pageSpread: Double,
    val pageRange: IntRange?,
    val era: Map<Era, Double>,
    /** Profile sinyal veren kitap sayısı. */
    val signalCount: Int,
    /** Bunlardan teması çıkarılmış olanlar. */
    val analyzedCount: Int,
    /** Teması henüz çıkarılmamış (internet analizi bekleyen) olanlar. */
    val pendingCount: Int,
    /** "Çok uzun" diye bırakılan en kısa kitabın sayfa sayısı: bundan uzun kitaplar geri itilir. */
    val tooLongFrom: Int? = null,
    /** "Fazla zor" diye bırakılan kitap var: giriş kolay kitaplar öne alınır. */
    val prefersEasy: Boolean = false,
) {
    /** Tema bilgisinin ne kadar güvenilir olduğu (0…1): 6 analiz edilmiş kitapta tam güven. */
    val confidence: Double get() = (analyzedCount / 6.0).coerceIn(0.0, 1.0)

    val likedThemes: List<Pair<String, Double>>
        get() = themes.entries.filter { it.value > 0.15 }.sortedByDescending { it.value }.map { it.key to it.value }

    val avoidedThemes: List<Pair<String, Double>>
        get() = themes.entries.filter { it.value < -0.2 }.sortedBy { it.value }.map { it.key to it.value }

    val topAuthors: List<String>
        get() = authors.entries.filter { it.value >= 1.0 }.sortedByDescending { it.value }.map { it.key }

    val mainEra: Era? get() = era.entries.filter { it.value >= 0.5 }.maxByOrNull { it.value }?.key

    companion object {
        val EMPTY = TasteProfile(emptyMap(), emptyMap(), emptyMap(), null, 0.0, null, emptyMap(), 0, 0, 0)
    }
}

object Taste {

    /** Tema sırasına göre ağırlık: kitabın ilk teması en belirleyicisidir. */
    private val POSITION = doubleArrayOf(1.0, 0.8, 0.65, 0.5, 0.4, 0.3)

    fun statusWeight(u: UserBook): Double = when (u.statusEnum) {
        ReadingStatus.READ -> when (u.rating) {
            5 -> 2.0
            4 -> 1.5
            2 -> 0.2
            1 -> -0.8
            else -> 1.0
        }
        ReadingStatus.READING -> 1.2
        ReadingStatus.WANT -> 0.8
        ReadingStatus.DROPPED -> -1.0
        ReadingStatus.NOT_READ -> -0.1
        // Keşfet'te "ilgimi çekmedi": tek başına zayıf, çok sayıda olunca temayı belirgin biçimde geri iter.
        // V9.2: "yalnızca bu kitap" / öneri denetimi "alakasız" genellenmez (KARARLAR #86).
        ReadingStatus.NOT_INTERESTED -> if (ZevkGeriBildirimi.yalnizKitap(u.dropReason)) 0.0 else -0.5
        ReadingStatus.UNSURE, null -> 0.0
    }

    fun build(books: List<Book>, user: Map<String, UserBook>): TasteProfile {
        val themes = HashMap<String, Double>()
        val cats = HashMap<String, Double>()
        val authors = HashMap<String, Double>()
        val eras = HashMap<Era, Double>()
        val likedPages = ArrayList<Double>()
        var signals = 0
        var analyzed = 0
        var pending = 0
        var eraTotal = 0.0
        var tooLongFrom: Int? = null
        var prefersEasy = false
        for (book in books) {
            val u = user[book.id] ?: continue
            if (u.statusEnum == ReadingStatus.DROPPED) {
                // Bırakma nedeni metin olarak saklanır (dil fark etmeksizin tanınır).
                val reason = u.dropReason.orEmpty().lowercase()
                val pages = book.pages
                if (("uzun" in reason || "long" in reason) && pages != null) {
                    tooLongFrom = minOf(tooLongFrom ?: Int.MAX_VALUE, pages)
                }
                if ("zor" in reason || "hard" in reason) prefersEasy = true
            }
            val w = statusWeight(u)
            if (w == 0.0) continue
            val strong = abs(w) >= 0.5
            if (strong) signals++
            cats[book.category] = (cats[book.category] ?: 0.0) + w
            authors[book.author] = (authors[book.author] ?: 0.0) + w
            if (strong) {
                if (book.themes == null) pending++ else analyzed++
            }
            book.themeIds.forEachIndexed { i, t ->
                themes[t] = (themes[t] ?: 0.0) + w * POSITION[i.coerceAtMost(POSITION.lastIndex)]
            }
            if (w > 0) {
                Era.of(book.year)?.let { e -> eras[e] = (eras[e] ?: 0.0) + w; eraTotal += w }
                val pages = book.pages
                if (pages != null && pages > 30 && u.statusEnum == ReadingStatus.READ) {
                    repeat(if (w >= 1.5) 2 else 1) { likedPages += ln(pages.toDouble()) }
                }
            }
        }
        // Temaları -1…1 aralığına getir. Sevilenler en güçlü sevilen temaya göre ölçeklenir. Sevilmeyenler ayrı
        // ölçeklenir: tek bir bırakılan kitap, çok sayıda beğenilen kitabın yanında kaybolmasın.
        val maxPos = themes.values.filter { it > 0 }.maxOrNull() ?: 0.0
        val maxNeg = themes.values.filter { it < 0 }.maxOfOrNull { -it } ?: 0.0
        val negScale = maxOf(maxNeg, maxPos * 0.4, 1e-9)
        val normThemes = themes.mapValues { (_, v) -> if (v >= 0) (if (maxPos > 0) v / maxPos else 0.0) else v / negScale }

        var center: Double? = null
        var spread = 0.45
        var range: IntRange? = null
        if (likedPages.size >= 3) {
            val sorted = likedPages.sorted()
            center = sorted[sorted.size / 2]
            val mean = sorted.average()
            spread = sqrt(sorted.sumOf { (it - mean) * (it - mean) } / sorted.size).coerceIn(0.25, 0.8)
            val lo = exp(sorted[(sorted.size * 0.2).toInt()])
            val hi = exp(sorted[((sorted.size - 1) * 0.8).toInt()])
            range = roundPages(lo)..roundPages(hi)
        }
        return TasteProfile(
            themes = normThemes,
            categories = cats,
            authors = authors,
            pageCenter = center,
            pageSpread = spread,
            pageRange = range,
            era = if (eraTotal > 0) eras.mapValues { it.value / eraTotal } else emptyMap(),
            signalCount = signals,
            analyzedCount = analyzed,
            pendingCount = pending,
            tooLongFrom = tooLongFrom,
            prefersEasy = prefersEasy,
        )
    }

    private fun roundPages(p: Double): Int = ((p / 10).toInt() * 10).coerceAtLeast(10)

    /**
     * Kitabın temalarının profile uyumu (-1…1) ve uyumu en çok sağlayan beğenilen temalar.
     * Tema bilgisi yoksa 0.
     */
    fun themeMatch(book: Book, p: TasteProfile): Pair<Double, List<String>> {
        val ids = book.themeIds
        if (ids.isEmpty() || p.themes.isEmpty()) return 0.0 to emptyList()
        var sum = 0.0
        var norm = 0.0
        val contributors = ArrayList<Pair<String, Double>>()
        ids.forEachIndexed { i, t ->
            val pw = POSITION[i.coerceAtMost(POSITION.lastIndex)]
            val pref = p.themes[t] ?: 0.0
            sum += pw * pref
            norm += pw
            if (pref > 0.15) contributors += t to pw * pref
        }
        // Tek temalı kitaplar aşırı puan almasın: normu en az iki temalık kabul et.
        val score = sum / maxOf(norm, 1.8)
        return score to contributors.sortedByDescending { it.second }.map { it.first }.take(2)
    }

    /** Uzunluk uyumu (0…1); profil yoksa ya da sayfa bilinmiyorsa 0.5 (nötr). */
    fun lengthFit(book: Book, p: TasteProfile): Double {
        val c = p.pageCenter ?: return 0.5
        val pages = book.pages ?: return 0.5
        val d = (ln(pages.toDouble()) - c) / p.pageSpread
        return exp(-d * d / 2)
    }

    /**
     * Bırakma nedenlerinden düzeltme: "Çok uzun" denen kitaba yakın ya da daha uzun kitaplar geri itilir,
     * "Fazla zor" dendiyse giriş kolay kitaplar öne alınır.
     */
    fun dropAdjust(book: Book, p: TasteProfile): Double {
        var adj = 0.0
        val limit = p.tooLongFrom
        val pages = book.pages
        if (limit != null && pages != null && pages >= limit * 0.85) adj -= 0.9
        if (p.prefersEasy) adj += if (book.easyEntry) 0.5 else -0.2
        return adj
    }

    /** Dönem uyumu (-0.2…0.8); dönem bilinmiyorsa 0. */
    fun eraFit(book: Book, p: TasteProfile): Double {
        if (p.era.isEmpty()) return 0.0
        val e = Era.of(book.year) ?: return 0.0
        return (p.era[e] ?: 0.0) - 0.2
    }
}
