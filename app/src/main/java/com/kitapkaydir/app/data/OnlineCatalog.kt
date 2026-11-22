package com.kitapkaydir.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.ln

/**
 * Çevrim içi kitap verisi (Faz 4a): gömülü katalogda olmayan kitapları Open Library'den getirir.
 *
 * - Arama: kullanıcının yazdığı ad/yazar için.
 * - Keşfet: deste azaldığında kategoriye göre yeni ve popüler eserler.
 * Türkçe baskısı olan eserler tercih edilir; kapağı, adı ve yazarı olmayan sonuçlar alınmaz (kalite kapısı).
 */
object OnlineCatalog {

    private const val BASE = "https://openlibrary.org/search.json"
    private const val FIELDS =
        "key,title,author_name,subject,cover_i,first_publish_year,number_of_pages_median,isbn,language,edition_count," +
            "editions,editions.title,editions.language,editions.cover_i,editions.isbn"

    /** Kategoriye göre Open Library konu sorguları. */
    fun subjectQuery(category: Category): String = when (category) {
        Category.TURK -> "subject:\"turkish fiction\" OR subject:\"turkish literature\""
        Category.KLASIK -> "subject:classics OR subject:\"classic literature\""
        Category.COCUK -> "subject:\"juvenile fiction\" OR subject:\"children's fiction\""
        Category.ROMAN -> "subject:fiction"
        Category.BILIMKURGU -> "subject:\"science fiction\""
        Category.FANTASTIK -> "subject:fantasy"
        Category.POLISIYE -> "subject:\"detective and mystery stories\" OR subject:\"crime fiction\""
        Category.TARIH -> "subject:history"
        Category.FELSEFE -> "subject:philosophy"
        Category.BILIM -> "subject:\"popular science\" OR subject:science"
        Category.GELISIM -> "subject:\"self-help\" OR subject:\"personal development\""
    }

    private val KEYWORDS: Map<Category, List<String>> = mapOf(
        Category.TURK to listOf("turkish fiction", "turkish literature", "turkey -- fiction", "türk edebiyatı", "türk romanı"),
        Category.BILIMKURGU to listOf("science fiction", "dystopia", "space opera", "time travel", "bilim kurgu"),
        Category.FANTASTIK to listOf("fantasy", "fantastic fiction", "magic", "dragons", "wizards", "fantastik"),
        Category.POLISIYE to listOf("detective", "mystery", "crime fiction", "thriller", "suspense", "polisiye", "murder"),
        Category.COCUK to listOf("juvenile fiction", "juvenile literature", "children's", "picture books", "çocuk"),
        Category.FELSEFE to listOf("philosophy", "ethics", "stoic", "felsefe"),
        Category.BILIM to listOf("popular science", "popular works", "astronomy", "evolution", "physics", "biology", "neuroscience"),
        Category.GELISIM to listOf("self-help", "self-actualization", "personal development", "success", "habit", "kişisel gelişim"),
        Category.TARIH to listOf("history", "tarih"),
    )

    /**
     * Open Library konu etiketleri gürültülü olduğundan kategori sorgudan değil, eserin kendi etiketlerinden
     * belirlenir; gömülü kataloğun kuralları da uygulanır (1950 öncesi yabancı eser → Klasik).
     */
    private val NONFICTION = setOf(Category.TARIH, Category.FELSEFE, Category.BILIM, Category.GELISIM)

    /** Etiketlerden biri kurmaca diyorsa (Ulysses, Büyük Umutlar) eser kurgu dışı kategoriye konmaz. */
    fun isFiction(subjects: List<String>): Boolean =
        subjects.any { s -> val l = s.lowercase(); "fiction" in l || "novel" in l || "roman" == l || "romanlar" in l }

    fun classify(subjects: List<String>, year: Int?, fallback: Category): Category {
        val lower = subjects.map { it.lowercase() }
        val fictionWork = isFiction(subjects)
        val scores = KEYWORDS.mapValues { (cat, keys) ->
            if (fictionWork && cat in NONFICTION) 0 else lower.count { subj -> keys.any { it in subj } }
        }.filterValues { it > 0 }
            // Çocuk kitabı için tek bir "juvenile" etiketi yetmez (Shakespeare'in uyarlamaları, Le Guin):
            // en az iki etiket ya da çocuk rafının kendi sorgusu gerekir.
            .let { m -> if ((m[Category.COCUK] ?: 0) == 1 && fallback != Category.COCUK) m - Category.COCUK else m }
        val top = scores.maxOfOrNull { it.value }
        // Etiketlerde kanıt yoksa sorgunun kategorisi körü körüne verilmez (eskiden "fantastik" sorgusundan gelen her
        // eser fantastik sayılıyordu: Kent ve Köpekler, Kadere İsyan). Yalnızca genel raflar varsayılan olabilir.
        val safeFallback = when {
            fictionWork && fallback in NONFICTION -> Category.ROMAN
            fallback in setOf(Category.ROMAN, Category.TURK, Category.KLASIK, Category.COCUK) -> fallback
            else -> Category.ROMAN
        }
        val best = when {
            top == null -> safeFallback
            scores[fallback] != null && scores[fallback] == top -> fallback
            else -> scores.filterValues { it == top }.keys.minByOrNull { it.ordinal } ?: fallback
        }
        if (best == Category.TURK) return best
        val fiction = best !in NONFICTION
        return if (fiction && year != null && year < 1950 && best != Category.COCUK) Category.KLASIK else best
    }

