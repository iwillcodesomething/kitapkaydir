package com.kitapkaydir.app.domain

/**
 * V8: yaş bandına göre reklam yapılandırması (saf Kotlin; `ads/Ads.kt` bunu AdMob ayarlarına çevirir).
 *
 * - 13 yaş altı: reklam SDK'sı hiç başlatılmaz (istek 0; çocuk bayrağı ayrıca açık tutulur).
 * - Yaş belirtilmemiş: çocuklara yönelik muamele, içerik sınırı G, kişiselleştirme kapalı (güvenli varsayılan).
 * - 13–17: reşit olmayan etiketi, içerik sınırı PG, kişiselleştirme kapalı.
 * - 18+: içerik sınırı PG; kişiselleştirme yalnızca Google UMP onayı izin verirse (onay yoksa SDK başlamaz).
 */
object AdPolicy {
    const val RATING_G = "G"
    const val RATING_PG = "PG"

    data class Config(
        val startSdk: Boolean,
        val childDirected: Boolean,
        val underAgeOfConsent: Boolean,
        val maxRating: String,
        /** true: her istekte kişiselleştirilmemiş reklam ("npa=1"). */
        val nonPersonalized: Boolean,
    )

    fun forAge(ageRange: String?): Config = when (Ages.band(ageRange)) {
        Ages.Band.CHILD -> Config(startSdk = false, childDirected = true, underAgeOfConsent = true, maxRating = RATING_G, nonPersonalized = true)
        Ages.Band.UNKNOWN -> Config(startSdk = true, childDirected = true, underAgeOfConsent = true, maxRating = RATING_G, nonPersonalized = true)
        Ages.Band.TEEN -> Config(startSdk = true, childDirected = false, underAgeOfConsent = true, maxRating = RATING_PG, nonPersonalized = true)
        Ages.Band.ADULT -> Config(startSdk = true, childDirected = false, underAgeOfConsent = false, maxRating = RATING_PG, nonPersonalized = false)
    }
}
