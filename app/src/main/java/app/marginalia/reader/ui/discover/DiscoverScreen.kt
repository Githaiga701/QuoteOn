package app.marginalia.reader.ui.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.marginalia.reader.data.LibraryRepository
import app.marginalia.reader.data.catalog.CatalogRepository
import app.marginalia.reader.data.prefs.PreferencesRepository
import app.marginalia.reader.domain.model.QuoteState
import app.marginalia.reader.domain.model.rankingInputs
import app.marginalia.reader.domain.recommend.FeedRanker
import app.marginalia.reader.domain.recommend.FeedSignals
import app.marginalia.reader.domain.recommend.RankedQuote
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

enum class FeedMode(val label: String) { FOR_YOU("For you"), FOLLOWING("Following") }

private const val PAGE_SIZE = 10

data class DiscoverUiState(
    val loading: Boolean = true,
    val error: Boolean = false,
    val mode: FeedMode = FeedMode.FOR_YOU,
    val items: List<RankedQuote> = emptyList(),
    val visibleCount: Int = PAGE_SIZE,
    val hasFollows: Boolean = false,
    val states: Map<String, QuoteState> = emptyMap(),
) {
    val visible: List<RankedQuote> get() = items.take(visibleCount)
    val hasMore: Boolean get() = visibleCount < items.size
}

