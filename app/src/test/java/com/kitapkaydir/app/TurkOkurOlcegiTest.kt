package com.kitapkaydir.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.domain.Recommender
import com.kitapkaydir.app.domain.TurkTanin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * V12.1 (KARARLAR #96): Türk okur önselinin ölçeği. Az sinyalli okurda ve Türkiye'de bilinen eserleri okuyan okurda
 * önsel tam kalır; okuduklarının çoğu Türkiye'de az bilinen okurda küçülür.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TurkOkurOlcegiTest {

    @Test
    fun `turk okur onseli okura gore olceklenir`() {
        val books = CatalogInstaller.readAsset(ApplicationProvider.getApplicationContext<Application>())!!.books
        val tanir = books.filter { TurkTanin.score(it) >= TurkTanin.TANINIR }.sortedBy { it.id }
        val tanimaz = books.filter { TurkTanin.score(it) < 0.3 }.sortedBy { it.id }
        fun okur(l: List<com.kitapkaydir.app.data.Book>) = l.associate { it.id to UserBook(it.id, ReadingStatus.READ.name, updatedAt = 1L) }
        assertEquals("Profil yokken önsel tam", 1.0, Recommender.trOkurOlcegi(books, emptyMap()), 1e-9)
        assertEquals("4 okunan (soğuk) okurda önsel tam", 1.0, Recommender.trOkurOlcegi(books, okur(tanimaz.take(4))), 1e-9)
        assertEquals("Türkiye'de bilinenleri okuyan okurda önsel tam", 1.0, Recommender.trOkurOlcegi(books, okur(tanir.take(20))), 1e-9)
        assertEquals("Az bilinenleri okuyan okurda önsel kapalı", 0.0, Recommender.trOkurOlcegi(books, okur(tanimaz.take(20))), 1e-9)
        val yarim = Recommender.trOkurOlcegi(books, okur(tanir.take(14) + tanimaz.take(6)))
        assertTrue("%70 tanınır okurda önsel kısmen: $yarim", yarim > 0.0 && yarim < 1.0)
    }
}
