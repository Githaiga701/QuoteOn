package app.marginalia.reader

import android.app.Application
import android.content.Context
import androidx.room.Room
import app.marginalia.reader.data.LibraryRepository
import app.marginalia.reader.data.catalog.AssetCatalogSource
import app.marginalia.reader.data.catalog.CatalogRepository
import app.marginalia.reader.data.db.MarginaliaDatabase
import app.marginalia.reader.data.prefs.PreferencesRepository
import app.marginalia.reader.data.prefs.userPreferencesStore

/** Manual dependency wiring. Small enough not to need a DI framework yet. */
class AppContainer(context: Context) {
    private val database = Room.databaseBuilder(context, MarginaliaDatabase::class.java, "marginalia.db").build()

    val preferences = PreferencesRepository(context.userPreferencesStore)
    val catalog = CatalogRepository(AssetCatalogSource(context))
    val library = LibraryRepository(database, preferences)
}

class MarginaliaApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
