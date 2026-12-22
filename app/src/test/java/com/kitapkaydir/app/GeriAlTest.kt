package com.kitapkaydir.app

import android.app.Application
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.AppDatabase
import com.kitapkaydir.app.data.LibraryRepository
import com.kitapkaydir.app.data.Prefs
import com.kitapkaydir.app.data.ReadingStatus
import com.kitapkaydir.app.data.SwipeMode
import com.kitapkaydir.app.data.UserBook
import com.kitapkaydir.app.ui.AppViewModel
import com.kitapkaydir.app.ui.L
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Çok adımlı geri al (Ekrem'in notu 21.12.2026): art arda geri al, kaydırmaları en yeniden eskiye tek tek geri sarar;
 * geri alınan kart destenin en üstüne döner; önceden var olan durum (ör. sevilen kitap) silinmez, eski hâline döner.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class GeriAlTest {

    private fun settle(cond: () -> Boolean) {
        repeat(200) {
            shadowOf(Looper.getMainLooper()).idle()
            if (cond()) return
            Thread.sleep(10)
        }
        assertTrue("koşul zamanında sağlanmadı", cond())
    }

    @Test
    fun `art arda geri al kaydirmalari sirayla geri sarar`() {
        L.override = "tr"
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        val prefs = Prefs(app)
        prefs.updateSettings { it.copy(onlineDiscovery = false) }
        val repo = LibraryRepository(db, prefs)
        val books = runBlocking {
            repo.seedIfEmpty()
            // Önceden sevilen kitap (ilk açılış favorisi): geri al bunu silmemeli, eski hâline döndürmeli.
            db.userBookDao().upsert(UserBook(bookId = "kucuk-prens", status = ReadingStatus.READ.name, rating = 5, updatedAt = 1L))
            db.bookDao().all()
        }
        val byId = books.associateBy { it.id }
        val vm = AppViewModel(repo)
        vm.setMode(SwipeMode.ARCHIVE)
        fun status(id: String) = runBlocking { db.userBookDao().get(id)?.status }

        val a = byId.getValue("hayvan-ciftligi")
        val b = byId.getValue("simyaci")
        val c = byId.getValue("kucuk-prens")
        vm.swipe(a, ReadingStatus.READ)
        vm.swipe(b, ReadingStatus.NOT_READ)
        vm.swipe(c, ReadingStatus.NOT_READ)
        settle { status("hayvan-ciftligi") == "READ" && status("simyaci") == "NOT_READ" && status("kucuk-prens") == "NOT_READ" }
        assertEquals(3, vm.undoDepth.value)

        vm.undo()
        settle { status("kucuk-prens") == "READ" && vm.restored.value.isNotEmpty() }
        assertEquals("NOT_READ", status("simyaci"))
        assertEquals(2, vm.undoDepth.value)
        assertEquals("kucuk-prens", vm.withRestored(books.take(5)).first().id)

        vm.undo()
        settle { status("simyaci") == null }
        assertEquals("READ", status("hayvan-ciftligi"))
        // En son geri alınan en üstte.
        assertEquals(listOf("simyaci", "kucuk-prens"), vm.withRestored(emptyList()).map { it.id })

        vm.undo()
        settle { status("hayvan-ciftligi") == null }
        assertEquals(0, vm.undoDepth.value)
        assertEquals(5, runBlocking { db.userBookDao().get("kucuk-prens")?.rating })

        // Yığın boşken geri al bir şey yapmaz.
        vm.undo()
        settle { true }
        assertNull(status("hayvan-ciftligi"))

        // Geri alınan kart yeniden kaydırılınca üstte tutulmaz.
        vm.swipe(b, ReadingStatus.READ)
        settle { status("simyaci") == "READ" }
        assertEquals(listOf("hayvan-ciftligi", "kucuk-prens"), vm.withRestored(emptyList()).map { it.id }.sorted())
    }
}
