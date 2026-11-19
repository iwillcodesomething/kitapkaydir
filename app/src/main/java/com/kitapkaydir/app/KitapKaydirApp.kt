package com.kitapkaydir.app

import android.app.Application
import com.kitapkaydir.app.data.AppDatabase
import com.kitapkaydir.app.data.CatalogInstaller
import com.kitapkaydir.app.data.LibraryRepository
import com.kitapkaydir.app.data.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class KitapKaydirApp : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var repository: LibraryRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = LibraryRepository(AppDatabase.create(this), Prefs(this))
        appScope.launch(Dispatchers.IO) {
            repository.installCatalog { CatalogInstaller.readAsset(this@KitapKaydirApp) }
        }
    }
}
