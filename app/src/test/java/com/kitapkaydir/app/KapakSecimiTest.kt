package com.kitapkaydir.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.Prefs
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** V11.4 (KARARLAR #95): kapak seçimi. Varsayılan 1.0'daki gibi kitabın kendi kapağı; seçim kalıcı. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class KapakSecimiTest {

    @Test
    fun `varsayilan kitabin kapagi ve secim kalici`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val prefs = Prefs(context)
        assertTrue("Varsayılan kapak görünümü değişmemeli", prefs.settings.value.bookCovers)
        prefs.updateSettings { it.copy(bookCovers = false) }
        assertFalse("Yazılı kapak seçimi yeniden açılışta korunmalı", Prefs(context).settings.value.bookCovers)
        prefs.updateSettings { it.copy(bookCovers = true) }
        assertTrue(Prefs(context).settings.value.bookCovers)
    }
}
