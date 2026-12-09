package com.kitapkaydir.habit

import java.time.LocalDate
import java.time.LocalTime

/**
 * V3 ölçüt 1 ve 2'nin ortak 60 günlük senaryoları. 5 Ocak 2026 pazartesidir; gün 0 = başlangıç.
 * Her senaryoda okuma günleri, okuma saati ve beklenen seri değerleri (gün gün) elle yazılmıştır.
 * Beklenen değerler motorun çıktısından kopyalanmadı; senaryonun kurallarından türetildi (açıklamalar satır içinde).
 */
data class Scenario60(
    val key: String,
    val title: String,
    val weeklyGoal: Int,
    /** Gün indeksi -> o gün okuma saati (okunmadıysa null). */
    val readAt: (Int) -> LocalTime?,
    val fallbackMinutes: Int,
    val child: Boolean,
    val ageLabel: String,
    val expectedStreak: List<Int>,
    val expectedRestUsed: Int,
)

object Scenarios60 {
    val START: LocalDate = LocalDate.of(2026, 1, 5)
    const val DAYS = 60

    fun date(day: Int): LocalDate = START.plusDays(day.toLong())

    /** (değer, gün sayısı) parçalarından gün gün liste. */
    fun seg(vararg parts: Pair<Int, Int>): List<Int> = parts.flatMap { (v, n) -> List(n) { v } }

    private fun weekday(day: Int) = day % 7 // 0 = pazartesi

    /**
     * 1) Düzenli: hedef 5, her hafta pazartesi–cuma 21:00'de okur.
     * Haftanın 5. okuması cuma; seri cuma günü bir artar. 8. haftanın (gün 56–59) yalnızca 4 günü vardır.
     */
    val regular = Scenario60(
        key = "duzenli",
        title = "Düzenli (hft içi her gün, 21:00)",
        weeklyGoal = 5,
        readAt = { d -> if (weekday(d) <= 4) LocalTime.of(21, 0) else null },
        fallbackMinutes = 21 * 60,
        child = false,
        ageLabel = "18+",
        expectedStreak = seg(
            0 to 4, 1 to 3, 1 to 4, 2 to 3, 2 to 4, 3 to 3, 3 to 4, 4 to 3,
            4 to 4, 5 to 3, 5 to 4, 6 to 3, 6 to 4, 7 to 3, 7 to 4, 8 to 3,
            8 to 4,
        ),
        expectedRestUsed = 0,
    )

    /**
     * 2) Aralıklı (7–12 yaş): hedef 4. Çift haftalar pzt–cuma (5 gün), tek haftalar pzt–çar (3 gün).
     * Pazartesi ve çarşamba 16:00'da (okul sonrası), diğer günler 19:30'da okur.
     * Çift haftada 4. okuma perşembe → seri perşembe artar. Tek haftada 3 < 4: hafta içinde artmaz;
     * hafta kapanınca 1 eksik dinlenme günüyle kapatılır (7 okuma gününde 1 kazanılır):
     * okuma sayacı 8 → 1 hak, 16 → 2, 24 → 3, 32 → 4; her tek hafta tam bir hak tüketir.
     */
    val intermittent = Scenario60(
        key = "aralikli",
        title = "Aralıklı (5 gün / 3 gün dönüşümlü, 7–12 yaş)",
        weeklyGoal = 4,
        readAt = { d ->
            val week = d / 7
            val wd = weekday(d)
            val reads = if (week % 2 == 0) wd <= 4 else wd <= 2
            when {
                !reads -> null
                wd == 0 || wd == 2 -> LocalTime.of(16, 0)
                else -> LocalTime.of(19, 30)
            }
        },
        fallbackMinutes = 19 * 60,
        child = true,
        ageLabel = "7–12",
        expectedStreak = seg(
            0 to 3, 1 to 4, // hafta 0
            1 to 7, // hafta 1 (3 gün)
            2 to 3, 3 to 4, // hafta 2
            3 to 7, // hafta 3
            4 to 3, 5 to 4, // hafta 4
            5 to 7, // hafta 5
            6 to 3, 7 to 4, // hafta 6
            7 to 7, // hafta 7
            8 to 3, 9 to 1, // hafta 8: gün 56–59, 4. okuma perşembe (gün 59)
        ),
        expectedRestUsed = 4,
    )

    /**
     * 3) Bırakıp dönen (13–17 yaş): hedef 5. Hafta 0–2 pzt–cuma 22:30'da okur, hafta 3–4 hiç okumaz,
     * hafta 5'ten itibaren yeniden pzt–cuma. 15 okumayla 2 dinlenme hakkı birikir; hafta 3'ün 5 günlük
     * eksiğini kapatamaz → hafta 4 başında seri 0. Dönüşte seri cuma günleri yeniden artar.
     */
    val dropout = Scenario60(
        key = "birakip-donen",
        title = "Bırakıp dönen (2 hafta ara, 13–17 yaş, 22:30)",
        weeklyGoal = 5,
        readAt = { d ->
            val week = d / 7
            if ((week <= 2 || week >= 5) && weekday(d) <= 4) LocalTime.of(22, 30) else null
        },
        fallbackMinutes = 22 * 60 + 30,
        child = false,
        ageLabel = "13–17",
        expectedStreak = seg(
            0 to 4, 1 to 3, 1 to 4, 2 to 3, 2 to 4, 3 to 3, // hafta 0–2
            3 to 7, // hafta 3: süren hafta seriyi kırmaz
            0 to 7, // hafta 4: hafta 3 kapandı, kırıldı
            0 to 4, 1 to 3, 1 to 4, 2 to 3, 2 to 4, 3 to 3, // hafta 5–7
            3 to 4, // hafta 8 (4 gün < 5)
        ),
        expectedRestUsed = 0,
    )

    /**
     * 4) Tatil: hedef 5, sabah 07:00 okuru. Hafta 0–2 her gün (21 okuma → 2 hak, en fazla 2 birikir),
     * hafta 3'te pzt–çar okur, perşembeden salıya 6 gün tatil (gün 24–29), çarşambadan (gün 30) itibaren her gün.
     * Hafta 3'ün 2 günlük eksiği 2 dinlenme hakkıyla kapanır → seri korunur.
     * Hafta 4: çar–paz 5 okuma, 5. okuma pazar (gün 34).
     */
    val holiday = Scenario60(
        key = "tatil",
        title = "Tatil (6 günlük ara, sabah okuru 07:00)",
        weeklyGoal = 5,
        readAt = { d -> if (d <= 23 || d >= 30) LocalTime.of(7, 0) else null },
        fallbackMinutes = 7 * 60 + 30,
        child = false,
        ageLabel = "18+",
        expectedStreak = seg(
            0 to 4, 1 to 3, 1 to 4, 2 to 3, 2 to 4, 3 to 3, // hafta 0–2
            3 to 7, // hafta 3 (3 okuma, süren hafta)
            4 to 6, 5 to 1, // hafta 4: hafta 3 dinlenme günüyle kapandı; 5. okuma pazar
            5 to 4, 6 to 3, 6 to 4, 7 to 3, 7 to 4, 8 to 3, // hafta 5–7
            8 to 4, // hafta 8
        ),
        expectedRestUsed = 2,
    )

    val all = listOf(regular, intermittent, dropout, holiday)

    fun readingDaysUpTo(s: Scenario60, day: Int): Set<LocalDate> =
        (0..day).filter { s.readAt(it) != null }.map { date(it) }.toSet()
}
