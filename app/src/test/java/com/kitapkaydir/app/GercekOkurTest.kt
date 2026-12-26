package com.kitapkaydir.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.Book
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.domain.CoReadingModel
import com.kitapkaydir.app.domain.Recommender
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * Gerçek okur ölçütü (KARARLAR #61): Open Library'nin herkese açık okur listelerinden (CC0) ayrılmış test okurları.
 * Bu okurlar uygulamayla gelen eş-listeleme modeline hiç girmez (tools/okurveri/es_listeleme.py).
 * Her okurun kitaplarının %20'si gizlenir, kalanı "okudum" sayılır; gizlenenlerin ilk 10 ve 20 öneride bulunma oranı
 * ölçülür. Eşikler 19 Aralık 2026 ölçümünden: modelsiz motor recall@10 0,198, EASE modeliyle 0,334, isabet@10
 * 0,562 (404 okur, tohumlar sabit, yazar sınırı 5, baskı tohumları dahil; KARARLAR #68). Ayar test okurlarında değil, ayrı doğrulama kümesinde yapıldı.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class GercekOkurTest {

    private fun okurlar(katalog: Set<String>, canon: Map<String, String> = emptyMap()): List<List<String>> {
        val text = GZIPInputStream(javaClass.getResourceAsStream("/okurlar_ol_test.json.gz")!!).bufferedReader().use { it.readText() }
        val arr = JSONObject(text).getJSONArray("readers")
        // Aynı eserin kayıtları tek eser (KARARLAR #78): okurun listesindeki kopya, motorun gösterdiği temsilciye eşlenir.
        return (0 until arr.length()).map { i -> arr.getJSONArray(i).let { a -> (0 until a.length()).map { a.getString(it) }.filter { it in katalog }.map { canon[it] ?: it }.distinct() } }
            .filter { it.size >= 5 }
    }

    private class Olcum {
        var n = 0; var r10 = 0.0; var r20 = 0.0; var hit10 = 0.0
        var r100 = 0.0; var hit100 = 0.0; var p100 = 0.0; var tavanP100 = 0.0; var r30 = 0.0
        fun ekle(oneri: List<String>, gizli: Set<String>) {
            n++
            val h10 = oneri.take(10).count { it in gizli }
            r10 += h10.toDouble() / minOf(10, gizli.size)
            r20 += oneri.take(20).count { it in gizli }.toDouble() / minOf(20, gizli.size)
            if (h10 > 0) hit10 += 1.0
            r30 += oneri.take(30).count { it in gizli }.toDouble() / minOf(30, gizli.size)
            // İlk 100 öneri (KARARLAR #69): gizlenenlerin kaçı bulundu, en az biri bulundu mu, 100 kartın ne kadarı okunmuş.
            val h100 = oneri.take(100).count { it in gizli }
            r100 += h100.toDouble() / minOf(100, gizli.size)
            if (h100 > 0) hit100 += 1.0
            p100 += h100 / 100.0
            tavanP100 += minOf(100, gizli.size) / 100.0
        }
        override fun toString() = ("okur %d · recall@10 %.3f · recall@20 %.3f · isabet@10 %.3f · recall@30 %.3f · recall@100 %.3f · isabet@100 %.3f · " +
            "okunmuş payı@100 %.4f (tavan %.4f)").format(n, r10 / n, r20 / n, hit10 / n, r30 / n, r100 / n, hit100 / n, p100 / n, tavanP100 / n)
    }

    private fun olc(books: List<Book>, okurlar: List<List<String>>, model: Map<String, List<Pair<String, Double>>>): Olcum {
        val o = Olcum()
        val eski = CoReadingModel.neighbors
        CoReadingModel.neighbors = model
        try {
            for ((i, kitaplar) in okurlar.withIndex()) {
                val karisik = kitaplar.shuffled(java.util.Random(1000L + i))
                val gizliSayi = maxOf(2, karisik.size / 5)
                val gizli = karisik.take(gizliSayi).toSet()
                val user = karisik.drop(gizliSayi).associateWith { UserBook(it, ReadingStatus.READ.name, updatedAt = 0L) }
                o.ekle(Recommender.recommend(books, user, earlyHabit = false, seed = 7L, limit = 100).map { it.book.id }, gizli)
            }
        } finally {
            CoReadingModel.neighbors = eski
        }
        return o
    }

    /**
     * Popülerlik tabanı (V18, KARARLAR #105): kişiselleştirme yapmadan, test dışı okurlarda en çok okunan kitaplar
     * (`okur_sayisi_ol.json.gz`, tools/okurveri/model_yarisi.py okur_sayisi_son). Aynı okurlar, aynı gizli kitaplar.
     */
    private fun populerlikTabani(books: List<Book>, okurlar: List<List<String>>, canon: Map<String, String>): Olcum {
        val text = GZIPInputStream(javaClass.getResourceAsStream("/okur_sayisi_ol.json.gz")!!).bufferedReader().use { it.readText() }
        val o = JSONObject(text).getJSONObject("counts")
        val say = HashMap<String, Int>()
        for (k in o.keys()) { val c = canon[k] ?: k; say[c] = (say[c] ?: 0) + o.getInt(k) }
        val sira = books.filter { (canon[it.id] ?: it.id) == it.id && !it.adult }
            .sortedWith(compareByDescending<Book> { say[it.id] ?: 0 }.thenByDescending { it.popularity }).map { it.id }
        val olcum = Olcum()
        for ((i, kitaplar) in okurlar.withIndex()) {
            val karisik = kitaplar.shuffled(java.util.Random(1000L + i))
            val gizliSayi = maxOf(2, karisik.size / 5)
            val gizli = karisik.take(gizliSayi).toSet()
            val okunan = karisik.drop(gizliSayi).toSet()
            olcum.ekle(sira.filter { it !in okunan }.take(100), gizli)
        }
        return olcum
    }

    @Test
    fun `gercek okurlarda gizlenen kitaplar bulunur`() {
        val books = CatalogInstaller.readAsset(ApplicationProvider.getApplicationContext<Application>())!!.books
        val canon = com.kitapkaydir.app.domain.Works.canonical(books)
        val test = okurlar(books.map { it.id }.toHashSet(), canon)
        val modelsiz = olc(books, test, emptyMap())
        val modelli = olc(books, test, CoReadingModel.bundled)
        val pop = populerlikTabani(books, test, canon)
        val rapor = "# Gerçek okur ölçütü (Open Library, CC0)\n\n- Popülerlik tabanı (okunma sayısı): $pop\n- Modelsiz motor: $modelsiz\n- Motor + eş-listeleme: $modelli\n"
        File("build/outputs/screenshots").mkdirs()
        File("build/outputs/screenshots/gercek-okur-raporu.md").writeText(rapor)
        println(rapor)
        assertTrue("Test okuru en az 400 olmalı: ${test.size}", test.size >= 400)
        assertTrue("Gerçek okur recall@10 ≥ 0,33 olmalı: $modelli", modelli.r10 / modelli.n >= 0.33)
        assertTrue("Gerçek okur isabet@10 ≥ 0,55 olmalı: $modelli", modelli.hit10 / modelli.n >= 0.55)
        // İlk 100 öneri (KARARLAR #69, #70): ölçülen recall@100 0,651, isabet@100 0,889 (her 20'de 5 yazar sınırıyla).
        // KARARLAR #79, #81: Türk okur tanınırlığı önseliyle ölçülen recall@100 0,617, isabet@100 0,864 (önce 0,642 / 0,886).
        // Bu okurlar çoğunlukla İngilizce okuyor; düşüş bilinçli bir değiş tokuştur, eşik ölçülenin hemen altında kilitlidir.
        // KARARLAR #96 (V12.1): Türk okur önseli okurun okuduklarının Türkiye'de tanınır payına göre ölçeklenir; ölçülen
        // recall@100 0,633, isabet@100 0,879. Eşikler ölçülenin hemen altına sıkılaştırıldı (önce 0,60 / 0,85).
        assertTrue("Gerçek okur recall@100 ≥ 0,62 olmalı: $modelli", modelli.r100 / modelli.n >= 0.62)
        assertTrue("Gerçek okur isabet@100 ≥ 0,87 olmalı: $modelli", modelli.hit100 / modelli.n >= 0.87)
        assertTrue("Model, motoru recall@10'da en az 0,13 öne geçirmeli: $modelsiz → $modelli", modelli.r10 / modelli.n >= modelsiz.r10 / modelsiz.n + 0.13)
        // V18 "çalışıyor" ölçütü 1–2 (docs/yol-haritasi/V18.md), okunma sayısına dayalı popülerliğe karşı.
        // 26.12.2026 ölçümü: taban 0,338 / 0,594 / recall@30 0,156; motor 0,632 / 0,871 / 0,459.
        assertTrue("Motor popülerliği recall@100'de en az 0,20 geçmeli: $pop → $modelli", modelli.r100 / modelli.n >= pop.r100 / pop.n + 0.20)
        assertTrue("Motor popülerliği isabet@100'de en az 0,15 geçmeli: $pop → $modelli", modelli.hit100 / modelli.n >= pop.hit100 / pop.n + 0.15)
        assertTrue("Motorun recall@30'u popülerliğin en az 2 katı olmalı: $pop → $modelli", modelli.r30 / modelli.n >= 2 * pop.r30 / pop.n)
    }
}
