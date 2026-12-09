package com.kitapkaydir.app.ads

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.kitapkaydir.app.BuildConfig
import com.kitapkaydir.app.ui.L
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Reklamlar (Faz 4c). Kararlar:
 * - Yalnızca Önerilenler ve Kütüphanem listelerinde, liste içinde tek bir afiş. Okuma oturumu, Bugün ve seri
 *   ekranlarında asla reklam yok. Keşfet'te de yok: kaydırma hareketi yanlışlıkla tıklamaya yol açabilir
 *   (AdMob politikası).
 * - Önce Google UMP onay formu (AB/İngiltere'de zorunlu), onay izin verirse SDK başlatılır.
 * - 13–17 yaş aralığı seçildiyse reklam içerik sınırı "T" ve reşit olmayan etiketi uygulanır.
 * - 7–12 yaş aralığında reklam hiç başlatılmaz (MainActivity; V2 çocuk güvenliği).
 * - Yayın sürümünde gerçek reklam birimi tanımlı değilse reklam hiç gösterilmez.
 */
object Ads {

    private val started = AtomicBoolean(false)
    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    val configured: Boolean get() = BuildConfig.ADMOB_BANNER_ID.isNotBlank()

    private var consent: ConsentInformation? = null

    fun start(activity: Activity, teen: Boolean) {
        if (!configured || !started.compareAndSet(false, true)) return
        val info = UserMessagingPlatform.getConsentInformation(activity)
        consent = info
        val params = ConsentRequestParameters.Builder()
            .setTagForUnderAgeOfConsent(teen)
            .build()
        info.requestConsentInfoUpdate(
            activity,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                    if (info.canRequestAds()) init(activity, teen)
                }
            },
            { /* Onay bilgisi alınamadı: daha önceki onay geçerliyse yine başlat. */
                if (info.canRequestAds()) init(activity, teen)
            },
        )
        // Önceki oturumdan onay varsa beklemeden başlat.
        if (info.canRequestAds()) init(activity, teen)
    }

    /** Ayarlar'daki "Reklam gizlilik seçenekleri" bağlantısı gerekli mi (AB kullanıcıları için). */
    fun privacyOptionsRequired(): Boolean =
        consent?.privacyOptionsRequirementStatus == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { }
    }

    private val initialized = AtomicBoolean(false)

    private fun init(context: Context, teen: Boolean) {
        if (!initialized.compareAndSet(false, true)) return
        val config = RequestConfiguration.Builder()
            .setMaxAdContentRating(if (teen) RequestConfiguration.MAX_AD_CONTENT_RATING_T else RequestConfiguration.MAX_AD_CONTENT_RATING_PG)
            .setTagForUnderAgeOfConsent(
                if (teen) RequestConfiguration.TAG_FOR_UNDER_AGE_OF_CONSENT_TRUE else RequestConfiguration.TAG_FOR_UNDER_AGE_OF_CONSENT_UNSPECIFIED,
            )
            .build()
        MobileAds.setRequestConfiguration(config)
        Thread { MobileAds.initialize(context) { _ready.value = true } }.start()
    }
}

/** Liste içi uyarlanabilir afiş; reklam hazır değilse hiç yer kaplamaz. */
@Composable
fun AdBanner(modifier: Modifier = Modifier) {
    if (LocalInspectionMode.current || !Ads.configured) return
    val ready by Ads.ready.collectAsState()
    if (!ready) return
    val width = LocalConfiguration.current.screenWidthDp - 40
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text(
            L.t("Reklam", "Ad"),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { ctx ->
                AdView(ctx).apply {
                    setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(ctx, width))
                    adUnitId = BuildConfig.ADMOB_BANNER_ID
                    loadAd(AdRequest.Builder().build())
                }
            },
            onRelease = { it.destroy() },
        )
    }
}
