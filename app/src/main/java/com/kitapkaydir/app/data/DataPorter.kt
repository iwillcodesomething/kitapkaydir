package com.kitapkaydir.app.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Kullanıcı verisinin JSON/CSV dışa ve içe aktarımı (Yönerge v2, 5.F).
 * Katalog verisi aktarılmaz; yalnızca kullanıcının durumları, oturumları ve kendi eklediği kitaplar.
 */
object DataPorter {

    const val FORMAT = "kitapkaydir-yedek"
    /** 2 = V6: raflar, alıntılar ve okuma tarihleri de yedeğe girer. Sürüm 1 yedekleri okunmaya devam eder. */
    const val FORMAT_VERSION = 2

    /** V6 kişisel kütüphane verisi. */
    data class LibraryData(
        val shelves: List<Shelf> = emptyList(),
        val shelfBooks: List<ShelfBook> = emptyList(),
        val quotes: List<Quote> = emptyList(),
        val periods: List<ReadingPeriod> = emptyList(),
    )

    fun exportJson(
        books: List<Book>,
        userBooks: List<UserBook>,
        sessions: List<ReadingSession>,
        exportedAt: Long = System.currentTimeMillis(),
        library: LibraryData = LibraryData(),
        /** V9.2: öneri denetimi turları (isteğe bağlı alan; eski sürümler yok sayar, biçim sürümü değişmez). */
        denetimler: List<OneriDenetimi.Tur> = emptyList(),
    ): String {
        val byId = books.associateBy { it.id }
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("formatVersion", FORMAT_VERSION)
        root.put("exportedAt", exportedAt)
        root.put(
            "userBooks",
            JSONArray().apply {
                // Kullanıcının eklediği kitaplar + durum verdiği çevrim içi eserler (katalogda olmadıkları için).
                val withStatus = userBooks.map { it.bookId }.toHashSet()
                books.filter { it.source == SOURCE_USER || (it.source == SOURCE_ONLINE && it.id in withStatus) }.forEach { b ->
                    put(
                        JSONObject().apply {
                            put("id", b.id)
                            put("title", b.title)
                            put("author", b.author)
                            put("year", b.year ?: JSONObject.NULL)
                            put("category", b.category)
                            put("pages", b.pages ?: JSONObject.NULL)
                            put("coverId", b.coverId ?: JSONObject.NULL)
                            put("isbns", b.isbns ?: JSONObject.NULL)
                            put("source", b.source)
                        },
                    )
                }
            },
        )
        root.put(
            "statuses",
            JSONArray().apply {
                userBooks.forEach { u ->
                    val b = byId[u.bookId]
                    put(
                        JSONObject().apply {
                            put("bookId", u.bookId)
                            put("title", b?.title ?: JSONObject.NULL)
                            put("author", b?.author ?: JSONObject.NULL)
                            put("status", u.status)
                            put("rating", u.rating ?: JSONObject.NULL)
                            put("note", u.note ?: JSONObject.NULL)
                            put("currentPage", u.currentPage ?: JSONObject.NULL)
                            put("dropReason", u.dropReason ?: JSONObject.NULL)
                            put("updatedAt", u.updatedAt)
                        },
                    )
                }
            },
        )
        root.put(
            "sessions",
            JSONArray().apply {
                sessions.forEach { s ->
                    put(
                        JSONObject().apply {
                            put("bookId", s.bookId ?: JSONObject.NULL)
                            put("startedAt", s.startedAt)
                            put("endedAt", s.endedAt)
                            put("minutes", s.minutes)
                            put("pagesRead", s.pagesRead)
                            put("endPage", s.endPage ?: JSONObject.NULL)
                            put("note", s.note ?: JSONObject.NULL)
                            put("mood", s.mood ?: JSONObject.NULL)
                        },
                    )
                }
            },
        )
        root.put(
            "shelves",
            JSONArray().apply {
                library.shelves.forEach { sh ->
                    put(JSONObject().apply { put("id", sh.id); put("name", sh.name); put("createdAt", sh.createdAt) })
                }
            },
        )
        root.put(
            "shelfBooks",
            JSONArray().apply {
                library.shelfBooks.forEach { sb ->
                    put(JSONObject().apply { put("shelfId", sb.shelfId); put("bookId", sb.bookId); put("addedAt", sb.addedAt) })
                }
            },
        )
        root.put(
            "quotes",
            JSONArray().apply {
                library.quotes.forEach { q ->
                    put(
                        JSONObject().apply {
                            put("bookId", q.bookId)
                            put("text", q.text)
                            put("page", q.page ?: JSONObject.NULL)
                            put("createdAt", q.createdAt)
                        },
                    )
                }
            },
        )
        root.put(
            "readingPeriods",
            JSONArray().apply {
                library.periods.forEach { p ->
                    put(
                        JSONObject().apply {
                            put("bookId", p.bookId)
                            put("startedAt", p.startedAt ?: JSONObject.NULL)
                            put("finishedAt", p.finishedAt ?: JSONObject.NULL)
                        },
                    )
                }
            },
        )
        if (denetimler.isNotEmpty()) root.put("oneriDenetimi", OneriDenetimi.toJson(denetimler))
        return root.toString(2)
    }

