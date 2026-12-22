package com.kitapkaydir.app.domain

import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.data.statusEnum
import com.kitapkaydir.app.data.themeIds

/**
 * V9.2 zevk geri bildirimi (KARARLAR #86). Okur bir öneri için "Bana göre değil" der ve isterse nedenini seçer:
 * yazarı, türü ya da konusu. Kayıt yeni tablo gerektirmez: durum [ReadingStatus.NOT_INTERESTED], neden
 * `UserBook.dropReason` alanında kodlu (`neden:yazar`, `neden:tur`, `neden:konu:<tema>`, `neden:kitap`,
 * `neden:denetim`). Böylece yedekte ve geri yüklemede de taşınır.
 *
 * Ceza katmanı cihazda, okurun kendi yanıtlarından öğrenir:
 *  - **Yazar**: o yazarın eserleri önerilerden çıkar. Neden seçildikten sonra o yazardan 4–5★ bir kitap okunursa
 *    dışlama kalkar (okur fikrini değiştirmiş).
 *  - **Tür / konu**: her yeni "bana göre değil" cezayı büyütür (1 − 0,5ⁿ, doygun); neden seçildikten sonra aynı
 *    türde / konuda 4–5★ okunan her kitap bir yanıtı siler.
 *  - Nedensiz yanıtlar ("yalnızca bu kitap", öneri denetiminde "alakasız") yalnızca o kitabı gizler; motorun
 *    mevcut "ilgimi çekmedi" öğrenmesi ([Recommender] `notInterested` terimi) geçerlidir.
 *
 * Geri bildirim yoksa katman hiçbir öneriyi değiştirmez (ölçüm kapıları birebir aynı kalır).
 */
object ZevkGeriBildirimi {

    enum class Neden(val kod: String) { YAZAR("yazar"), TUR("tur"), KONU("konu"), KITAP("kitap"), DENETIM("denetim") }

    const val ONEK = "neden:"

    fun kodla(neden: Neden, tema: String? = null): String =
        if (neden == Neden.KONU && tema != null) "$ONEK${neden.kod}:$tema" else "$ONEK${neden.kod}"

    /** dropReason → (neden, tema kimliği). Kodlu değilse null (eski "bıraktım" nedenleri gibi). */
    fun coz(dropReason: String?): Pair<Neden, String?>? {
        if (dropReason == null || !dropReason.startsWith(ONEK)) return null
        val parts = dropReason.removePrefix(ONEK).split(':', limit = 2)
        val neden = Neden.entries.firstOrNull { it.kod == parts[0] } ?: return null
        return neden to parts.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    /** Yanıt yalnızca o kitabı mı gizler ("yalnızca bu kitap", öneri denetiminde "alakasız")? */
    fun yalnizKitap(dropReason: String?): Boolean =
        coz(dropReason)?.first.let { it == Neden.KITAP || it == Neden.DENETIM }

    /** Tür cezasının üst sınırı (n → ∞). Ölçek: eş-okuma terimi en çok 24, Türk tanınırlığı ±4. */
    @Volatile var turAgirlik = 4.0

    /** Konu (tema) cezasının üst sınırı; kitabın ilk üç temasından biri eşleşirse uygulanır. */
    @Volatile var konuAgirlik = 3.0

    data class Ceza(
        /** Önerilerden çıkarılan yazarlar. */
        val yazarlar: Set<String>,
        /** Tür kimliği → net yanıt sayısı. */
        val turler: Map<String, Int>,
        /** Tema kimliği → net yanıt sayısı. */
        val konular: Map<String, Int>,
    ) {
        val bos: Boolean get() = yazarlar.isEmpty() && turler.isEmpty() && konular.isEmpty()

        /** Eserin ceza puanı (≤ 0). Yazar dışlaması ayrıca [dislanir] ile süzülür. */
        fun puan(book: Book): Double {
            if (bos) return 0.0
            var p = 0.0
            turler[book.category]?.let { n -> p -= turAgirlik * (1.0 - Math.pow(0.5, n.toDouble())) }
            val temalar = book.themeIds.take(3)
            val n = temalar.maxOfOrNull { konular[it] ?: 0 } ?: 0
            if (n > 0) p -= konuAgirlik * (1.0 - Math.pow(0.5, n.toDouble()))
            return p
        }

        fun dislanir(book: Book): Boolean = book.author in yazarlar

        companion object { val BOS = Ceza(emptySet(), emptyMap(), emptyMap()) }
    }

    /** Okurun kayıtlarından ceza katmanını kurar. */
    fun kur(books: List<Book>, user: Map<String, UserBook>): Ceza {
        data class Yanit(val book: Book, val neden: Neden, val tema: String?, val zaman: Long)
        val byId = books.associateBy { it.id }
        val yanitlar = user.values.mapNotNull { u ->
            if (u.statusEnum != ReadingStatus.NOT_INTERESTED) return@mapNotNull null
            val (neden, tema) = coz(u.dropReason) ?: return@mapNotNull null
            val b = byId[u.bookId] ?: return@mapNotNull null
            Yanit(b, neden, tema, u.updatedAt)
        }
        if (yanitlar.none { it.neden == Neden.YAZAR || it.neden == Neden.TUR || it.neden == Neden.KONU }) return Ceza.BOS
        // Beğeni kanıtı: 4–5★ okunan kitaplar (zamanıyla).
        val begeniler = user.values.mapNotNull { u ->
            if (u.statusEnum != ReadingStatus.READ || (u.rating ?: 0) < 4) null else byId[u.bookId]?.let { it to u.updatedAt }
        }
        val yazarlar = HashSet<String>()
        for (y in yanitlar.filter { it.neden == Neden.YAZAR }) {
            val sonradanBegendi = begeniler.any { (b, t) -> b.author == y.book.author && t > y.zaman }
            if (!sonradanBegendi) yazarlar += y.book.author
        }
        val turler = HashMap<String, Int>()
        for (y in yanitlar.filter { it.neden == Neden.TUR }) turler[y.book.category] = (turler[y.book.category] ?: 0) + 1
        val turIlk = yanitlar.filter { it.neden == Neden.TUR }.groupBy { it.book.category }.mapValues { e -> e.value.minOf { it.zaman } }
        for ((b, t) in begeniler) {
            val ilk = turIlk[b.category] ?: continue
            if (t > ilk) turler[b.category] = (turler[b.category] ?: 0) - 1
        }
        val konular = HashMap<String, Int>()
        val konuIlk = HashMap<String, Long>()
        for (y in yanitlar.filter { it.neden == Neden.KONU }) {
            val tema = y.tema ?: y.book.themeIds.firstOrNull() ?: continue
            konular[tema] = (konular[tema] ?: 0) + 1
            konuIlk[tema] = minOf(konuIlk[tema] ?: Long.MAX_VALUE, y.zaman)
        }
        for ((b, t) in begeniler) {
            for (tema in b.themeIds.take(3)) {
                val ilk = konuIlk[tema] ?: continue
                if (t > ilk) konular[tema] = (konular[tema] ?: 0) - 1
            }
        }
        return Ceza(yazarlar, turler.filterValues { it > 0 }, konular.filterValues { it > 0 })
    }
}
