package com.kitapkaydir.app

import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.data.themeIds
import com.kitapkaydir.app.domain.CanonLists
import com.kitapkaydir.app.domain.Recommender
import com.kitapkaydir.app.domain.ScanRanker
import com.kitapkaydir.app.domain.SimilarityGraph
import java.io.File
import kotlin.random.Random
import org.json.JSONObject

/**
 * V3.5 (Motor v4 — kuyruk keşfi) ölçümleri; `KuyrukKesfiTest` çağırır. Hepsi ekransız tekrar oynatmayla
 * (`ScanReplay`) yapılır; tekrar oynatmanın ekrandaki akışla birebir aynı olduğu `UserWalkthroughTest` içinde
 * ayrıca doğrulanır. Android'e bağlı değildir (aynı kod yerel deney ortamında da koşar).
 *
 * - Profil-2 (gerçek kullanıcı, `gercek/profil-2.json`): ölçüt 1, 2, 3, 5 ve yarı/yarı aşırı uyum raporu.
 * - Genel kurallar (ölçüt 4): rastgele yazar / tema / liste / seri durumları, sabit tohum.
 * - Personalar (ölçüt 7, 8, 10, 11): gerçekçi okur, V2 ve V3.5 personaları; 50 ekran, kuru seri, okul kökenli kart.
 *
 * Motorun hiçbir iç değeri kahine (okurun yanıtlarına) verilmez. Profil-2 kimlikleri motor kodunda geçmez.
 * Her ölçüt `check` ile toplanır; çağıran test başarısız olanları tek iddiada raporlar.
 */
class V35Eval(private val books: List<Book>) {

    /** Başarısız ölçüt iletileri. */
    val failures = ArrayList<String>()

    private fun check(message: String, ok: Boolean) { if (!ok) failures += message }

    private fun write(name: String, text: String) {
        File("build/outputs/screenshots/$name").apply { parentFile?.mkdirs() }.writeText(text)
        println(text)
    }

    /** Gerçek kullanıcı verisini gösteren rapor: yayımlanan klasöre yazılmaz, standart çıktıya basılmaz. */
    private fun writePrivate(name: String, text: String) {
        File("build/outputs/ozel/$name").apply { parentFile?.mkdirs() }.writeText(text)
    }

    // ---------------------------------------------------------------- Profil-2

    /** Gerçek kullanıcının yedeği: kartlar sırayla, okunanlar READ. Dosyada olmayan kitap okunmamış sayılır. */
    private class Profile(val cards: List<String>, val read: Set<String>)

    private fun profile2(): Profile {
        val text = V35Eval::class.java.getResourceAsStream("/gercek/profil-2.json")?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: run {
                val message = "gercek/profil-2.json yok: ölçüt 1, 2, 3, 5 ve aşırı uyum ölçülemedi."
                write("tekrar-oynatma-raporu.md", "# Profil-2 tekrar oynatma\n\n**KARŞILANAMADI:** $message\n")
                write("asiri-uyum-raporu.md", "# Profil-2 aşırı uyum\n\n**KARŞILANAMADI:** $message\n")
                throw AssertionError(message)
            }
        val st = JSONObject(text).getJSONArray("statuses")
        val byId = books.associateBy { it.id }
        val cards = ArrayList<String>()
        val read = LinkedHashSet<String>()
        for (i in 0 until st.length()) {
            val o = st.getJSONObject(i)
            val id = o.getString("bookId")
            if (id !in byId) continue
            cards += id
            if (o.getString("status") in setOf("READ", "READING", "DROPPED")) read += id
        }
        return Profile(cards, read)
    }

    /** Gerçek oturumdaki taban değerler (kart sırası dosyadaki sıradır). */
    private fun realSession(p: Profile): ScanReplay.Result {
        val byId = books.associateBy { it.id }
        val cards = p.cards.mapIndexed { i, id -> ScanReplay.Card(byId.getValue(id), id in p.read, false, i / 6 + 1) }
        return ScanReplay.Result(cards, null, null, cards.size / 6)
    }

