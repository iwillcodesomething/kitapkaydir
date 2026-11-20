package com.kitapkaydir.app.cloud

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.firestore.FirebaseFirestore
import com.kitapkaydir.app.BuildConfig
import kotlinx.coroutines.tasks.await

/**
 * Firebase erişim kapısı (Faz 4c).
 *
 * Firebase yalnızca app/google-services.json ile derlenmişse kullanılır. Hesap açma ekranı yoktur:
 * gruplar ve anonim katkı için cihaza özel, adsız bir Firebase kimliği (anonim oturum) yeterlidir.
 * Okuma geçmişinin tamamı yine yalnızca telefonda durur.
 */
object Cloud {

    fun available(context: Context): Boolean =
        BuildConfig.HAS_FIREBASE && runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

    val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()

    /** Anonim kimliği döndürür; yoksa oluşturur. */
    suspend fun uid(): String {
        val auth = FirebaseAuth.getInstance()
        auth.currentUser?.let { return it.uid }
        return auth.signInAnonymously().await().user?.uid ?: error("Kimlik oluşturulamadı")
    }

    fun currentUid(): String? = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()

    /** Çökme raporları yalnızca yayın sürümünde ve Firebase varsa toplanır. */
    fun initCrashReporting(context: Context) {
        if (!available(context)) return
        runCatching { FirebaseCrashlytics.getInstance().setCrashlyticsCollectionEnabled(!BuildConfig.DEBUG) }
    }

    /** Hesabı ve buluttaki tüm izleri siler: anonim katkı belgesi, grup üyelikleri, kimlik. */
    suspend fun deleteEverything() {
        val uid = currentUid() ?: return
        runCatching { CoReading.delete(uid) }
        runCatching { Groups.leaveAll(uid) }
        runCatching { FirebaseAuth.getInstance().currentUser?.delete()?.await() }
        runCatching { FirebaseAuth.getInstance().signOut() }
    }
}
