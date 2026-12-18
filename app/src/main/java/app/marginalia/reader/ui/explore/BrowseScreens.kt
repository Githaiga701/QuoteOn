package app.marginalia.reader.ui.explore

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.marginalia.reader.domain.QuoteFormatter
import app.marginalia.reader.domain.model.AttributionStatus
import app.marginalia.reader.domain.model.Catalog
import app.marginalia.reader.domain.model.Quote
import app.marginalia.reader.domain.model.Tag
import app.marginalia.reader.domain.model.TagKind
import app.marginalia.reader.domain.model.UserPreferences
import app.marginalia.reader.domain.model.toggle
import app.marginalia.reader.ui.CatalogViewModel
import app.marginalia.reader.ui.appViewModel
import app.marginalia.reader.ui.components.EmptyState
import app.marginalia.reader.ui.components.LoadingBox
import app.marginalia.reader.ui.components.QuoteRow
import app.marginalia.reader.ui.components.ScreenScaffold
import app.marginalia.reader.ui.components.SectionHeader
import app.marginalia.reader.ui.components.TagChips

@Composable
private fun catalogViewModel() = appViewModel { CatalogViewModel(it.catalog, it.preferences) }

/** Disputed items appear on browse pages only when the reader has opted in, matching the feed. */
private fun List<Quote>.visibleTo(prefs: UserPreferences) =
    filter { it.attributionStatus != AttributionStatus.DISPUTED || prefs.showDisputed }

/** Round-robin by author so a theme page isn't dominated by one writer. */
private fun interleaveByAuthor(quotes: List<Quote>): List<Quote> {
    val queues = quotes.groupBy { it.author.id }.values.map { ArrayDeque(it) }
    val out = ArrayList<Quote>(quotes.size)
    while (out.size < quotes.size) queues.forEach { q -> q.removeFirstOrNull()?.let(out::add) }
    return out
}