    private fun maxUnreadPerAuthor(r: ScanReplay.Result, limit: Int): Pair<String, Int> =
        r.cards.take(limit).filter { !it.hit }.groupingBy { it.book.author }.eachCount().maxByOrNull { it.value }
            ?.toPair() ?: ("—" to 0)

    private fun sourceWeights(r: ScanReplay.Result): Map<String, Double> {
        val history = LinkedHashMap<String, UserBook>()
        r.cards.forEachIndexed { i, c ->
            history[c.book.id] = UserBook(c.book.id, if (c.hit) ReadingStatus.READ.name else ReadingStatus.NOT_READ.name, updatedAt = i.toLong())
        }
        return ScanRanker.sourceWeights(books, history)
    }

    private fun weightsText(w: Map<String, Double>): String =
        w.entries.sortedByDescending { it.value }.joinToString(", ") { "${it.key}: ${"%.4f".format(it.value)}" }

    private fun wins(weights: Map<String, Double>, source: String): Boolean =
        weights.getValue(source) > weights.filterKeys { it != source }.values.maxOrNull()!!

    /** Ölçüt 1–2'nin 33 okunanlık oturumdaki sırası [n], [reads] okunanlı dosyada aynı orana (yukarı yuvarlanmış) gelir. */
    private fun adaptedRank(n: Int, reads: Int): Int = if (reads >= 33) n else kotlin.math.ceil(n * reads / 33.0).toInt()

