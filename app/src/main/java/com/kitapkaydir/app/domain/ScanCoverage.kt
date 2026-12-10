package com.kitapkaydir.app.domain

/**
 * 6'lı hızlı taramada "≈ %X bulundu" göstergesi ve durma önerisi (V2; V3.5'te Motor v4 için yeniden kestirildi).
 *
 * Her tarama ekranı için iki sayı tutulur: ekrandaki isabet (okudum işaretlenen kart) ve o ekranın ardından seri/yazar
 * sorularıyla birlikte bulunan toplam kitap. Kalan okunmuş kitap sayısı, taramanın derinliğinden, son ekranlardaki ve
 * tüm taramadaki bulma hızından tahmin edilir (azalma eğrisi):
 *
 *     x = min(1, ekran/50)
 *     kalan ≈ 179,0 + 57,8·x − 194,2·√x + 5,5·(son 8 ekranda ekran başına bulunan)
 *             − 3,4·(son 8 ekranda ızgara isabeti) − 14,4·(tüm taramada ekran başına bulunan)
 *
 * Katsayılar V3.5'te Motor v4 ile sentetik okurlarda (gerçekçi okur ve üç yaş personası, tohum 1–9; her biri 100
 * okunmuş kitap; ölçüm anı ekrandaki gibi) en küçük kareler yöntemiyle bulundu; kanonik okurlarda (tohum 0) 10/25/50.
 * ekranda en büyük hata 11, eğitimde ortalama 3,8 / en büyük 14 puan. V2 eğrisi (167,5 + 115·x − 261,4·√x − 3,0·…
 * − 2,4·…) Motor v4'ün daha hızlı bulmasında gerçekçi okuru 25. ekranda 16 puan düşük gösterdi.
 * Bilinen sınır: 100 kitaplık okurlarla kestirildi; çok daha kısa ya da uzun okuma geçmişinde kapsam sapabilir.
 *
 * Durma önerisi (V3.5): eğri 50 ekranda doyar; bulma hızı sıfıra inmiş uzun taramada (profil-2: 450 kart) kalan
 * hiç küçülmüyordu. Durma kararı için kalan, son 8 ekranın bulma hızıyla da sınırlanır (ufuk [HORIZON] ekran):
 *
 *     kalan = min(eğri, HORIZON · (son 8 ekranda bulunan + 0,5) / 8)
 *
 * Öneri: en az 8 ekran ve tahmini kalan < 3 (son 8 ekranda en çok 1 bulunan). Gösterge eğriyle kalır: hız sınırı
 * taramanın ortasındaki kuru dönemleri bitiş sanıp kapsamı 25. ekranda 19–43 puan fazla gösterdi.
 */
object ScanCoverage {

    data class Tally(val gridHits: Int, val found: Int)

    /** Göstergenin anlamlı olması için gereken en az ekran. */
    const val MIN_SCREENS = 3

    /** Hız sınırının ufku (ekran). */
    const val HORIZON = 12.0

    /** Azalma eğrisine göre tahmini kalan okunmuş kitap (göstergenin dayanağı). */
    private fun curve(tallies: List<Tally>): Double {
        val recent = tallies.takeLast(8)
        if (recent.isEmpty()) return Double.MAX_VALUE
        val perScreen = recent.sumOf { it.found }.toDouble() / recent.size
        val gridPerScreen = recent.sumOf { it.gridHits }.toDouble() / recent.size
        val overall = tallies.sumOf { it.found }.toDouble() / tallies.size
        val x = minOf(1.0, tallies.size / 50.0)
        return maxOf(0.0, 179.0 + 57.8 * x - 194.2 * kotlin.math.sqrt(x) + 5.5 * perScreen - 3.4 * gridPerScreen - 14.4 * overall)
    }

    /** Durma kararı için tahmini kalan: eğri, son 8 ekranın bulma hızıyla sınırlanır. */
    fun remaining(tallies: List<Tally>): Double {
        val recent = tallies.takeLast(8)
        val rate = if (recent.size < 8) Double.MAX_VALUE else HORIZON * (recent.sumOf { it.found } + 0.5) / 8.0
        return minOf(curve(tallies), rate)
    }

    /** Tahmini kapsam yüzdesi (0–100) ya da henüz erken ise null. */
    fun estimate(tallies: List<Tally>): Int? {
        if (tallies.size < MIN_SCREENS) return null
        val found = tallies.sumOf { it.found }
        if (found == 0) return 0
        return (100.0 * found / (found + curve(tallies))).toInt().coerceIn(0, 100)
    }

    /** Durma önerisi: en az 8 ekran ve tahmini kalan okunmuş < 3. */
    fun suggestStop(tallies: List<Tally>): Boolean = tallies.size >= 8 && remaining(tallies) < 3.0
}
