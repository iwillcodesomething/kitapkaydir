package com.kitapkaydir.app.ui.theme

import androidx.compose.ui.unit.dp

/**
 * V9.3 tasarım dili belirteçleri (docs/TASARIM.md). Ekranlarda boşluk, kenar payı ve aralıklar ham sayı yerine buradan
 * gelir; 4dp ızgara. `TasarimTaramaTest` ekran kodunda ham boşluk sayısı kalmadığını denetler.
 */
object Bosluk {
    /** İnce ayraç, çizgi kalınlığı. */
    val xxs = 2.dp
    /** Simge ile yazı arası, sıkı satırlar. */
    val xs = 4.dp
    /** Aynı gruptaki öğeler arası. */
    val s = 8.dp
    /** Kart içi, düğmeler arası. */
    val m = 12.dp
    /** Bölüm içi, kart iç kenarı. */
    val l = 16.dp
    /** Ekranın yatay kenar payı (telefon). */
    val kenar = 20.dp
    /** Bölümler arası. */
    val xl = 24.dp
    /** Büyük bölüm araları, sayfa altı. */
    val xxl = 32.dp
}

object Olcu {
    /** En küçük dokunma hedefi (Android erişilebilirlik ölçütü). */
    val dokunma = 48.dp
}