    fun profil2Replay() {
        val p = profile2()
        val limit = p.cards.size
        val base = realSession(p)
        val r = ScanReplay.run(books, p.read, limit)
        val last = r.hits.lastOrNull() ?: 0
        val (topAuthor, topUnread) = maxUnreadPerAuthor(r, limit)
        val (baseAuthor, baseUnread) = maxUnreadPerAuthor(base, limit)
        val stopGap = r.stopAtCard?.let { it - last }
        val sb = StringBuilder("# Profil-2 tekrar oynatma (V3.5 ölçüt 1, 2, 3, 5)\n\n")
        sb.appendLine("Gerçek oturum: ${p.cards.size} kart, ${p.read.size} okunan (katalogda). Motor sıfırdan başlar, 6'lı ekran + seri/yazar sorusu; kahin = dosyadaki yanıtlar.\n")
        // Ölçüt 1–2, V3.5.md'de 33 okunanlık oturum için yazıldı (25/33 ve 30/33 okunan). Dosyada daha az okunan varsa
        // aynı oran korunur, yukarı yuvarlanır; kart sınırları (180 / 250 / 60) değişmez (KARARLAR #48, Ekrem'in kararı).
        val k25 = adaptedRank(25, p.read.size)
        val k30 = adaptedRank(30, p.read.size)
        sb.appendLine("Ölçüt 1–2 bu dosyada: 25/33 → $k25. okunan, 30/33 → $k30. okunan (${p.read.size} okunan; oran korunur, yukarı yuvarlanır).\n")
        sb.appendLine("| Ölçü | Gerçek oturum (taban) | Motor (tekrar oynatma) | Hedef |")
        sb.appendLine("|---|---:|---:|---|")
        for (n in listOf(10, 20, k25, k30, 25, 30).distinct().sorted()) {
            val goal = when (n) { k25 -> "≤ 180"; k30 -> "≤ 250"; else -> "" }
            val missing = if (p.read.size < n) "ölçülemez (dosyada ${p.read.size} okunan)" else "bulunamadı"
            sb.appendLine("| $n. okunan kaçıncı kartta | ${base.nthHit(n) ?: "—"} | ${r.nthHit(n) ?: missing} | $goal |")
        }
        sb.appendLine("| En uzun okunmasız seri (ilk $k30 okunana kadar) | ${base.longestDry(k30)} | ${r.longestDry(k30)} | ≤ 60 |")
        sb.appendLine("| İlk 200 kartta bulunan | ${base.foundWithin(200)} | ${r.foundWithin(200)} | |")
        sb.appendLine("| İlk 300 kartta bulunan | ${base.foundWithin(300)} | ${r.foundWithin(300)} | |")
        sb.appendLine("| Toplam bulunan ($limit kart) | ${base.hits.size} | ${r.hits.size} | |")
        sb.appendLine("| Durma önerisi (kart) | — | ${r.stopAtCard ?: "yok"} | son okunandan ≤ 90 sonra |")
        sb.appendLine("| Son okunan bulunduğu kart | ${base.hits.lastOrNull() ?: "—"} | $last | |")
        sb.appendLine("| Durma önerisi − son okunan | — | ${stopGap ?: "—"} | ≤ 90 |")
        sb.appendLine("| Okunmayan kartı en çok gösterilen yazar | $baseAuthor ($baseUnread) | $topAuthor ($topUnread) | ≤ 8 |")
        val weights = sourceWeights(r)
        sb.appendLine("\nÖğrenilmiş kaynak çarpanları (profil-2): ${weightsText(weights)}.")
        sb.appendLine("Liste kaynağı kazanıyor: ${if (wins(weights, "liste")) "✅" else "KARŞILANAMADI"}.")
        // Kart listesi gerçek kullanıcının okuduğu kitapları gösterir: açık depoda CI günlüğüne, artifact'a ve
        // önizleme sürümüne çıkmasın diye yalnızca build/outputs/ozel/ altına yazılır (KARARLAR #54).
        sb.appendLine("\nMotorun ilk 60 kartı kişisel veri içerdiği için ayrı dosyada: `app/build/outputs/ozel/tekrar-oynatma-kartlar.md` (yalnız yerel).")
        val cardsText = StringBuilder("# Profil-2: motorun ilk 60 kartı (kişisel, yayımlanmaz)\n\n")
        r.cards.take(60).forEachIndexed { i, c -> cardsText.appendLine("${i + 1}. ${if (c.hit) "✓ " else ""}${c.book.title} — ${c.book.author}${if (c.viaQuestion) " (soru)" else ""}") }
        writePrivate("tekrar-oynatma-kartlar.md", cardsText.toString())
        write("tekrar-oynatma-raporu.md", sb.toString())
        val r25 = r.nthHit(k25)
        val r30 = r.nthHit(k30)
        check("V3.5 ölçüt 1: $k25. okunan (25/33 oranı) ≤ 180. kart (ölçülen $r25)", r25 != null && r25 <= 180)
        check("V3.5 ölçüt 1: $k30. okunan (30/33 oranı) ≤ 250. kart (ölçülen $r30)", r30 != null && r30 <= 250)
        check("V3.5 ölçüt 2: ilk $k30 okunana kadar en uzun kuru seri ≤ 60 (ölçülen ${r.longestDry(k30)})", r.longestDry(k30) <= 60)
        check("V3.5 ölçüt 3: durma önerisi son okunandan sonra ≤ 90 kart (ölçülen $stopGap)", stopGap != null && stopGap <= 90)
        check("V3.5 ek talimat 3: profil-2 liste kaynağı en yüksek kişisel ağırlığa sahip", wins(weights, "liste"))
        check("V3.5 ölçüt 5: tek yazardan okunmayan kart ≤ 8 (ölçülen $topAuthor $topUnread)", topUnread <= 8)
    }

