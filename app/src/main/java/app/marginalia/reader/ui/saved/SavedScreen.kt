package app.marginalia.reader.ui.saved

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.marginalia.reader.data.LibraryRepository
import app.marginalia.reader.data.catalog.CatalogRepository
import app.marginalia.reader.domain.CatalogSearch
import app.marginalia.reader.domain.model.Catalog
import app.marginalia.reader.domain.model.Quote
import app.marginalia.reader.domain.model.QuoteState
import app.marginalia.reader.ui.appViewModel
import app.marginalia.reader.ui.components.EmptyState
import app.marginalia.reader.ui.components.LoadingBox
import app.marginalia.reader.ui.components.QuoteCard
import app.marginalia.reader.ui.components.ScreenScaffold
import app.marginalia.reader.ui.components.shareQuote
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SavedSort(val label: String) { RECENT("Recently saved"), AUTHOR("Author"), THEME("Theme") }

data class SavedUiState(
    val loading: Boolean = true,
    val items: List<Quote> = emptyList(),
    val totalSaved: Int = 0,
    val states: Map<String, QuoteState> = emptyMap(),
    val sort: SavedSort = SavedSort.RECENT,
    val filter: String = "",
)

class SavedViewModel(catalog: CatalogRepository, private val library: LibraryRepository) : ViewModel() {
    private val sort = MutableStateFlow(SavedSort.RECENT)
    private val filter = MutableStateFlow("")

    val uiState: StateFlow<SavedUiState> = combine(
        catalog.catalogFlow.onStart<Catalog?> { emit(null) },
        library.quoteStates,
        sort,
        filter,
    ) { cat, states, sort, filter ->
        if (cat == null) return@combine SavedUiState()
        val saved = states.values.filter { it.saved }.mapNotNull { s -> cat.quotesById[s.quoteId]?.let { it to s } }
        val filtered = saved.filter { (q, _) -> CatalogSearch.matches(filter, CatalogSearch.quoteFields(q)) }
        val sorted = when (sort) {
            SavedSort.RECENT -> filtered.sortedByDescending { it.second.savedAt ?: 0L }
            SavedSort.AUTHOR -> filtered.sortedWith(compareBy({ it.first.author.sortName }, { it.first.text }))
            SavedSort.THEME -> filtered.sortedWith(compareBy({ it.first.themes.firstOrNull()?.name ?: "￿" }, { it.first.author.sortName }))
        }
        SavedUiState(false, sorted.map { it.first }, saved.size, states, sort, filter)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SavedUiState())

    fun setSort(value: SavedSort) {
        sort.value = value
    }

    fun setFilter(value: String) {
        filter.value = value
    }

    fun toggleSave(id: String) {
        viewModelScope.launch { library.toggleSave(id) }
    }

    fun toggleLike(id: String) {
        viewModelScope.launch { library.toggleLike(id) }
    }
}

@Composable
fun SavedScreen(onOpenQuote: (String) -> Unit) {
    val vm = appViewModel { SavedViewModel(it.catalog, it.library) }
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var menuOpen by remember { mutableStateOf(false) }

    ScreenScaffold(
        title = "Saved",
        snackbarHostState = snackbar,
        actions = {
            if (state.totalSaved > 0) {
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort saved quotes")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        SavedSort.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                onClick = {
                                    vm.setSort(option)
                                    menuOpen = false
                                },
                                trailingIcon = if (option == state.sort) {
                                    { Icon(Icons.Filled.Check, contentDescription = "Selected") }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        when {
            state.loading -> LoadingBox(Modifier.padding(padding))
            state.totalSaved == 0 -> EmptyState(
                title = "Nothing saved yet",
                message = "Tap the bookmark on any quote to keep it here. Saved quotes stay private, on this device.",
                modifier = Modifier.padding(padding),
            )
            else -> Column(Modifier.padding(padding).fillMaxSize()) {
                OutlinedTextField(
                    value = state.filter,
                    onValueChange = vm::setFilter,
                    placeholder = { Text("Search your saved quotes") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.filter.isNotEmpty()) {
                            IconButton(onClick = { vm.setFilter("") }) { Icon(Icons.Outlined.Close, contentDescription = "Clear search") }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )
                if (state.items.isEmpty()) {
                    Text(
                        "No saved quotes match “${state.filter}”.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                }
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(state.items, key = { it.id }) { quote ->
                        val qs = state.states[quote.id]
                        QuoteCard(
                            quote = quote,
                            liked = qs?.liked == true,
                            saved = qs?.saved == true,
                            onOpen = { onOpenQuote(quote.id) },
                            onLike = { vm.toggleLike(quote.id) },
                            onSave = {
                                vm.toggleSave(quote.id)
                                scope.launch {
                                    val result = snackbar.showSnackbar("Removed from saved", actionLabel = "Undo")
                                    if (result == SnackbarResult.ActionPerformed) vm.toggleSave(quote.id)
                                }
                            },
                            onShare = { shareQuote(context, quote) },
                        )
                    }
                }
            }
        }
    }
}
