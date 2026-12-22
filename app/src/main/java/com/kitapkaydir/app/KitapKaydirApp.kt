package com.kitapkaydir.app

import android.app.Application
import com.kitapkaydir.app.data.AppDatabase
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.data.CatalogUpdater
import com.kitapkaydir.app.data.LibraryRepository
import com.kitapkaydir.app.data.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.kitapkaydir.app.reminder.Reminders

@OptIn(kotlinx.coroutines.FlowPreview::class)
class KitapKaydirApp : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var repository: LibraryRepository
        private set

    override fun onCreate() {
        super.onCreate()
        // V9.4: hata ayıklama derlemesinde ana iş parçacığındaki disk/ağ erişimi ve kapatılmayan kaynaklar günlüğe
        // düşer (logcat "StrictMode"); yayın derlemesinde kapalı.
        if (BuildConfig.DEBUG) {
            android.os.StrictMode.setThreadPolicy(
                android.os.StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites().detectNetwork().penaltyLog().build(),
            )
            android.os.StrictMode.setVmPolicy(
                android.os.StrictMode.VmPolicy.Builder().detectLeakedClosableObjects().detectLeakedSqlLiteObjects().penaltyLog().build(),
            )
        }
        val prefs = Prefs(this)
        com.kitapkaydir.app.ui.L.override = prefs.settings.value.language
        repository = LibraryRepository(
            AppDatabase.create(this), prefs,
            backupDir = java.io.File(filesDir, com.kitapkaydir.app.data.LocalBackups.DIR),
        )
        appScope.launch(Dispatchers.IO) {
            repository.installCatalog {
                CatalogUpdater.newest(
                    CatalogInstaller.readAsset(this@KitapKaydirApp),
                    CatalogUpdater.readDownloaded(this@KitapKaydirApp),
                )
            }
        }
        CatalogUpdater.schedule(this)
        // V9: yerel çökme günlüğü (cihazda kalır); Firebase çökme raporu yalnızca kullanıcı açarsa.
        com.kitapkaydir.app.diag.CrashLog.install(this)
        appScope.launch {
            repository.prefs.settings
                .map { it.crashReports && !com.kitapkaydir.app.domain.Ages.isChild(it.ageRange) }
                .distinctUntilChanged()
                .collect { com.kitapkaydir.app.cloud.Cloud.initCrashReporting(this@KitapKaydirApp, it) }
        }
        com.kitapkaydir.app.cloud.CoReading.loadLocal(this)
        // Anonim katkı onayı değiştikçe buluttaki listeyi güncelle ya da sil.
        appScope.launch {
            repository.prefs.settings
                .map { it.dataConsent to com.kitapkaydir.app.domain.Ages.isChild(it.ageRange) }
                .distinctUntilChanged()
                .collect { runCatching { com.kitapkaydir.app.cloud.CoReading.sync(this@KitapKaydirApp, repository) } }
        }
        // Okuma anı, yaş, hatırlatma ayarı ya da oturumlar değiştikçe hatırlatmayı yeniden kur (V3: medyan saat).
        appScope.launch {
            combine(
                repository.prefs.settings.map { listOf(it.onboarded, it.remindersEnabled, it.momentMinutes, it.ageRange) }.distinctUntilChanged(),
                repository.sessions.map { it.size }.distinctUntilChanged(),
            ) { a, b -> a to b }
                .collect { runCatching { Reminders.schedule(this@KitapKaydirApp, repository) } }
        }
        // V3: widget'lar oturum, kitap durumu ve hedef değişince güncellenir; gece yarısı işi günü çevirir.
        appScope.launch {
            combine(repository.sessions, repository.userBooks, repository.prefs.dailyGoal, repository.prefs.weeklyGoal) { s, u, d, w ->
                listOf(s.size, s.firstOrNull()?.id, u.hashCode(), d, w)
            }
                .distinctUntilChanged()
                .debounce(500)
                .collect { com.kitapkaydir.app.widget.Widgets.refresh(this@KitapKaydirApp) }
        }
        runCatching { com.kitapkaydir.app.widget.MidnightWorker.schedule(this) }
        // V5: kayıtlar değiştikçe (5 sn sakin kaldıktan sonra) bugünün yerel yedeği güncellenir; boşsa yazılmaz.
        appScope.launch(Dispatchers.IO) {
            combine(repository.sessions, repository.userBooks, repository.libraryChanges) { s, u, l -> listOf(s.size, s.firstOrNull()?.id, u.hashCode(), l) }
                .distinctUntilChanged()
                .debounce(5_000)
                .collect { runCatching { repository.backupIfChanged() } }
        }
    }
}