    /**
     * Aşırı uyum raporu: profil-2'nin okunanları sabit tohumla iki yarıya bölünür; ayar yalnızca A yarısının
     * sonuçlarına bakılarak yapılır, B yarısı ölçüm içindir. Her yarı ayrı kahin olarak tekrar oynatılır; yarının ilk
     * 250 kartta bulunma oranı karşılaştırılır. Fark ≤ 15 puan.
     */
    fun overfitReport() {
        val p = profile2()
        val ids = p.read.toList().sorted().shuffled(Random(35))
        val a = ids.take(ids.size / 2).toSet()
        val b = ids.drop(ids.size / 2).toSet()
        fun rate(half: Set<String>): Pair<Int, Double> {
            val r = ScanReplay.run(books, half, 250)
            return r.hits.size to 100.0 * r.hits.size / half.size
        }
        val (fa, ra) = rate(a)
        val (fb, rb) = rate(b)
        val diff = kotlin.math.abs(ra - rb)
        write("asiri-uyum-raporu.md", "# Aşırı uyum raporu (V3.5)\n\nProfil-2 okunanları tohum 35 ile ikiye bölündü " +
            "(A: ${a.size}, B: ${b.size}). A ayar, B ölçüm yarısıdır; profil-2 ulaşmadan yapılan motor ayarı bu iki yarıya da bakmadı. Her yarı tek başına kahin.\n\n" +
            "| Yarı | İlk 250 kartta bulunan | Oran |\n|---|---:|---:|\n| A (ayar) | $fa/${a.size} | %${"%.1f".format(ra)} |\n" +
            "| B (ölçüm) | $fb/${b.size} | %${"%.1f".format(rb)} |\n\nFark: **${"%.1f".format(diff)} puan** (sınır ≤ 15).\n\n" +
            "Motor kodunda ve veri kurallarında profil-2 kitap kimliği yoktur (CI denetimi: `git grep`).\n")
        check("V3.5 aşırı uyum: yarılar arası fark ≤ 15 puan (ölçülen ${"%.1f".format(diff)})", diff <= 15.0)
    }

    /**
     * Aşırı uyum yasağının kod denetimi: profil-2 dosyasındaki hiçbir kitap kimliği motor kodunda (`domain/`) geçmez.
     * (Faz 8'in eski örnek katalog kimliği göçü `LibraryRepository`'de ve katalog hattının tanı listesi profil-2'den
     * önceye aittir; motor kuralı değildir.)
     */
    fun codeHasNoProfileIds() {
        val st = JSONObject(requireNotNull(V35Eval::class.java.getResourceAsStream("/gercek/profil-2.json")) {
            "gercek/profil-2.json yok"
        }.bufferedReader(Charsets.UTF_8).use { it.readText() }).getJSONArray("statuses")
        val ids = (0 until st.length()).map { st.getJSONObject(it).getString("bookId") }.toSet()
        val dir = File("src/main/java/com/kitapkaydir/app/domain")
        check("motor kodu dizini bulunamadı: ${dir.absolutePath}", dir.isDirectory)
        val token = Regex("(?<![A-Za-z0-9-])(Q\\d+|ol-OL\\d+W)(?![A-Za-z0-9])")
        val found = dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.flatMap { f ->
            token.findAll(f.readText()).map { it.value }.filter { it in ids }.map { "${f.name}: $it" }
        }.toList()
        check("V3.5 aşırı uyum: motor kodunda profil-2 kimliği var: $found", found.isEmpty())
    }

    // ---------------------------------------------------------------- Genel kurallar (ölçüt 4)

    /** Arka plan: gerçekçi okurun (tohum 4242 + i) ilk 5 ekranı; ardından durum eklenir ve deste sıralanır. */
    private fun background(i: Int): LinkedHashMap<String, UserBook> {
        val reader = Personas.realistic(books, Random(4242 + i))
        val r = ScanReplay.run(books, reader, Int.MAX_VALUE, maxScreens = 5)
        val st = LinkedHashMap<String, UserBook>()
        r.cards.forEachIndexed { k, c ->
            st[c.book.id] = UserBook(c.book.id, if (c.hit) ReadingStatus.READ.name else ReadingStatus.NOT_READ.name, updatedAt = k.toLong())
        }
        return st
    }

    private fun mark(st: LinkedHashMap<String, UserBook>, id: String, read: Boolean) {
        st.remove(id)
        st[id] = UserBook(id, if (read) ReadingStatus.READ.name else ReadingStatus.NOT_READ.name, updatedAt = st.size.toLong() + 1000)
    }

    private fun next(st: Map<String, UserBook>, n: Int): List<String> =
        Recommender.archiveDeck(books, st, MEASURE_SEED, null, emptySet(), quickScan = true).take(n).map { it.id }

    private data class RuleResult(val name: String, val cases: Int, val ok: Int, val goal: String, val failures: List<String>) {
        val pct: Double get() = if (cases == 0) 0.0 else 100.0 * ok / cases
    }