@Composable
fun ExploreScreen(
    onSearch: () -> Unit,
    onOpenAuthor: (String) -> Unit,
    onOpenTag: (Tag) -> Unit,
    onOpenCollection: (String) -> Unit,
) {
    val vm = catalogViewModel()
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()

    ScreenScaffold(title = "Explore") { padding ->
        val cat = catalog
        val p = prefs
        if (cat == null || p == null) {
            LoadingBox(Modifier.padding(padding))
            return@ScreenScaffold
        }
        LazyColumn(Modifier.padding(padding)) {
            item {
                OutlinedCard(
                    onClick = onSearch,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Search, contentDescription = null)
                        Spacer(Modifier.width(12.dp))
                        Text("Search authors, works, themes or lines", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (cat.collections.isNotEmpty()) {
                item { SectionHeader("Collections") }
                items(cat.collections, key = { "c-" + it.id }) { c ->
                    OutlinedCard(
                        onClick = { onOpenCollection(c.id) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(c.title, style = MaterialTheme.typography.titleMedium)
                            Text(c.description, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Curated by ${c.curator} · ${c.quoteIds.size} quotes",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            item {
                SectionHeader("Themes")
                TagChips(cat.themes, onClick = onOpenTag, modifier = Modifier.padding(horizontal = 16.dp))
            }
            item {
                SectionHeader("Moods")
                TagChips(cat.moods, onClick = onOpenTag, modifier = Modifier.padding(horizontal = 16.dp))
            }
            item { SectionHeader("Authors") }
            items(cat.authors.sortedBy { it.sortName }, key = { "a-" + it.id }) { author ->
                val count = cat.quotesByAuthor(author.id).visibleTo(p).size
                if (count > 0) {
                    ListItem(
                        headlineContent = { Text(author.displayName) },
                        supportingContent = {
                            Text(listOfNotNull(QuoteFormatter.lifeDates(author), "$count ${if (count == 1) "quote" else "quotes"}").joinToString(" · "))
                        },
                        trailingContent = if (author.id in p.followedAuthors) {
                            { Text("Following", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
                        } else {
                            null
                        },
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
                        modifier = Modifier.clickable { onOpenAuthor(author.id) },
                    )
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
fun AuthorScreen(authorId: String, onBack: () -> Unit, onOpenQuote: (String) -> Unit) {
    val vm = catalogViewModel()
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val author = catalog?.authorsById?.get(authorId)

    ScreenScaffold(title = author?.displayName ?: "Author", onBack = onBack) { padding ->
        val cat = catalog
        val p = prefs
        when {
            cat == null || p == null -> LoadingBox(Modifier.padding(padding))
            author == null -> EmptyState("Author not found", "This author is no longer in the catalog.", Modifier.padding(padding))
            else -> {
                val quotes = cat.quotesByAuthor(author.id).visibleTo(p)
                val direct = quotes.filter { it.attributionStatus == AttributionStatus.VERIFIED }
                val uncertain = quotes - direct.toSet()
                val following = author.id in p.followedAuthors
                val hidden = author.id in p.hiddenAuthors
                LazyColumn(Modifier.padding(padding)) {
                    item {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Text(author.displayName, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                            QuoteFormatter.lifeDates(author)?.let {
                                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(author.bio, style = MaterialTheme.typography.bodyLarge)
                            author.notes?.let {
                                Spacer(Modifier.height(4.dp))
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (following) {
                                    OutlinedButton(onClick = { vm.updatePrefs { it.copy(followedAuthors = it.followedAuthors - author.id) } }) { Text("Following") }
                                } else {
                                    FilledTonalButton(onClick = {
                                        vm.updatePrefs { it.copy(followedAuthors = it.followedAuthors + author.id, hiddenAuthors = it.hiddenAuthors - author.id) }
                                    }) { Text("Follow") }
                                }
                                TextButton(onClick = { vm.updatePrefs { it.copy(hiddenAuthors = it.hiddenAuthors.toggle(author.id)) } }) {
                                    Text(if (hidden) "Show in my feed" else "Hide from my feed")
                                }
                            }
                        }
                    }
                    val works = cat.worksByAuthor(author.id)
                    if (works.isNotEmpty()) {
                        item { SectionHeader("Works in Marginalia") }
                        items(works, key = { "w-" + it.id }) { w ->
                            ListItem(
                                headlineContent = { Text(w.title) },
                                supportingContent = {
                                    val bits = listOfNotNull(w.publicationYear?.toString(), w.translator?.let { "trans. $it" })
                                    if (bits.isNotEmpty()) Text(bits.joinToString(" · "))
                                },
                                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
                            )
                        }
                    }
                    if (direct.isNotEmpty()) {
                        item { SectionHeader("Quotations") }
                        items(direct, key = { it.id }) { q -> QuoteRow(q, onClick = { onOpenQuote(q.id) }, showAuthor = false) }
                    }
                    if (uncertain.isNotEmpty()) {
                        item {
                            SectionHeader("Attributed or disputed")
                            Text(
                                "These lines are linked to ${author.displayName}, but their wording hasn't been confirmed against a primary source, or the attribution itself is in doubt.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                        items(uncertain, key = { it.id }) { q -> QuoteRow(q, onClick = { onOpenQuote(q.id) }, showAuthor = false) }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }
}

@Composable
fun TagScreen(tagId: String, onBack: () -> Unit, onOpenQuote: (String) -> Unit, onOpenTag: (Tag) -> Unit) {
    val vm = catalogViewModel()
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val tag = catalog?.tagsById?.get(tagId)

    ScreenScaffold(title = tag?.name ?: "Theme", onBack = onBack) { padding ->
        val cat = catalog
        val p = prefs
        when {
            cat == null || p == null -> LoadingBox(Modifier.padding(padding))
            tag == null -> EmptyState("Not found", "This theme is no longer in the catalog.", Modifier.padding(padding))
            else -> {
                val quotes = interleaveByAuthor(cat.quotesWithTag(tag.id).visibleTo(p))
                val isMood = tag.kind == TagKind.MOOD
                val following = if (isMood) tag.id in p.selectedMoods else tag.id in p.followedThemes
                val hidden = tag.id in p.hiddenThemes
                val related = relatedTags(cat, tag)
                LazyColumn(Modifier.padding(padding)) {
                    item {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Text(if (isMood) "Mood" else "Theme", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                            Text(tag.name, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                            Spacer(Modifier.height(4.dp))
                            Text(tag.description, style = MaterialTheme.typography.bodyLarge)
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val toggleFollow: (UserPreferences) -> UserPreferences = {
                                    if (isMood) it.copy(selectedMoods = it.selectedMoods.toggle(tag.id))
                                    else it.copy(followedThemes = it.followedThemes.toggle(tag.id))
                                }
                                if (following) {
                                    OutlinedButton(onClick = { vm.updatePrefs(toggleFollow) }) { Text(if (isMood) "In my moods" else "Following") }
                                } else {
                                    FilledTonalButton(onClick = { vm.updatePrefs(toggleFollow) }) { Text(if (isMood) "Add to my moods" else "Follow") }
                                }
                                TextButton(onClick = { vm.updatePrefs { it.copy(hiddenThemes = it.hiddenThemes.toggle(tag.id)) } }) {
                                    Text(if (hidden) "Show in my feed" else "Hide from my feed")
                                }
                            }
                        }
                    }
                    if (related.isNotEmpty()) {
                        item {
                            SectionHeader("Related")
                            TagChips(related, onClick = onOpenTag, modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }
                    item { SectionHeader("Quotes") }
                    if (quotes.isEmpty()) {
                        item {
                            Text(
                                "No quotes here yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    }
                    items(quotes, key = { it.id }) { q -> QuoteRow(q, onClick = { onOpenQuote(q.id) }) }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }
}

/** Tags that most often appear alongside this one. */
private fun relatedTags(catalog: Catalog, tag: Tag): List<Tag> =
    catalog.quotesWithTag(tag.id)
        .flatMap { it.tags }
        .filter { it.id != tag.id }
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedByDescending { it.value }
        .take(6)
        .map { it.key }

@Composable
fun CollectionScreen(collectionId: String, onBack: () -> Unit, onOpenQuote: (String) -> Unit) {
    val vm = catalogViewModel()
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val collection = catalog?.collectionsById?.get(collectionId)

    ScreenScaffold(title = collection?.title ?: "Collection", onBack = onBack) { padding ->
        val cat = catalog
        val p = prefs
        when {
            cat == null || p == null -> LoadingBox(Modifier.padding(padding))
            collection == null -> EmptyState("Collection not found", "This collection is no longer available.", Modifier.padding(padding))
            else -> LazyColumn(Modifier.padding(padding)) {
                item {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(collection.title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                        Text(collection.description, style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(4.dp))
                        Text("Curated by ${collection.curator}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                val quotes = collection.quoteIds.mapNotNull { cat.quotesById[it] }.visibleTo(p)
                items(quotes, key = { it.id }) { q -> QuoteRow(q, onClick = { onOpenQuote(q.id) }) }
            }
        }
    }
}
