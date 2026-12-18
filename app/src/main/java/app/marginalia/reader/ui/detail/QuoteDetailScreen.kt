package app.marginalia.reader.ui.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.marginalia.reader.data.LibraryRepository
import app.marginalia.reader.data.catalog.CatalogRepository
import app.marginalia.reader.domain.QuoteFormatter
import app.marginalia.reader.domain.model.AttributionStatus
import app.marginalia.reader.domain.model.Quote
import app.marginalia.reader.domain.model.QuoteState
import app.marginalia.reader.domain.model.RightsStatus
import app.marginalia.reader.domain.model.ContentType
import app.marginalia.reader.domain.model.Tag
import app.marginalia.reader.ui.appViewModel
import app.marginalia.reader.ui.components.EmptyState
import app.marginalia.reader.ui.components.LoadingBox
import app.marginalia.reader.ui.components.QuoteRow
import app.marginalia.reader.ui.components.QuoteText
import app.marginalia.reader.ui.components.ScreenScaffold
import app.marginalia.reader.ui.components.SectionHeader
import app.marginalia.reader.ui.components.TagChips
import app.marginalia.reader.ui.components.icon
import app.marginalia.reader.ui.components.shareQuote
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class QuoteDetailUiState(
    val loading: Boolean = true,
    val quote: Quote? = null,
    val state: QuoteState? = null,
    val moreByAuthor: List<Quote> = emptyList(),
)

class QuoteDetailViewModel(
    private val quoteId: String,
    catalog: CatalogRepository,
    private val library: LibraryRepository,
) : ViewModel() {
    private val content = MutableStateFlow<QuoteDetailUiState?>(null)

    val uiState: StateFlow<QuoteDetailUiState> = combine(content, library.quoteStates) { c, states ->
        c?.copy(state = states[quoteId]) ?: QuoteDetailUiState()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), QuoteDetailUiState())

    init {
        viewModelScope.launch {
            val cat = catalog.catalog()
            val quote = cat.quotesById[quoteId]
            val more = quote?.let { q ->
                cat.quotesByAuthor(q.author.id).filter { it.id != q.id && it.attributionStatus != AttributionStatus.DISPUTED }
            }.orEmpty()
            content.value = QuoteDetailUiState(loading = false, quote = quote, moreByAuthor = more)
        }
    }

    fun toggleLike() {
        viewModelScope.launch { library.toggleLike(quoteId) }
    }

    fun toggleSave() {
        viewModelScope.launch { library.toggleSave(quoteId) }
    }
}

@Composable
fun QuoteDetailScreen(
    quoteId: String,
    onBack: () -> Unit,
    onOpenQuote: (String) -> Unit,
    onOpenAuthor: (String) -> Unit,
    onOpenTag: (Tag) -> Unit,
    onReport: (String) -> Unit,
) {
    val vm = appViewModel { QuoteDetailViewModel(quoteId, it.catalog, it.library) }
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    ScreenScaffold(title = "Quote", onBack = onBack, snackbarHostState = snackbar) { padding ->
        val quote = state.quote
        when {
            state.loading -> LoadingBox(Modifier.padding(padding))
            quote == null -> EmptyState(
                title = "Quote not found",
                message = "This quote is no longer in the catalog. It may have been withdrawn after a correction.",
                modifier = Modifier.padding(padding),
            )
            else -> LazyColumn(Modifier.padding(padding)) {
                item {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                        QuoteText(quote.text, large = true)
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "— ${quote.author.displayName}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable(onClickLabel = "Open author page") { onOpenAuthor(quote.author.id) },
                        )
                        QuoteFormatter.sourceLabel(quote)?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic)
                        }
                    }
                }
                item {
                    val liked = state.state?.liked == true
                    val saved = state.state?.saved == true
                    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = vm::toggleLike) {
                            Icon(
                                if (liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = if (liked) "Unlike" else "Like",
                                tint = if (liked) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                            )
                        }
                        IconButton(onClick = vm::toggleSave) {
                            Icon(
                                if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = if (saved) "Remove from saved" else "Save",
                                tint = if (saved) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                            )
                        }
                        IconButton(onClick = { shareQuote(context, quote) }) {
                            Icon(Icons.Outlined.Share, contentDescription = "Share")
                        }
                        IconButton(onClick = {
                            clipboard.setText(AnnotatedString(QuoteFormatter.shareText(quote)))
                            scope.launch { snackbar.showSnackbar("Copied with attribution") }
                        }) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy text with attribution")
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { onReport(quote.id) }) {
                            Icon(Icons.Outlined.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Report an issue")
                        }
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                }
                item { AttributionSection(quote) }
                item {
                    SourceSection(quote, onOpenLink = { url -> runCatching { uriHandler.openUri(url) } })
                }
                quote.editorialNote?.let { note ->
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                Text("Editor's note", style = MaterialTheme.typography.labelLarge, modifier = Modifier.semantics { heading() })
                                Text(
                                    "Written by Marginalia's editors, not by ${quote.author.displayName}.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(note, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                if (quote.tags.isNotEmpty()) {
                    item {
                        SectionHeader("Themes and moods")
                        TagChips(quote.tags, onClick = onOpenTag, modifier = Modifier.padding(horizontal = 16.dp))
                    }
                }
                if (state.moreByAuthor.isNotEmpty()) {
                    item { SectionHeader("More from ${quote.author.displayName}") }
                    items(state.moreByAuthor, key = { it.id }) { other ->
                        QuoteRow(other, onClick = { onOpenQuote(other.id) }, showAuthor = false)
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun AttributionSection(quote: Quote) {
    val status = quote.attributionStatus
    Column(Modifier.padding(vertical = 8.dp)) {
        SectionHeader("Attribution")
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.Top) {
            Icon(status.icon(), contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text(status.label, style = MaterialTheme.typography.titleSmall)
                Text(status.explanation, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SourceSection(quote: Quote, onOpenLink: (String) -> Unit) {
    val work = quote.work
    Column(Modifier.padding(vertical = 8.dp)) {
        SectionHeader("Source")
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(quote.sourceCitation, style = MaterialTheme.typography.bodyMedium)
            quote.excerptContext?.let { Detail("Context", it) }
            if (work != null) {
                Detail("Work", work.title + (work.publicationYear?.let { " ($it)" } ?: ""))
                work.edition?.let { Detail("Edition", it) }
                work.publisher?.let { Detail("Publisher", it) }
                work.citationDetails?.let { Detail("Publication", it) }
            }
            (quote.translator ?: work?.translator)?.let { Detail("Translator", it) }
            Detail("Rights", "${RightsStatus.label(quote.rightsStatus)}. ${quote.licenseReference}")
            if (quote.contentType == ContentType.POETRY_EXCERPT) {
                Text(
                    "This is an excerpt, not the complete poem.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            quote.sourceUrl?.let { url ->
                TextButton(onClick = { onOpenLink(url) }) {
                    Text("Open source text")
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun Detail(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
