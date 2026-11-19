package com.kitapkaydir.app.ui

import java.util.Locale

/**
 * Hafif iki dilli metin yardımcısı (Yönerge v2, 1: Türkçe öncelikli, İngilizce destekli).
 *
 * Türkçe ve İngilizce metin aynı satırda durur; böylece iki dil birbirinden kopmaz.
 * Cihaz dili Türkçe ise Türkçe, değilse İngilizce gösterilir; Ayarlar'dan elle seçilebilir.
 */
object L {
    /** null: cihaz dili; "tr" ya da "en": kullanıcının seçimi. */
    @Volatile
    var override: String? = null

    val isTurkish: Boolean
        get() = (override ?: Locale.getDefault().language) == "tr"

    val locale: Locale
        get() = if (isTurkish) Locale.forLanguageTag("tr") else Locale.ENGLISH

    fun t(tr: String, en: String): String = if (isTurkish) tr else en
}