    fun exportCsv(books: List<Book>, userBooks: List<UserBook>): String {
        val byId = books.associateBy { it.id }
        val sb = StringBuilder("Kitap,Yazar,Durum,Puan,Sayfa,Not\n")
        userBooks.sortedBy { byId[it.bookId]?.title }.forEach { u ->
            val b = byId[u.bookId] ?: return@forEach
            val status = ReadingStatus.from(u.status)?.label ?: u.status
            val cells = listOf(
                b.title, b.author, status,
                u.rating?.toString().orEmpty(), u.currentPage?.toString().orEmpty(), u.note.orEmpty(),
            )
            sb.append(cells.joinToString(",") { csv(it) }).append('\n')
        }
        return sb.toString()
    }

    /** Dosyaya yazılacak CSV: UTF-8 BOM ile başlar, Excel Türkçe karakterleri doğru açar (V5). */
    fun exportCsvFile(books: List<Book>, userBooks: List<UserBook>): String = "\uFEFF" + exportCsv(books, userBooks)

    private fun csv(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' }) "\"" + value.replace("\"", "\"\"") + "\"" else value

    data class Imported(
        val books: List<Book>,
        val statuses: List<UserBook>,
        val sessions: List<ReadingSession>,
        val shelves: List<Shelf> = emptyList(),
        val shelfBooks: List<ShelfBook> = emptyList(),
        val quotes: List<Quote> = emptyList(),
        val periods: List<ReadingPeriod> = emptyList(),
        val denetimler: List<OneriDenetimi.Tur> = emptyList(),
    )

    private fun JSONObject.str(k: String): String? = if (!has(k) || isNull(k)) null else getString(k)
    private fun JSONObject.int(k: String): Int? = if (!has(k) || isNull(k)) null else getInt(k)
    private fun JSONObject.long(k: String): Long? = if (!has(k) || isNull(k)) null else getLong(k)

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }

    /** Geçersiz dosyada IllegalArgumentException fırlatır. */
    fun parseJson(text: String): Imported {
        val root = try {
            JSONObject(text)
        } catch (e: org.json.JSONException) {
            throw IllegalArgumentException("Dosya okunamadı")
        }
        require(root.optString("format") == FORMAT) { "Bu bir KitapKaydır yedeği değil" }
        // V5: daha yeni bir sürümün yedeği sessizce yarım yüklenmez.
        require(root.optInt("formatVersion", 1) <= FORMAT_VERSION) {
            "Bu yedek uygulamanın daha yeni bir sürümüyle alınmış; önce uygulamayı güncelle."
        }

        val books = root.optJSONArray("userBooks").objects().map { o ->
            Book(
                id = o.getString("id"),
                title = o.getString("title"),
                author = o.getString("author"),
                year = o.int("year"),
                category = o.getString("category"),
                pages = o.int("pages"),
                description = null,
                coverId = o.long("coverId"),
                series = null,
                seriesIndex = null,
                easyEntry = false,
                isSample = false,
                popularity = 0,
                isbns = o.str("isbns"),
                source = if (o.str("source") == SOURCE_ONLINE) SOURCE_ONLINE else SOURCE_USER,
            )
        }
        val statuses = root.optJSONArray("statuses").objects().mapNotNull { o ->
            val status = o.getString("status")
            if (ReadingStatus.from(status) == null) {
                null
            } else {
                UserBook(
                    bookId = o.getString("bookId"),
                    status = status,
                    rating = o.int("rating"),
                    note = o.str("note"),
                    currentPage = o.int("currentPage"),
                    dropReason = o.str("dropReason"),
                    updatedAt = o.getLong("updatedAt"),
                )
            }
        }
        val sessions = root.optJSONArray("sessions").objects().map { o ->
            ReadingSession(
                bookId = o.str("bookId"),
                startedAt = o.getLong("startedAt"),
                endedAt = o.getLong("endedAt"),
                minutes = o.getInt("minutes"),
                pagesRead = o.getInt("pagesRead"),
                endPage = o.int("endPage"),
                note = o.str("note"),
                mood = o.int("mood"),
            )
        }
        // V6 (formatVersion 2): sürüm 1 yedeklerinde bu alanlar yoktur, boş liste olarak okunur.
        val shelves = root.optJSONArray("shelves").objects().map { o ->
            Shelf(id = o.getLong("id"), name = o.getString("name").trim().take(40), createdAt = o.optLong("createdAt", 0L))
        }.filter { it.name.isNotEmpty() }
        val shelfBooks = root.optJSONArray("shelfBooks").objects().map { o ->
            ShelfBook(shelfId = o.getLong("shelfId"), bookId = o.getString("bookId"), addedAt = o.optLong("addedAt", 0L))
        }
        val quotes = root.optJSONArray("quotes").objects().map { o ->
            Quote(bookId = o.getString("bookId"), text = o.getString("text"), page = o.int("page"), createdAt = o.optLong("createdAt", 0L))
        }.filter { it.text.isNotBlank() }
        val periods = root.optJSONArray("readingPeriods").objects().map { o ->
            ReadingPeriod(bookId = o.getString("bookId"), startedAt = o.long("startedAt"), finishedAt = o.long("finishedAt"))
        }
        val denetimler = OneriDenetimi.fromJson(root.optJSONArray("oneriDenetimi"))
        return Imported(books, statuses, sessions, shelves, shelfBooks, quotes, periods, denetimler)
    }
}
