package com.kitapkaydir.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R8 duman testindeki ANR'nin kökü: ilk açılış destesi her kaydırmada kataloğun tamamı üzerinden ekranın içinde,
 * yani ana iş parçacığında hesaplanıyordu. Bu tarama ekran ve bileşen kodunda kataloğun tamamını dolaşan çağrıların
 * yalnız `vm.hesapla { … }` içinde (hesap iş parçacığında) yapıldığını denetler.
 */
class EkranHesapTaramaTest {

    private val agir = Regex("""Recommender\.|Works\.canonical|vm\.searchFavorites\(|vm\.onboardingStarters\(|CatalogSearch\.rank\(""")

    /** Kullanıcının kendi rafı üzerinde (kataloğun tamamı değil) çalışan, ana iş parçacığında kalabilen çağrılar. */
    private val izinli = setOf("LibraryScreen.kt:CatalogSearch.rank(shelf")

    @Test
    fun katalogHesaplariEkrandaAnaIsParcacigindaYapilmaz() {
        val kok = File("src/main/java/com/kitapkaydir/app/ui")
        assertTrue("Ekran kodu bulunamadı: ${kok.absolutePath}", kok.isDirectory)
        val ihlal = mutableListOf<String>()
        kok.walkTopDown().filter { it.isFile && it.extension == "kt" && it.name != "AppViewModel.kt" }.forEach { f ->
            val satirlar = f.readLines()
            satirlar.forEachIndexed { i, satir ->
                val kod = satir.substringBefore("//")
                if (!agir.containsMatchIn(kod) || kod.trimStart().startsWith("import ")) return@forEachIndexed
                if (izinli.any { it.startsWith(f.name + ":") && kod.contains(it.substringAfter(":")) }) return@forEachIndexed
                val once = satirlar.subList(maxOf(0, i - 15), i + 1).joinToString("\n")
                if (!once.contains("hesapla {")) ihlal += "${f.name}:${i + 1}: ${satir.trim()}"
            }
        }
        File("build/outputs/screenshots").mkdirs()
        File("build/outputs/screenshots/ekran-hesap-raporu.md").writeText(
            "# Ekranda ağır hesap taraması\n\n- Ana iş parçacığında katalog hesabı: ${ihlal.size}\n" +
                ihlal.joinToString("") { "- $it\n" },
        )
        assertTrue("Ekranda ana iş parçacığında katalog hesabı:\n" + ihlal.joinToString("\n"), ihlal.isEmpty())
    }
}