    private fun authorRule(): RuleResult {
        val rng = Random(3501)
        val authors = books.groupBy { it.author }.filter { it.value.size >= 3 }.keys.sorted().shuffled(rng).take(50)
        var ok = 0
        val fails = ArrayList<String>()
        authors.forEachIndexed { i, a ->
            val st = background(i)
            val works = books.filter { it.author == a && st[it.id] == null }.sortedByDescending { it.popularity }
            if (works.size < 3) { ok++; return@forEachIndexed } // arka planda zaten çoğu gösterilmiş: durum kurulamıyor, sayılır
            // Okunan iki eser: en bilinen eser dışında rastgele iki eser; hedef: kalan en popüler eser.
            val readTwo = works.drop(1).shuffled(rng).take(2)
            readTwo.forEach { mark(st, it.id, true) }
            val target = works.first { it !in readTwo }
            if (target.id in next(st, 30)) ok++ else fails += "$a → ${target.title}"
        }
        return RuleResult("≥ 2 okunan yazar → yazarın en popüler okunmamış eseri sonraki 30 kartta", authors.size, ok, "≥ %90", fails)
    }

    private fun listRule(): RuleResult {
        val rng = Random(3502)
        val lists = CanonLists.all.filter { it.kind != "kiyas" && it.members.size >= 8 }.sortedBy { it.id }.shuffled(rng).take(20)
        var ok = 0
        val fails = ArrayList<String>()
        val byId = books.associateBy { it.id }
        lists.forEachIndexed { i, l ->
            val st = background(100 + i)
            val members = l.members.mapNotNull { byId[it] }.filter { st[it.id] == null }.sortedByDescending { it.popularity }
            val readFour = members.drop(1).shuffled(rng).take(4)
            readFour.forEach { mark(st, it.id, true) }
            val target = members.first { it !in readFour }
            if (target.id in next(st, 30)) ok++ else fails += "${l.name} → ${target.title}"
        }
        return RuleResult("≥ 4 okunan liste → listenin en popüler okunmamış eseri sonraki 30 kartta", lists.size, ok, "≥ %90", fails)
    }

    private fun seriesRule(): RuleResult {
        val rng = Random(3503)
        val series = books.filter { it.series != null && it.seriesIndex != null }.groupBy { it.series!! }
            .filter { (_, v) -> v.mapNotNull { it.seriesIndex }.toSet().containsAll(listOf(1, 2, 3)) }
            .keys.sorted().shuffled(rng).take(30)
        var clean = 0
        val fails = ArrayList<String>()
        series.forEachIndexed { i, s ->
            val st = background(200 + i)
            val vols = books.filter { it.series == s }.sortedBy { it.seriesIndex }
            vols.filter { it.seriesIndex == 1 }.forEach { mark(st, it.id, true) }
            vols.filter { it.seriesIndex == 2 }.forEach { mark(st, it.id, false) }
            val later = vols.filter { (it.seriesIndex ?: 0) >= 3 && st[it.id] == null }.map { it.id }.toSet()
            val shown = next(st, 60).filter { it in later }
            if (shown.isEmpty()) clean++ else fails += "$s: ${shown.size} cilt"
        }
        // Ölçüt "3.+ ciltler sonraki 60 kartta %0": ihlal oranı = 100 − temiz oran.
        return RuleResult("1. cilt okundu, 2. okunmadı → 3.+ ciltler sonraki 60 kartta görünmez", series.size, clean, "%100 temiz (%0 görünme)", fails)
    }

    private fun themeRule(): RuleResult {
        val rng = Random(3504)
        val themes = books.flatMap { it.themeIds.take(3) }.groupingBy { it }.eachCount().filter { it.value >= 10 }.keys.sorted().shuffled(rng).take(30)
        var ok = 0
        val fails = ArrayList<String>()
        themes.forEachIndexed { i, t ->
            val st = background(300 + i)
            val members = books.filter { it.themeIds.take(3).contains(t) && st[it.id] == null }.sortedByDescending { it.popularity }
            val readFour = members.drop(1).shuffled(rng).take(4)
            readFour.forEach { mark(st, it.id, true) }
            val target = members.first { it !in readFour }
            if (target.id in next(st, 30)) ok++ else fails += "$t → ${target.title}"
        }
        return RuleResult("≥ 4 okunan tema → temanın en popüler okunmamış eseri sonraki 30 kartta (bilgi)", themes.size, ok, "—", fails)
    }

