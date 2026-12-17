package com.kitapkaydir.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kitapkaydir.app.data.CatalogInstaller
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** V3.5 kabul ölçütleri (ayrıntı ve raporlar: `V35Eval`). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class KuyrukKesfiTest {

    private fun eval(block: V35Eval.() -> Unit) {
        val books = requireNotNull(CatalogInstaller.readAsset(ApplicationProvider.getApplicationContext<Application>())).books
        val e = V35Eval(books)
        e.block()
        assertTrue(e.failures.joinToString("\n"), e.failures.isEmpty())
    }

    @Test fun `profil-2 tekrar oynatma`() = eval { profil2Replay() }

    @Test fun `profil-2 yari yari asiri uyum raporu`() = eval { overfitReport() }

    @Test fun `motor kodunda profil-2 kimligi yok`() = eval { codeHasNoProfileIds() }

    @Test fun `genel kurallar`() = eval { generalRules() }

    @Test fun `personalar kuyruk ve tur dengesi`() = eval { personas() }
}
