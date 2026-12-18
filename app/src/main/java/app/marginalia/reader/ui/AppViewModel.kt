package app.marginalia.reader.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.marginalia.reader.AppContainer
import app.marginalia.reader.MarginaliaApp
import app.marginalia.reader.data.catalog.CatalogRepository
import app.marginalia.reader.data.prefs.PreferencesRepository
import app.marginalia.reader.domain.model.Catalog
import app.marginalia.reader.domain.model.UserPreferences
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Creates a ViewModel scoped to the current navigation entry, wired from the app container. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(crossinline create: (AppContainer) -> VM): VM {
    val app = LocalContext.current.applicationContext as MarginaliaApp
    return viewModel(factory = viewModelFactory { initializer { create(app.container) } })
}

/** Shared by browse screens (Explore, author, theme, collection) that read the catalog and edit follows. */
class CatalogViewModel(catalog: CatalogRepository, private val preferences: PreferencesRepository) : ViewModel() {
    val catalog: StateFlow<Catalog?> = catalog.catalogFlow.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val prefs: StateFlow<UserPreferences?> = preferences.preferences.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun updatePrefs(transform: (UserPreferences) -> UserPreferences) {
        viewModelScope.launch { preferences.update(transform) }
    }
}
