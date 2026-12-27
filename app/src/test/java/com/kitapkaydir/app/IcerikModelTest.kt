package com.kitapkaydir.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.domain.IcerikModel
import com.kitapkaydir.app.domain.Recommender
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * V14 (KARARLAR #101): içerik benzerliği bileşeni. Konu/tema/kitle tablosu uygulamayla gelir; eş-okuma verisinin az
 * kapsadığı zevki (ör. klasik macera, çocuk klasikleri) okurun kendi okuduklarına benzeyen kitaplara taşır.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class IcerikModelTest {
    private val books by lazy { CatalogInstaller.readAsset(ApplicationProvider.getApplicationContext<Application>())!!.books }

    @Test
    fun `icerik tablosu yuklenir ve komsular anlamli`() {
        val k = IcerikModel.komsular
        assertTrue("icerik_komsu.json.gz yüklenmeli (${k.size})", k.size >= 3000)
        val byId = books.associateBy { it.id }
        val verne = books.first { it.title == "Denizler Altında Yirmi Bin Fersah" }
        val vk = k[verne.id].orEmpty().take(5).mapNotNull { byId[it.first] }
        assertTrue("Verne'in ilk 5 içerik komşusunda başka Verne: ${vk.map { it.title }}", vk.count { it.author == verne.author } >= 3)
        val hp = books.first { it.title == "Harry Potter ve Felsefe Taşı" }
        val hk = k[hp.id].orEmpty().take(5).mapNotNull { byId[it.first] }
        assertTrue("HP'nin ilk 5 içerik komşusu seri: ${hk.map { it.title }}", hk.all { it.author == hp.author })
    }

    @Test
    fun `sevilen kitaplara benzeyenler oneride icerik teriminden puan alir`() {
        val sevilen = listOf("Denizler Altında Yirmi Bin Fersah", "Dünyanın Merkezine Yolculuk", "Seksen Günde Devr-i Âlem")
            .map { t -> books.first { it.title == t } }
        val user = sevilen.associate { it.id to UserBook(it.id, ReadingStatus.READ.name, 5, updatedAt = 1L) }
        val recs = Recommender.recommend(books, user, earlyHabit = false, seed = 1L, limit = 30)
        val icerikli = recs.filter { (it.terms[Recommender.T_ICERIK] ?: 0.0) > 0.5 }
        assertTrue("ilk 30'da içerik terimi çalışmalı (${icerikli.size})", icerikli.size >= 5)
        assertTrue("ilk 30'da başka bir Verne olmalı: ${recs.map { it.book.title }}", recs.any { it.book.author == sevilen[0].author })
    }

    @Test
    fun `buna benzer kitaplar icerik benzerligini kullanir`() {
        val verne = books.first { it.title == "Denizler Altında Yirmi Bin Fersah" }
        val sim = Recommender.similar(verne, books, emptyMap(), limit = 10)
        assertTrue("Verne'e benzer ilk 10'da en az 3 Verne: ${sim.map { it.book.title }}", sim.count { it.book.author == verne.author } >= 3)
    }
}