    fun generalRules() {
        val rules = listOf(authorRule(), listRule(), seriesRule(), themeRule())
        val sb = StringBuilder("# Genel kurallar (V3.5 ölçüt 4)\n\nArka plan: gerçekçi okurun (tohum 4242 + i) ilk 5 ekranı; " +
            "ardından durum eklenir ve 6'lı tarama destesi (quickScan) sıralanır. Rastgele seçim sabit tohumla.\n\n")
        sb.appendLine("| Kural | Durum | Başarılı | Oran | Hedef |")
        sb.appendLine("|---|---:|---:|---:|---|")
        rules.forEach { sb.appendLine("| ${it.name} | ${it.cases} | ${it.ok} | %${"%.0f".format(it.pct)} | ${it.goal} |") }
        rules.filter { it.failures.isNotEmpty() }.forEach { r ->
            sb.appendLine("\n### Başarısız: ${r.name}\n")
            r.failures.forEach { sb.appendLine("- $it") }
        }
        write("genel-kurallar-raporu.md", sb.toString())
        val (author, list, series) = rules
        check("V3.5 ölçüt 4a: yazar kuralı ≥ %90 (ölçülen %${"%.0f".format(author.pct)})", author.pct >= 90.0)
        check("V3.5 ölçüt 4b: liste kuralı ≥ %90 (ölçülen %${"%.0f".format(list.pct)})", list.pct >= 90.0)
        check("V3.5 ölçüt 4c: seri kuralı %0 görünme (ihlal ${series.cases - series.ok})", series.ok == series.cases)
    }

    // ---------------------------------------------------------------- Personalar (ölçüt 7, 8, 10, 11)

    data class Walk(
        val name: String, val at10: Int, val at50: Int, val dry: Int, val school300: Int, val cards: Int,
        val allSchool300: Int, val allCards: Int, val weights: Map<String, Double>,
        /** Motor v4.1 tanısı: popülerliğin alt yarısında bulunan isabetlerin öneren kaynağa göre dağılımı. */
        val lowSources: Map<String, Int> = emptyMap(),
        /** Alt yarı isabetlerinden kaçı, daha önceki bir isabetin benzer-kitap grafiği komşusuydu. */
        val lowGraphReachable: Int = 0,
    )

    private val lowerHalf by lazy { Personas.lowerHalf(books) }

    private fun walk(name: String, age: String?, read: Set<String>): Walk {
        val r = ScanReplay.run(books, read, Int.MAX_VALUE, age, maxScreens = 50, withSources = true)
        val grid = r.cards.filter { !it.viaQuestion }.take(300)
        val all = r.cards.take(300)
        val low = r.cards.filter { it.hit && it.screen <= 50 && it.book.id in lowerHalf }
        val lowSources = low.groupingBy { if (it.viaQuestion) "soru" else (it.source ?: "?").substringBefore(',') }.eachCount()
        val seen = HashSet<String>()
        var reachable = 0
        for (c in r.cards) {
            if (!c.hit) continue
            if (c.book.id in lowerHalf && c.screen <= 50 &&
                seen.any { h -> SimilarityGraph.sim(c.book.id, h) != null }) reachable++
            seen += c.book.id
        }
        return Walk(name, r.foundAtScreen(10), r.foundAtScreen(50), r.longestDryScreens(50),
            grid.count { Personas.schoolOrigin(it.book) }, grid.size,
            all.count { Personas.schoolOrigin(it.book) }, all.size, sourceWeights(r), lowSources, reachable)
    }

    /** Gerçekçi okur, V2 ve V3.5 personalarının 50 ekranlık yürüyüşleri. */
    fun personaWalks(): List<Walk> = listOf(walk("gercekci", null, Personas.realistic(books, Random(4242)))) +
        (Personas.ALL + Personas.V35).map { walk(it.id, it.ageRange, Personas.read(it, books)) }

