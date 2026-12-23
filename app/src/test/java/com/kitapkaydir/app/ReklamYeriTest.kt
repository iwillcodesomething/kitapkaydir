package com.kitapkaydir.app

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * V10 ek kuralı: reklam yalnızca izinli yüzeylerde. Okuma oturumu, ilk açılış, kaydırma destesi, alıntı/not yazma
 * (V6) ve "Yılım" özeti (V7) dahil başka hiçbir ekranda `AdBanner` yok (kaynak taraması).
 */
class ReklamYeriTest {
    private val kok = listOf("src/main/java/com/kitapkaydir/app", "app/src/main/java/com/kitapkaydir/app").map { File(it) }.first { it.exists() }

    @Test
    fun reklamYalnizcaIzinliEkranlarda() {
        val izinli = setOf("LibraryScreen.kt", "RecommendationsScreen.kt", "Ads.kt")
        val kullanan = kok.walkTopDown().filter { it.extension == "kt" && "AdBanner(" in it.readText() }.map { it.name }.toSet()
        assertEquals("Reklam yalnızca Kütüphanem ve Önerilenler'de", emptySet<String>(), kullanan - izinli)
    }
}
