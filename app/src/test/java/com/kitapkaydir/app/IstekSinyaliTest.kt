package com.kitapkaydir.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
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
 * V11.1 (KARARLAR #92): "İlgimi çeker" (okuma listesi) yanıtı eş-okuma sinyali olarak kullanılır. Open Library test
 * okurlarında (CC0) kitapların %60'ı "okudum", %20'si "ilgimi çeker", %20'si gizli hedef sayılır. Kapı: sinyal açıkken
 * gizlenenleri ilk 100'de bulma oranı kapalıyken olandan düşük olamaz; okuma listesi hiç verilmeyen okur için motor aynıdır.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class IstekSinyaliTest {

    @Test
    fun `ilgimi ceker yaniti gizlenenleri bulmayi bozmaz`() {
        val books = CatalogInstaller.readAsset(ApplicationProvider.getApplicationContext<Application>())!!.books
        val katalog = books.map { it.id }.toHashSet()
        val canon = com.kitapkaydir.app.domain.Works.canonical(books)
        val text = GZIPInputStream(javaClass.getResourceAsStream("/okurlar_ol_test.json.gz")!!).bufferedReader().use { it.readText() }
        val arr = JSONObject(text).getJSONArray("readers")
        val okurlar = (0 until arr.length()).map { i -> arr.getJSONArray(i).let { a -> (0 until a.length()).map { a.getString(it) }.filter { it in katalog }.map { canon[it] ?: it }.distinct() } }
            .filter { it.size >= 10 }
        val eskiModel = CoReadingModel.neighbors
        val eskiAgirlik = Recommender.wantWeight
        CoReadingModel.neighbors = CoReadingModel.bundled
        fun olc(agirlik: Double): Pair<Double, Double> {
            Recommender.wantWeight = agirlik
            var bulunan = 0.0; var toplam = 0.0; var isabet = 0
            for ((i, r) in okurlar.withIndex()) {
                val sh = r.shuffled(java.util.Random(1000L + i))
                val a = (sh.size * 0.6).toInt(); val b = (sh.size * 0.8).toInt()
                val user = sh.take(a).associateWith { UserBook(it, ReadingStatus.READ.name, updatedAt = 1L) } +
                    sh.subList(a, b).associateWith { UserBook(it, ReadingStatus.WANT.name, updatedAt = 2L) }
                val hedef = sh.drop(b).toSet()
                val h = Recommender.recommend(books, user, earlyHabit = false, seed = 7L, limit = 100).count { it.book.id in hedef }
                bulunan += h; toplam += hedef.size; if (h > 0) isabet++
            }
            return bulunan / toplam to isabet.toDouble() / okurlar.size
        }
        try {
            val kapali = olc(0.0)
            val acik = olc(eskiAgirlik)
            val rapor = "# Okuma listesi sinyali (V11.1)\n\n- Okur: ${okurlar.size}\n" +
                "- Eş-okumada okuma listesi yok: recall@100 %.3f, isabet@100 %.3f\n".format(kapali.first, kapali.second) +
                "- Okuma listesi ağırlığı $eskiAgirlik: recall@100 %.3f, isabet@100 %.3f\n".format(acik.first, acik.second)
            File("build/outputs/screenshots").mkdirs()
            File("build/outputs/screenshots/istek-sinyali-raporu.md").writeText(rapor)
            println(rapor)
            assertTrue("Okuma listesi sinyali gizlenenleri bulmayı bozmamalı:\n$rapor", acik.first >= kapali.first)
            assertTrue("Okuma listesi sinyali isabeti bozmamalı:\n$rapor", acik.second >= kapali.second)
        } finally {
            Recommender.wantWeight = eskiAgirlik
            CoReadingModel.neighbors = eskiModel
        }
    }
}