class DiscoverViewModel(
    private val catalog: CatalogRepository,
    private val preferences: PreferencesRepository,
    private val library: LibraryRepository,
) : ViewModel() {
    private val feed = MutableStateFlow(DiscoverUiState())
    val uiState: StateFlow<DiscoverUiState> = combine(feed, library.quoteStates) { f, states -> f.copy(states = states) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DiscoverUiState())

    private var seed = System.currentTimeMillis()
    private val viewedThisSession = mutableSetOf<String>()
    private var lastRemoved: Pair<Int, RankedQuote>? = null

    init {
        // Re-rank when follows, filters or personalization settings change; appearance changes are ignored.
        viewModelScope.launch {
            preferences.preferences.map { it.rankingInputs() }.distinctUntilChanged().collect { rerank(resetPaging = false) }
        }
    }

    private suspend fun rerank(resetPaging: Boolean) {
        val result = runCatching {
            val cat = catalog.catalog()
            val prefs = preferences.preferences.first()
            val states = library.quoteStates.first().values
            val signals = FeedSignals(
                prefs = prefs,
                liked = states.filter { it.liked }.map { it.quoteId }.toSet(),
                saved = states.filter { it.saved }.map { it.quoteId }.toSet(),
                lessLikeThis = states.filter { it.lessLikeThis }.map { it.quoteId }.toSet(),
                recentlySeen = library.recentViews(),
            )
            val ranked = FeedRanker.rank(cat, signals, seed, followingOnly = feed.value.mode == FeedMode.FOLLOWING)
            ranked to (prefs.followedAuthors.isNotEmpty() || prefs.followedThemes.isNotEmpty())
        }
        feed.update { current ->
            result.fold(
                onSuccess = { (ranked, hasFollows) ->
                    current.copy(
                        loading = false,
                        error = false,
                        items = ranked,
                        hasFollows = hasFollows,
                        visibleCount = if (resetPaging) PAGE_SIZE else max(current.visibleCount, PAGE_SIZE),
                    )
                },
                onFailure = { current.copy(loading = false, error = true) },
            )
        }
    }

    fun refresh() {
        seed = System.currentTimeMillis()
        feed.update { it.copy(loading = true) }
        viewModelScope.launch { rerank(resetPaging = true) }
    }

    fun setMode(mode: FeedMode) {
        if (mode == feed.value.mode) return
        feed.update { it.copy(mode = mode, loading = true) }
        viewModelScope.launch { rerank(resetPaging = true) }
    }

    fun loadMore() = feed.update { it.copy(visibleCount = min(it.visibleCount + PAGE_SIZE, it.items.size)) }

    fun onViewed(quoteId: String) {
        if (viewedThisSession.add(quoteId)) viewModelScope.launch { library.recordView(quoteId) }
    }

    fun toggleLike(quoteId: String) {
        viewModelScope.launch { library.toggleLike(quoteId) }
    }

    fun toggleSave(quoteId: String) {
        viewModelScope.launch { library.toggleSave(quoteId) }
    }

    fun lessLikeThis(quoteId: String) {
        val index = feed.value.items.indexOfFirst { it.quote.id == quoteId }
        if (index < 0) return
        lastRemoved = index to feed.value.items[index]
        feed.update { it.copy(items = it.items.filterNot { r -> r.quote.id == quoteId }) }
        viewModelScope.launch { library.setLessLikeThis(quoteId, true) }
    }

    fun undoLessLike() {
        val (index, item) = lastRemoved ?: return
        lastRemoved = null
        feed.update { it.copy(items = it.items.toMutableList().apply { add(min(index, size), item) }) }
        viewModelScope.launch { library.setLessLikeThis(item.quote.id, false) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(onOpenQuote: (String) -> Unit, onSearch: () -> Unit) {
    val vm = appViewModel { DiscoverViewModel(it.catalog, it.preferences, it.library) }
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    ScreenScaffold(
        title = "Marginalia",
        titleSerif = true,
        snackbarHostState = snackbar,
        actions = {
            IconButton(onClick = onSearch) { Icon(Icons.Outlined.Search, contentDescription = "Search") }
            IconButton(onClick = vm::refresh) { Icon(Icons.Outlined.Refresh, contentDescription = "New selection") }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                FeedMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = state.mode == mode,
                        onClick = { vm.setMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index, FeedMode.entries.size),
                    ) { Text(mode.label) }
                }
            }
            when {
                state.loading -> LoadingBox()
                state.error -> EmptyState(
                    title = "Couldn't load quotes",
                    message = "Something went wrong while preparing your feed.",
                    actionLabel = "Try again",
                    onAction = vm::refresh,
                )
                state.items.isEmpty() && state.mode == FeedMode.FOLLOWING -> EmptyState(
                    title = if (state.hasFollows) "Nothing here right now" else "You're not following anything yet",
                    message = if (state.hasFollows) {
                        "Your followed authors and themes have no other quotes to show. Check hidden items in Profile."
                    } else {
                        "Follow authors or themes from Explore, and their quotes will appear here."
                    },
                )
                state.items.isEmpty() -> EmptyState(
                    title = "Nothing to show",
                    message = "Your hidden authors and themes cover every quote. You can unhide them in Profile.",
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(state.visible, key = { it.quote.id }) { item ->
                        val id = item.quote.id
                        LaunchedEffect(id) { vm.onViewed(id) }
                        val qs = state.states[id]
                        QuoteCard(
                            quote = item.quote,
                            liked = qs?.liked == true,
                            saved = qs?.saved == true,
                            reasons = item.reasons,
                            onOpen = { onOpenQuote(id) },
                            onLike = { vm.toggleLike(id) },
                            onSave = { vm.toggleSave(id) },
                            onShare = { shareQuote(context, item.quote) },
                            onLessLike = {
                                vm.lessLikeThis(id)
                                scope.launch {
                                    val result = snackbar.showSnackbar(
                                        message = "You'll see fewer quotes like this.",
                                        actionLabel = "Undo",
                                        duration = SnackbarDuration.Short,
                                    )
                                    if (result == SnackbarResult.ActionPerformed) vm.undoLessLike()
                                }
                            },
                        )
                    }
                    item(key = "footer") {
                        if (state.hasMore) {
                            LaunchedEffect(state.visibleCount) { vm.loadMore() }
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        } else {
                            EndOfFeed(onRefresh = vm::refresh)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EndOfFeed(onRefresh: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "That's everything for now.",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Come back later, browse a theme in Explore, or reshuffle what's here.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onRefresh) { Text("New selection") }
    }
}
