package com.kitapkaydir.app

import android.app.Application
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.AppDatabase
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.data.LibraryRepository
import com.kitapkaydir.app.data.Prefs
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.domain.IsIzleyici
import com.kitapkaydir.app.ui.AppViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.Collections

/**
 * V9.4 ölçütü: ana iş parçacığında katalog kurulumu ve deste/öneri hesabı 0. ViewModel uygulamadaki gibi arka plan
 * hesap iş parçacığıyla kurulur; ağır işler [IsIzleyici] kancasıyla hangi iş parçacığında çalıştıklarını bildirir.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class IsParcacigiTest {

    private val kayit = Collections.synchronizedList(mutableListOf<Pair<String, Boolean>>())

    @After
    fun temizle() { IsIzleyici.dinleyici = null }

    @Test
    fun agirIslerAnaIsParcacigindaCalismaz() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        IsIzleyici.dinleyici = { kayit += it to (Looper.myLooper() == Looper.getMainLooper()) }
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val repo = LibraryRepository(db, Prefs(context))
        // Ana iş parçacığından çağrılır (uygulama da başlangıçta böyle çağırabilir): kurulum yine arka planda olmalı.
        assertTrue(Looper.myLooper() == Looper.getMainLooper())
        runBlocking {
            repo.installCatalog { CatalogInstaller.readAsset(context) }
            // İnternetten gelen eserlerin eşleştirmesi de (uygulamada ana iş parçacığındaki eşyordamdan çağrılır).
            repo.addOnlineBooks(listOf(com.kitapkaydir.app.data.Book(
                id = "ol-test-1", title = "Deneme Eseri", author = "Deneme Yazar", year = null, category = "roman",
                pages = 200, description = null, coverId = null, series = null, seriesIndex = null,
                easyEntry = true, isSample = false, popularity = 1, source = com.kitapkaydir.app.data.SOURCE_ONLINE,
            )))
            listOf("Q43361", "Q180736", "Q208460").forEach { db.userBookDao().upsert(UserBook(it, ReadingStatus.READ.name, 5, updatedAt = 1L)) }
        }
        val vm = AppViewModel(repo, fixedSeed = 7L, hesap = Dispatchers.Default)
        val is_ = CoroutineScope(Dispatchers.Default).launch {
            vm.discover.first { it.deck.isNotEmpty() }
            vm.recommendations.first { it.forYou.isNotEmpty() }
            vm.taste.first { it.signalCount > 0 }
            vm.similarTo("Q43361").first { it.isNotEmpty() }
            // Ekranların ilk açılış destesi ve aramaları da hesap iş parçacığında (OnboardingScreen, AddBookScreen).
            val tum = repo.books.first()
            vm.hesapla { com.kitapkaydir.app.domain.Recommender.archiveDeck(tum, emptyMap(), 7L, null, emptySet()) }
        }
        val son = System.currentTimeMillis() + 60_000
        while (!is_.isCompleted && System.currentTimeMillis() < son) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertTrue("Keşfet ve öneriler 60 sn'de hesaplanmadı", is_.isCompleted)
        val anaDa = kayit.filter { it.second }
        File("build/outputs/screenshots").mkdirs()
        File("build/outputs/screenshots/is-parcacigi-raporu.md").writeText(
            "# İş parçacığı denetimi (V9.4)\n\n- Ağır iş çağrısı: ${kayit.size} (${kayit.map { it.first }.distinct().joinToString()})\n" +
                "- Ana iş parçacığında: ${anaDa.size}\n",
        )
        assertTrue("Katalog kurulumu bildirilmeli", kayit.any { it.first == "katalog-kurulumu" })
        assertTrue("Keşfet destesi bildirilmeli", kayit.any { it.first == "kesfet-destesi" })
        assertTrue("Çevrim içi ekleme bildirilmeli", kayit.any { it.first == "cevrimici-ekleme" })
        assertTrue("Benzer kitaplar bildirilmeli", kayit.any { it.first == "benzer-kitaplar" })
        assertTrue("İlk açılış destesi bildirilmeli", kayit.any { it.first == "arsiv-destesi" })
        assertTrue("Ana iş parçacığında ağır iş: $anaDa", anaDa.isEmpty())
        db.close()
    }
}
