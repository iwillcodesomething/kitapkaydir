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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.kitapkaydir.app.reminder.Reminders

class KitapKaydirApp : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var repository: LibraryRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val prefs = Prefs(this)
        com.kitapkaydir.app.ui.L.override = prefs.settings.value.language
        repository = LibraryRepository(AppDatabase.create(this), prefs)
        appScope.launch(Dispatchers.IO) {
            repository.installCatalog {
                CatalogUpdater.newest(
                    CatalogInstaller.readAsset(this@KitapKaydirApp),
                    CatalogUpdater.readDownloaded(this@KitapKaydirApp),
                )
            }
        }
        CatalogUpdater.schedule(this)
        // Okuma anı veya hatırlatma ayarı değiştikçe hatırlatmayı yeniden kur.
        appScope.launch {
            repository.prefs.settings
                .map { Triple(it.onboarded, it.remindersEnabled, it.momentMinutes) }
                .distinctUntilChanged()
                .collect { Reminders.schedule(this@KitapKaydirApp, repository.prefs.settings.value) }
        }
    }
}
