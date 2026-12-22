package com.kitapkaydir.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * V9.3 tasarım dili (docs/TASARIM.md, KARARLAR #87): ekran ve bileşen kodunda boşluklar (padding, PaddingValues,
 * spacedBy, Spacer) `Bosluk` belirteçlerinden gelir; 32dp'ye kadar ham sayı kalmaz (daha büyük değerler düzen ölçüsüdür:
 * ayraç girintisi, alt çubuk payı). Renkler temadan gelir; ham renk yalnızca okuma oturumunun karanlık odasında
 * (SessionScreen) ve kitap kapağı/tür renklerinde serbesttir.
 */
class TasarimTaramaTest {

    private val kok = listOf("src/main/java/com/kitapkaydir/app/ui", "app/src/main/java/com/kitapkaydir/app/ui").map { File(it) }.first { it.exists() }

    private val baglamlar = listOf(
        Regex("""\.padding\([^()]*\)"""),
        Regex("""PaddingValues\([^()]*\)"""),
        Regex("""spacedBy\([^()]*\)"""),
        Regex("""Spacer\((?:modifier = )?Modifier\.(?:height|width)\([^()]*\)\)"""),
    )
    private val hamDp = Regex("""(?<![\w.])(\d+)\.dp\b""")

    @Test
    fun ekranlardaHamBoslukYok() {
        val ihlal = mutableListOf<String>()
        val dosyalar = (File(kok, "screens").listFiles().orEmpty().toList() + File(kok, "components").listFiles().orEmpty().toList()).filter { it.extension == "kt" }
        for (f in dosyalar) {
            f.readLines().forEachIndexed { i, satir ->
                for (b in baglamlar) for (m in b.findAll(satir)) for (d in hamDp.findAll(m.value)) {
                    if (d.groupValues[1].toInt() <= 32) ihlal += "${f.name}:${i + 1}: ${m.value.trim()}"
                }
            }
        }
        val hamRenk = dosyalar.filter { it.name !in setOf("SessionScreen.kt", "BookCover.kt") }
            .flatMap { f -> f.readLines().mapIndexedNotNull { i, s -> if ("Color(0x" in s) "${f.name}:${i + 1}" else null } }
        File("build/outputs/screenshots").mkdirs()
        File("build/outputs/screenshots/tasarim-raporu.md").writeText(
            buildString {
                appendLine("# Tasarım dili taraması (V9.3)")
                appendLine("- Taranan dosya: ${dosyalar.size}")
                appendLine("- Belirteç dışı boşluk (≤ 32dp): ${ihlal.size}")
                ihlal.forEach { appendLine("  - $it") }
                appendLine("- Tema dışı ham renk: ${hamRenk.size}")
                hamRenk.forEach { appendLine("  - $it") }
            },
        )
        assertTrue("Ham boşluk:\n" + ihlal.joinToString("\n"), ihlal.isEmpty())
        assertTrue("Ham renk:\n" + hamRenk.joinToString("\n"), hamRenk.isEmpty())
        assertTrue("En az 20 dosya taranmalı", dosyalar.size >= 20)
    }
}
