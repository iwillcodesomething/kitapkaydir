package com.kitapkaydir.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.domain.Recommender
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * V15 (KARARLAR #102): "Buna benzer kitaplar" kalitesi. `benzer_kitaplar.json` 27 kitap için çoğu okurun "benzer"
 * diyeceği eserleri listeler (Hobbit → Yüzüklerin Efendisi, 1984 → Hayvan Çiftliği…). İlk 10'da beklenenlerden en az
 * biri (isabet) ve beklenenlerin ilk 10'daki payı (kapsama) ölçülür. İçerik bileşeninden önce 25/27 ve 40/46'ydı.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class BenzerKitapKalitesiTest {
    @Test
    fun `buna benzer kitaplar elle secilmis ciftleri bulur`() {
        val books = CatalogInstaller.readAsset(ApplicationProvider.getApplicationContext<Application>())!!.books
        val text = javaClass.classLoader!!.getResourceAsStream("benzer_kitaplar.json")!!.bufferedReader().use { it.readText() }
        val c = JSONObject(text).getJSONObject("ciftler")
        var isabet = 0; var n = 0; var bulunan = 0; var toplam = 0
        val kacan = ArrayList<String>()
        for (k in c.keys()) {
            val a = books.first { it.title == k }
            val arr = c.getJSONArray(k)
            val bek = (0 until arr.length()).map { arr.getString(it) }.toSet()
            val sim = Recommender.similar(a, books, emptyMap(), limit = 10).map { it.book.title }
            val h = sim.count { it in bek }
            n++; toplam += bek.size; bulunan += h
            if (h > 0) isabet++ else kacan += k
        }
        val satir = "isabet@10 $isabet/$n, kapsama $bulunan/$toplam, kaçan: $kacan"
        println("Buna benzer kitaplar: $satir")
        assertTrue("isabet@10 ≥ 25/27: $satir", isabet >= 25)
        assertTrue("kapsama ≥ 41/46: $satir", bulunan >= 41)
    }
}
