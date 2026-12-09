package com.kitapkaydir.app.domain

/**
 * 6'lı hızlı taramada "≈ %X bulundu" göstergesi ve durma önerisi (V2).
 *
 * Her tarama ekranı için iki sayı tutulur: ekrandaki isabet (okudum işaretlenen kart) ve o ekranın ardından seri/yazar
 * sorularıyla birlikte bulunan toplam kitap. Kalan okunmuş kitap sayısı, son ekranlardaki bulma hızından ve
 * taramanın derinliğinden tahmin edilir (azalma eğrisi):
 *
 *     x = min(1, ekran/50)
 *     kalan ≈ 167,5 + 115·x − 261,4·√x − 3,0·(son 8 ekranda ekran başına bulunan) − 2,4·(son 8 ekranda ızgara isabeti)
 *
 * Katsayılar sentetik okurlarla (gerçekçi okur ve üç yaş personası, tohum 1–9; her biri 100 okunmuş kitap) en küçük
 * kareler yöntemiyle bulundu ve kanonik okurlarda (tohum 0) sınandı: ortalama hata 5,4, en büyük hata 11 puan.
 * Bilinen sınır: çok daha uzun (ör. 300+) okuma geçmişi olan okurda kapsamı olduğundan yüksek gösterebilir.
 */
object ScanCoverage {

    data class Tally(val gridHits: Int, val found: Int)

    /** Göstergenin anlamlı olması için gereken en az ekran. */
    const val MIN_SCREENS = 3

    /** Tahmini kapsam yüzdesi (0–100) ya da henüz erken ise null. */
    fun estimate(tallies: List<Tally>): Int? {
        if (tallies.size < MIN_SCREENS) return null
        val found = tallies.sumOf { it.found }
        if (found == 0) return 0
        val recent = tallies.takeLast(8)
        val perScreen = recent.sumOf { it.found }.toDouble() / recent.size
        val gridPerScreen = recent.sumOf { it.gridHits }.toDouble() / recent.size
        val x = minOf(1.0, tallies.size / 50.0)
        val remaining = maxOf(0.0, 167.5 + 115.0 * x - 261.4 * kotlin.math.sqrt(x) - 3.0 * perScreen - 2.4 * gridPerScreen)
        return (100.0 * found / (found + remaining)).toInt().coerceIn(0, 100)
    }

    /** Son 3 ekranda toplam ızgara isabeti 1 ya da daha azsa: "büyük kısmını bulduk gibi" önerisi. */
    fun suggestStop(tallies: List<Tally>): Boolean =
        tallies.size >= 3 && tallies.takeLast(3).sumOf { it.gridHits } <= 1
}