    private val ENGLISH_WORDS = Regex("(?i)(^|\\s)(the|of|and|for|please|with|your|my|is|are)(\\s|$|[!?.,])")
    private val TURKISH_LETTERS = Regex("[çğıöşüÇĞİÖŞÜ]")

    /** Türkçe harf içermeyen ve İngilizce bağlaç/edat içeren ad (ör. "Do It for Me, Please!"). */
    fun looksEnglish(title: String): Boolean = !TURKISH_LETTERS.containsMatchIn(title) && ENGLISH_WORDS.containsMatchIn(title)

    /** Kullanıcı araması; Türkçe baskılar önce gelir. */
    suspend fun search(query: String, fallbackCategory: Category = Category.ROMAN): List<Book> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        val turkish = fetch("$q language:tur", sort = null, page = 1, limit = 15)
        val any = fetch(q, sort = null, page = 1, limit = 15)
        return (turkish + any).distinctBy { it.optString("key") }
            .mapNotNull { toBook(it, fallbackCategory, requireCover = false) }
    }

    /** Kategori için yıl süzgeci: klasikler 1950 öncesi, diğerleri sonrası (Türk edebiyatı serbest). */
    fun yearFilter(category: Category): String = when (category) {
        Category.KLASIK -> " first_publish_year:[* TO 1949]"
        Category.TURK -> ""
        else -> " first_publish_year:[1950 TO 2100]"
    }

    /** Keşfet için kategoriye göre yeni eserler (Türkçe baskısı olanlar, baskı sayısına göre). */
    suspend fun discover(category: Category, page: Int): List<Book> =
        discoverQuery("(${subjectQuery(category)})${yearFilter(category)}", category, page)

    /**
     * Okur profilinden üretilen sorguyla keşif (tema, yazar ya da kategori). Yalnızca Türkçe baskısı olan,
     * kapaklı eserler alınır; kategori eserin kendi etiketlerinden belirlenir.
     */
    suspend fun discoverQuery(query: String, fallback: Category, page: Int): List<Book> =
        fetch("$query language:tur", sort = "editions", page = page, limit = 40)
            .mapNotNull { toBook(it, fallback, requireCover = true) }

    /** Okur profili analizi: eserin Open Library konu etiketlerinden çıkarılan temalar ve eksik bilgiler. */
    data class Analysis(val themes: List<String>, val pages: Int?, val coverId: Long?)

    /**
     * Katalogdaki ya da kullanıcının eklediği bir eseri Open Library'de bulur ve temalarını çıkarır.
     * Eser bulunamazsa boş tema listesi döner (bir daha sorulmaz); bağlantı hatasında istisna fırlatır.
     */
    suspend fun analyze(book: Book): Analysis = withContext(Dispatchers.IO) {
        val author = book.author.substringBefore(",").trim()
        val surname = normalize(author.substringAfterLast(' '))
        val fields = "&fields=" + URLEncoder.encode("key,title,author_name,subject,number_of_pages_median,cover_i,edition_count", "UTF-8") + "&limit=8"
        // Sırayla denenir: 1) Wikidata kimliği (katalog eserleri), 2) ad + yazar alanları, 3) serbest arama
        // (Türkçe baskı adları da aranır: "Kürk Mantolu Madonna" eserin İngilizce adıyla kayıtlı olabilir).
        val attempts = buildList {
            if (book.id.matches(Regex("Q\\d+"))) add("q=" + URLEncoder.encode("id_wikidata:${book.id}", "UTF-8"))
            add("title=" + URLEncoder.encode(book.title, "UTF-8") + "&author=" + URLEncoder.encode(author, "UTF-8"))
            add("q=" + URLEncoder.encode("${book.title} $author", "UTF-8"))
        }
        var reached = false
        var doc: JSONObject? = null
        for (a in attempts) {
            val docs = get("$BASE?$a$fields")?.let { parseDocs(it) } ?: continue
            reached = true
            doc = docs
                .filter { d -> d.optJSONArray("author_name").strings().any { surname.isNotEmpty() && surname in normalize(it) } }
                .filter { (it.optJSONArray("subject")?.length() ?: 0) > 0 }
                .maxByOrNull { (it.optJSONArray("subject")?.length() ?: 0) + it.optInt("edition_count") / 10 }
            if (doc != null) break
            delay(1_100)
        }
        if (!reached) throw java.io.IOException("Open Library yanıt vermedi")
        if (doc == null) return@withContext Analysis(emptyList(), null, null)
        Analysis(
            themes = com.kitapkaydir.app.domain.Themes.forSubjects(doc.optJSONArray("subject").strings()),
            pages = if (doc.has("number_of_pages_median")) doc.optInt("number_of_pages_median") else null,
            coverId = if (doc.has("cover_i")) doc.optLong("cover_i") else null,
        )
    }

    /**
     * Open Library baskı adlarındaki gürültüyü temizler: yayınevi ekleri ("Tom Amcanin Kulubesi-Bilgi Y."),
     * tümü büyük harfle yazılmış adlar ("KATALONYAIYA SELAM").
     */
    fun cleanTitle(raw: String): String {
        var t = raw.trim().replace(Regex("\\s*-\\s*[\\p{L}.]+\\s+Y(ay(ınları)?)?\\.?$"), "").trim()
        val letters = t.filter { it.isLetter() }
        if (letters.length >= 4 && letters.all { it.isUpperCase() }) {
            val tr = java.util.Locale.forLanguageTag("tr")
            t = t.lowercase(tr).split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.titlecase(tr) } }
        }
        return t
    }

    private fun normalize(s: String): String =
        java.text.Normalizer.normalize(s.lowercase().replace('ı', 'i'), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")

    private suspend fun fetch(q: String, sort: String?, page: Int, limit: Int): List<JSONObject> =
        withContext(Dispatchers.IO) {
            val url = buildString {
                append(BASE).append("?q=").append(URLEncoder.encode(q, "UTF-8"))
                append("&fields=").append(URLEncoder.encode(FIELDS, "UTF-8"))
                append("&limit=").append(limit).append("&page=").append(page)
                append("&lang=tr")
                if (sort != null) append("&sort=").append(sort)
            }
            get(url)?.let { parseDocs(it) } ?: emptyList()
        }

    private fun get(url: String): String? {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 20_000
            setRequestProperty("User-Agent", "KitapKaydir/1.0 (Android; https://github.com/iwillcodesomething/kitapkaydir)")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            if (conn.responseCode != 200) null else conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    fun parseDocs(body: String): List<JSONObject> {
        val docs = JSONObject(body).optJSONArray("docs") ?: return emptyList()
        return (0 until docs.length()).map { docs.getJSONObject(it) }
    }

    /** Open Library sonucunu uygulamanın eser modeline çevirir; kalite kapısından geçmeyen null döner. */
    fun toBook(doc: JSONObject, category: Category, requireCover: Boolean): Book? {
        val key = doc.optString("key").takeIf { it.startsWith("/works/") } ?: return null
        val authors = doc.optJSONArray("author_name").strings()
        if (authors.isEmpty()) return null

        // Sorguyla eşleşen baskı (varsa) — Türkçe baskının adını ve kapağını tercih ederiz.
        val edition = doc.optJSONObject("editions")?.optJSONArray("docs")?.optJSONObject(0)
        val editionTurkish = edition?.optJSONArray("language").strings().contains("tur")
        // Keşifte yalnızca Türkçe baskısı eşleşen eserler alınır (eskiden "The Giant Turnip" gibi İngilizce adlar geliyordu).
        if (requireCover && !editionTurkish) return null
        val title = (if (editionTurkish) edition?.optString("title") else null)?.takeIf { it.isNotBlank() }
            ?: doc.optString("title").takeIf { it.isNotBlank() }
            ?: return null
        val coverId = (if (editionTurkish && edition != null && edition.has("cover_i")) edition.optLong("cover_i") else null)
            ?: if (doc.has("cover_i")) doc.optLong("cover_i") else null
        if (requireCover && coverId == null) return null
        if (requireCover && looksEnglish(title)) return null

        val isbns = (edition?.optJSONArray("isbn").strings() + doc.optJSONArray("isbn").strings())
            .map { it.filter { c -> c.isDigit() || c == 'X' } }
            .filter { it.length == 10 || it.length == 13 }
            .sortedBy { !(it.startsWith("978605") || it.startsWith("978975") || it.startsWith("978625")) }
            .distinct()
            .take(5)
        val year = if (doc.has("first_publish_year")) doc.optInt("first_publish_year") else null
        val subjects = doc.optJSONArray("subject").strings()
        val finalCategory = classify(subjects, year, category)
        val editions = doc.optInt("edition_count", 0)
        val pages = if (doc.has("number_of_pages_median")) doc.optInt("number_of_pages_median") else null

        return Book(
            id = "ol-" + key.removePrefix("/works/"),
            title = cleanTitle(title),
            author = authors.take(2).joinToString(", "),
            year = year,
            category = finalCategory.id,
            pages = pages,
            description = null,
            coverId = coverId,
            series = null,
            seriesIndex = null,
            easyEntry = pages != null && pages <= 220 && finalCategory != Category.FELSEFE && finalCategory != Category.BILIM,
            isSample = false,
            // Baskı sayısını katalogdaki popülerlik ölçeğine (Vikipedi dil sayısı) yaklaşık taşırız.
            popularity = (ln(1.0 + editions) * 8).toInt(),
            isbns = isbns.takeIf { it.isNotEmpty() }?.joinToString(","),
            source = SOURCE_ONLINE,
            themes = com.kitapkaydir.app.domain.Themes.forSubjects(subjects).joinToString("|"),
        )
    }

    private fun JSONArray?.strings(): List<String> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotBlank() } }
}
