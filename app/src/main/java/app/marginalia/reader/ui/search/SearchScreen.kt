package app.marginalia.reader.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.marginalia.reader.data.catalog.CatalogRepository
import app.marginalia.reader.data.prefs.PreferencesRepository
import app.marginalia.reader.domain.CatalogSearch
import app.marginalia.reader.domain.QuoteFormatter
import app.marginalia.reader.domain.SearchResults
import app.marginalia.reader.domain.model.Catalog
import app.marginalia.reader.domain.model.Tag
import app.marginalia.reader.ui.appViewModel
import app.marginalia.reader.ui.components.QuoteRow
import app.marginalia.reader.ui.components.SectionHeader
import app.marginalia.reader.ui.components.TagChips
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val catalog: Catalog? = null,
    val results: SearchResults = SearchResults(),
    val recent: List<String> = emptyList(),
)

class SearchViewModel(catalog: CatalogRepository, private val preferences: PreferencesRepository) : ViewModel() {
    private val query = MutableStateFlow("")

    val uiState: StateFlow<SearchUiState> = combine(
        catalog.catalogFlow.onStart<Catalog?> { emit(null) },
        query,
        preferences.preferences,
    ) { cat, q, prefs ->
        SearchUiState(
            query = q,
            catalog = cat,
            results = cat?.let { CatalogSearch.search(it, q) } ?: SearchResults(),
            recent = prefs.recentSearches,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    fun setQuery(value: String) {
        query.value = value
    }

    /** Recent searches are kept on the device only, and only when the reader submits a search. */
    fun submit() {
        val q = query.value.trim()
        if (q.isEmpty()) return
        viewModelScope.launch {
            preferences.update { p ->
                p.copy(recentSearches = (listOf(q) + p.recentSearches.filterNot { it.equals(q, ignoreCase = true) }).take(8))
            }
        }
    }

    fun clearRecent() {
        viewModelScope.launch { preferences.update { it.copy(recentSearches = emptyList()) } }
    }
}

@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenQuote: (String) -> Unit,
    onOpenAuthor: (String) -> Unit,
    onOpenTag: (Tag) -> Unit,
) {
    val vm = appViewModel { SearchViewModel(it.catalog, it.preferences) }
    val state by vm.uiState.collectAsStateWithLifecycle()
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                TextField(
                    value = state.query,
                    onValueChange = vm::setQuery,
                    placeholder = { Text("Authors, works, themes, lines") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        vm.submit()
                        focusManager.clearFocus()
                    }),
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { vm.setQuery("") }) { Icon(Icons.Outlined.Close, contentDescription = "Clear search") }
                        }
                    },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                    ),
                    modifier = Modifier.weight(1f).focusRequester(focusRequester),
                )
            }

            val cat = state.catalog
            LazyColumn(Modifier.fillMaxSize().imePadding()) {
                when {
                    cat == null -> Unit
                    CatalogSearch.normalize(state.query).isEmpty() -> recentSearches(state.recent, vm::setQuery, vm::clearRecent)
                    state.results.isEmpty -> item {
                        Column(Modifier.padding(16.dp)) {
                            Text("No matches for “${state.query.trim()}”", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Try an author's surname, a single word from the line, or browse a theme instead.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(12.dp))
                            TagChips(cat.themes.take(8), onClick = onOpenTag)
                        }
                    }
                    else -> {
                        val r = state.results
                        if (r.authors.isNotEmpty()) {
                            item { SectionHeader("Authors") }
                            items(r.authors, key = { "a-" + it.id }) { a ->
                                val dates = QuoteFormatter.lifeDates(a)
                                ListItem(
                                    headlineContent = { Text(a.displayName) },
                                    supportingContent = { if (dates != null) Text(dates) },
                                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
                                    modifier = Modifier.clickable { onOpenAuthor(a.id) },
                                )
                            }
                        }
                        if (r.tags.isNotEmpty()) {
                            item {
                                SectionHeader("Themes and moods")
                                TagChips(r.tags, onClick = onOpenTag, modifier = Modifier.padding(horizontal = 16.dp))
                            }
                        }
                        if (r.works.isNotEmpty()) {
                            item { SectionHeader("Works") }
                            items(r.works, key = { "w-" + it.id }) { w ->
                                val authorName = cat.authorsById[w.authorId]?.displayName.orEmpty()
                                ListItem(
                                    headlineContent = { Text(w.title) },
                                    supportingContent = { Text(authorName) },
                                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
                                    modifier = Modifier.clickable { onOpenAuthor(w.authorId) },
                                )
                            }
                        }
                        if (r.quotes.isNotEmpty()) {
                            item { SectionHeader("Quotes") }
                            items(r.quotes, key = { "q-" + it.id }) { q -> QuoteRow(q, onClick = { onOpenQuote(q.id) }) }
                        }
                    }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.recentSearches(
    recent: List<String>,
    onPick: (String) -> Unit,
    onClear: () -> Unit,
) {
    if (recent.isEmpty()) {
        item {
            Text(
                "Search by author, work, theme, or any word from a quote.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
        return
    }
    item {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SectionHeader("Recent searches", Modifier.weight(1f))
            TextButton(onClick = onClear, modifier = Modifier.padding(end = 8.dp)) { Text("Clear") }
        }
    }
    items(recent, key = { "r-$it" }) { term ->
        ListItem(
            headlineContent = { Text(term) },
            leadingContent = { Icon(Icons.Outlined.History, contentDescription = null) },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
            modifier = Modifier.clickable { onPick(term) },
        )
    }
}
