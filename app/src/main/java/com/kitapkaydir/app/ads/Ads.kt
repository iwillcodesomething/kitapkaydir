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
import androidx.compose.runtime.setValue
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
import com.kitapkaydir.app.domain.AdPolicy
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
 * - Yaş bandına göre yapılandırma `domain/AdPolicy` (V8): 13 yaş altında SDK hiç başlamaz; yaş belirtilmemişse
 *   çocuklara yönelik muamele + G + kişiselleştirme yok; 13–17 reşit olmayan etiketi + PG + kişiselleştirme yok.
 * - Yayın sürümünde gerçek reklam birimi tanımlı değilse reklam hiç gösterilmez.
 */
object Ads {

    private val started = AtomicBoolean(false)
    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    val configured: Boolean get() = BuildConfig.ADMOB_BANNER_ID.isNotBlank()

    private var consent: ConsentInformation? = null

    /** Son uygulanan yapılandırma (AdBanner istekleri buna göre kişiselleştirilmemiş işaretlenir). */
    var config: AdPolicy.Config by androidx.compose.runtime.mutableStateOf(AdPolicy.forAge(null))
        private set

    /** Ayarlar'da yaş bandı değişince: yeni istekler yeni yapılandırmayla; 13 yaş altında afiş hemen kalkar. */
    fun updateAge(ageRange: String?) {
        val c = AdPolicy.forAge(ageRange)
        config = c
        if (initialized.get()) runCatching { MobileAds.setRequestConfiguration(requestConfiguration(c)) }
    }

    fun start(activity: Activity, ageRange: String?) {
        val c = AdPolicy.forAge(ageRange)
        config = c
        if (!c.startSdk || !configured || !started.compareAndSet(false, true)) return
        val info = UserMessagingPlatform.getConsentInformation(activity)
        consent = info
        val params = ConsentRequestParameters.Builder()
            .setTagForUnderAgeOfConsent(c.underAgeOfConsent)
            .build()
        info.requestConsentInfoUpdate(
            activity,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                    if (info.canRequestAds()) init(activity, c)
                }
            },
            { /* Onay bilgisi alınamadı: daha önceki onay geçerliyse yine başlat. */
                if (info.canRequestAds()) init(activity, c)
            },
        )
        // Önceki oturumdan onay varsa beklemeden başlat.
        if (info.canRequestAds()) init(activity, c)
    }

    /** AdMob istek yapılandırması (birim testte de doğrulanır). */
    fun requestConfiguration(c: AdPolicy.Config): RequestConfiguration =
        RequestConfiguration.Builder()
            .setMaxAdContentRating(if (c.maxRating == AdPolicy.RATING_G) RequestConfiguration.MAX_AD_CONTENT_RATING_G else RequestConfiguration.MAX_AD_CONTENT_RATING_PG)
            .setTagForChildDirectedTreatment(
                if (c.childDirected) RequestConfiguration.TAG_FOR_CHILD_DIRECTED_TREATMENT_TRUE else RequestConfiguration.TAG_FOR_CHILD_DIRECTED_TREATMENT_UNSPECIFIED,
            )
            .setTagForUnderAgeOfConsent(
                if (c.underAgeOfConsent) RequestConfiguration.TAG_FOR_UNDER_AGE_OF_CONSENT_TRUE else RequestConfiguration.TAG_FOR_UNDER_AGE_OF_CONSENT_UNSPECIFIED,
            )
            .build()

    /** Reklam isteği; kişiselleştirme kapalıysa "npa=1". */
    fun adRequest(c: AdPolicy.Config = config): AdRequest {
        val b = AdRequest.Builder()
        if (c.nonPersonalized) {
            b.addNetworkExtrasBundle(com.google.ads.mediation.admob.AdMobAdapter::class.java, android.os.Bundle().apply { putString("npa", "1") })
        }
        return b.build()
    }

    /** Ayarlar'daki "Reklam gizlilik seçenekleri" bağlantısı gerekli mi (AB kullanıcıları için). */
    fun privacyOptionsRequired(): Boolean =
        consent?.privacyOptionsRequirementStatus == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { }
    }

    private val initialized = AtomicBoolean(false)

    private fun init(context: Context, c: AdPolicy.Config) {
        if (!initialized.compareAndSet(false, true)) return
        MobileAds.setRequestConfiguration(requestConfiguration(c))
        Thread { MobileAds.initialize(context) { _ready.value = true } }.start()
    }
}

/** Liste içi uyarlanabilir afiş; reklam hazır değilse hiç yer kaplamaz. */
@Composable
fun AdBanner(modifier: Modifier = Modifier) {
    if (LocalInspectionMode.current || !Ads.configured || !Ads.config.startSdk) return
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
                    loadAd(Ads.adRequest())
                }
            },
            onRelease = { it.destroy() },
        )
    }
}