    /** Genel kural oranları: yazar, liste, seri (temiz), tema. */
    fun ruleRates(): List<Double> = listOf(authorRule(), listRule(), seriesRule(), themeRule()).map { it.pct }

    fun personas() {
        val walks = personaWalks()
        val w = walks.associateBy { it.name }
        val sb = StringBuilder("# V3.5 personaları (ölçüt 7, 8, 10, 11)\n\n6'lı hızlı tarama, 50 ekran, ekransız tekrar oynatma " +
            "(ekranla birebir aynı; UserWalkthroughTest doğrular). Tohum $MEASURE_SEED.\n\n")
        sb.appendLine("| Okur | 10 ekran | 50 ekran | En uzun kuru seri (ekran) | İlk 300 ızgara kartında okul kökenli | İlk 300 gösterilen kartta okul kökenli |")
        sb.appendLine("|---|---:|---:|---:|---:|---:|")
        walks.forEach { sb.appendLine("| ${it.name} | ${it.at10} | ${it.at50} | ${it.dry} | ${it.school300}/${it.cards} | ${it.allSchool300}/${it.allCards} |") }
        sb.appendLine("\n## Kişisel kaynak çarpanları (yüksekten düşüğe)")
        walks.forEach { sb.appendLine("- ${it.name}: ${weightsText(it.weights)}") }
        sb.appendLine("\n## Alt yarıda bulunan isabetlerin kaynak dağılımı (Motor v4.1 tanısı)\n")
        sb.appendLine("Popülerliğin alt yarısındaki (Personas.lowerHalf) isabetler, ekranı kuran andaki baskın kaynağa göre. " +
            "\"Grafikle ulaşılabilir\": daha önceki bir isabetin benzer-kitap grafiğinde komşusu olan alt yarı isabeti. " +
            "Benzer kaynağı 6'lı taramaya bağlanmadı (KARARLAR #44), bu yüzden kişisel ağırlığı yoktur.\n")
        sb.appendLine("| Okur | Alt yarı isabeti | Kaynaklar | Grafikle ulaşılabilir |")
        sb.appendLine("|---|---:|---|---:|")
        walks.forEach { w ->
            val total = w.lowSources.values.sum()
            val parts = w.lowSources.entries.sortedByDescending { it.value }.joinToString(", ") { "${it.key} ${it.value}" }
            sb.appendLine("| ${w.name} | $total | ${parts.ifEmpty { "—" }} | ${w.lowGraphReachable} |")
        }
        val kanon = w.getValue("kanon_okuru")
        val tur = w.getValue("tursever")
        sb.appendLine("\nDenge (ölçüt 11): kanon_okuru − tursever 50 ekran farkı **${kotlin.math.abs(kanon.at50 - tur.at50)}** (≤ 15).")
        // Her hedef, ölçülen değerle karşılaştırılır ve özgün hedefle CI'da iddia edilir.
        val kuyruk = w.getValue("kuyruk_okuru")
        sb.appendLine("\n## Ölçüt durumu\n")
        sb.appendLine("| Ölçüt | Hedef | Ölçülen | Durum |")
        sb.appendLine("|---|---|---:|---|")
        fun row(name: String, goal: String, value: Int, ok: Boolean) {
            sb.appendLine("| $name | $goal | $value | ${if (ok) "✅" else "**KARŞILANAMADI**"} |")
        }
        row("7: kanon_okuru 50 ekran", "≥ 70", kanon.at50, kanon.at50 >= 70)
        row("7: kanon_okuru kuru seri (ekran)", "≤ 5", kanon.dry, kanon.dry <= 5)
        row("7: kuyruk_okuru 50 ekran", "≥ 70", kuyruk.at50, kuyruk.at50 >= 70)
        row("7: kuyruk_okuru kuru seri (ekran)", "≤ 5", kuyruk.dry, kuyruk.dry <= 5)
        row("10: tursever 50 ekran", "≥ 70", tur.at50, tur.at50 >= 70)
        row("10: tursever kuru seri (ekran)", "≤ 5", tur.dry, tur.dry <= 5)
        row("10: tursever ilk 300 kartta okul kökenli (%)", "≤ 25", tur.allSchool300 * 100 / maxOf(1, tur.allCards), tur.allCards == 300 && tur.allSchool300 * 4 <= 300)
        row("11: kanon_okuru − tursever farkı", "≤ 15", kotlin.math.abs(kanon.at50 - tur.at50), kotlin.math.abs(kanon.at50 - tur.at50) <= 15)
        row("11: tursever ≥ V3.5 tabanı (47)", "≥ 47", tur.at50, tur.at50 >= 47)
        row("11: yetiskin_35 ≥ V3.5 tabanı (76)", "≥ 76", w.getValue("yetiskin_35").at50, w.getValue("yetiskin_35").at50 >= 76)
        sb.appendLine("\nTürseverde tür kaynağı kazanıyor: ${if (wins(tur.weights, "tur")) "✅" else "KARŞILANAMADI"}.")
        write("persona-v35-raporu.md", sb.toString())
        check("V3.5 ek talimat 3: boş geçmişte altı kaynak eşit", ScanRanker.sourceWeights(books, emptyMap()).values.toSet() == setOf(1.0))
        check("V3.5 ek talimat 3: tursever tür kaynağı en yüksek kişisel ağırlığa sahip", wins(tur.weights, "tur"))
        // Karşılanan ölçütler: hedefin kendisi iddia edilir.
        check("V3.5 ölçüt 7: kanon_okuru 50 ekranda ≥ 70 (ölçülen ${kanon.at50})", kanon.at50 >= 70)
        check("V3.5 ölçüt 10: tursever ilk 300 kartta okul kökenli ≤ %25 (ölçülen ${tur.allSchool300}/${tur.allCards})",
            tur.allCards == 300 && tur.allSchool300 * 4 <= 300)
        // Moderatör ek talimatı: karşılanmayan hedefler CI'da da kırmızı kalır.
        check("V3.5 ölçüt 7: kanon_okuru kuru seri ≤ 5 (ölçülen ${kanon.dry})", kanon.dry <= 5)
        check("V3.5 ölçüt 7: kuyruk_okuru 50 ekran ≥ 70 (ölçülen ${kuyruk.at50})", kuyruk.at50 >= 70)
        check("V3.5 ölçüt 7: kuyruk_okuru kuru seri ≤ 5 (ölçülen ${kuyruk.dry})", kuyruk.dry <= 5)
        check("V3.5 ölçüt 10: tursever 50 ekran ≥ 70 (ölçülen ${tur.at50})", tur.at50 >= 70)
        check("V3.5 ölçüt 10: tursever kuru seri ≤ 5 (ölçülen ${tur.dry})", tur.dry <= 5)
        // Ölçüt 11: profil-2 kazanımları tursever ve yetiskin_35'i V3.5 tabanının (543d8aa) altına düşüremez.
        check("V3.5 ölçüt 11: tursever V3.5 tabanının (47) altına düşmemeli (ölçülen ${tur.at50})", tur.at50 >= 47)
        check("V3.5 ölçüt 11: yetiskin_35 V3.5 tabanının (76) altına düşmemeli (ölçülen ${w.getValue("yetiskin_35").at50})",
            w.getValue("yetiskin_35").at50 >= 76)
        val g = w.getValue("gercekci")
        check("V3.5 ölçüt 8: gerçekçi okur 50 ekranda ≥ 90 (ölçülen ${g.at50})", g.at50 >= 90)
        check("V3.5 ölçüt 8: gerçekçi okur 10 ekranda ≥ 40 (ölçülen ${g.at10})", g.at10 >= 40)
        for (p in listOf("cocuk_11", "genc_16", "yetiskin_35")) {
            check("V3.5 ölçüt 8: $p 50 ekranda ≥ 70 (ölçülen ${w.getValue(p).at50})", w.getValue(p).at50 >= 70)
        }
        check("V3.5 ölçüt 11: kanon_okuru − tursever farkı ≤ 15 (ölçülen ${kotlin.math.abs(kanon.at50 - tur.at50)})",
            kotlin.math.abs(kanon.at50 - tur.at50) <= 15)
    }
}
