package app.marginalia.reader.ui.components

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.marginalia.reader.domain.QuoteFormatter
import app.marginalia.reader.domain.model.AttributionStatus
import app.marginalia.reader.domain.model.Quote
import app.marginalia.reader.domain.model.Tag
import app.marginalia.reader.ui.theme.LocalReadingPrefs

/**
 * Standard screen frame. Window insets are handled by the top bar and the root scaffold,
 * so the inner scaffold consumes none itself.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(
    title: String,
    onBack: (() -> Unit)? = null,
    titleSerif: Boolean = false,
    snackbarHostState: SnackbarHostState? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontFamily = if (titleSerif) FontFamily.Serif else null,
                    )
                },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        snackbarHost = { snackbarHostState?.let { SnackbarHost(it) } },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        content = content,
    )
}

@Composable
fun QuoteText(text: String, modifier: Modifier = Modifier, large: Boolean = false, maxLines: Int = Int.MAX_VALUE) {
    val reading = LocalReadingPrefs.current
    val base = if (large) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge
    Text(
        text = text,
        modifier = modifier,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        style = base.copy(
            fontFamily = if (reading.serif) FontFamily.Serif else FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = base.fontSize * reading.scale,
            lineHeight = base.lineHeight * reading.scale,
        ),
    )
}

fun AttributionStatus.icon(): ImageVector = when (this) {
    AttributionStatus.VERIFIED -> Icons.Outlined.Verified
    AttributionStatus.ATTRIBUTED_UNVERIFIED -> Icons.AutoMirrored.Outlined.HelpOutline
    AttributionStatus.DISPUTED -> Icons.Outlined.ErrorOutline
    AttributionStatus.EDITORIAL_PARAPHRASE -> Icons.Outlined.EditNote
}

/** Icon plus words, never colour alone. */
@Composable
fun AttributionBadge(status: AttributionStatus, modifier: Modifier = Modifier) {
    Row(modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Icon(status.icon(), contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(6.dp))
        Text(status.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun QuoteCard(
    quote: Quote,
    liked: Boolean,
    saved: Boolean,
    onOpen: () -> Unit,
    onLike: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
    reasons: List<String> = emptyList(),
    onLessLike: (() -> Unit)? = null,
) {
    var showWhy by rememberSaveable(quote.id) { mutableStateOf(false) }
    OutlinedCard(
        onClick = onOpen,
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 8.dp, top = 20.dp, bottom = 4.dp)) {
            QuoteText(quote.text, Modifier.padding(end = 12.dp))
            Spacer(Modifier.height(14.dp))
            Text("— ${quote.author.displayName}", style = MaterialTheme.typography.titleSmall)
            QuoteFormatter.sourceLabel(quote)?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 12.dp),
                )
            }
            if (quote.attributionStatus != AttributionStatus.VERIFIED) {
                Spacer(Modifier.height(8.dp))
                AttributionBadge(quote.attributionStatus)
            }
            if (quote.themes.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    quote.themes.joinToString("  ·  ") { it.name },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            AnimatedVisibility(visible = showWhy && reasons.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.padding(top = 12.dp, end = 12.dp).fillMaxWidth(),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Why this quote?", style = MaterialTheme.typography.labelLarge)
                        reasons.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onLike) {
                    Icon(
                        if (liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (liked) "Unlike" else "Like",
                        tint = if (liked) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                    )
                }
                IconButton(onClick = onSave) {
                    Icon(
                        if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = if (saved) "Remove from saved" else "Save",
                        tint = if (saved) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                    )
                }
                IconButton(onClick = onShare) {
                    Icon(Icons.Outlined.Share, contentDescription = "Share")
                }
                Spacer(Modifier.weight(1f))
                if (reasons.isNotEmpty()) {
                    IconButton(onClick = { showWhy = !showWhy }) {
                        Icon(
                            Icons.AutoMirrored.Outlined.HelpOutline,
                            contentDescription = if (showWhy) "Hide why this quote is shown" else "Why this quote?",
                        )
                    }
                }
                if (onLessLike != null) {
                    IconButton(onClick = onLessLike) {
                        Icon(Icons.Outlined.VisibilityOff, contentDescription = "Show me less like this")
                    }
                }
            }
        }
    }
}

/** Compact list entry for author, theme, search and collection pages. */
@Composable
fun QuoteRow(quote: Quote, onClick: () -> Unit, showAuthor: Boolean = true) {
    val reading = LocalReadingPrefs.current
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            quote.text,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontFamily = if (reading.serif) FontFamily.Serif else FontFamily.SansSerif,
                fontSize = MaterialTheme.typography.bodyLarge.fontSize * reading.scale,
            ),
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        val meta = listOfNotNull(if (showAuthor) quote.author.displayName else null, QuoteFormatter.sourceLabel(quote))
        if (meta.isNotEmpty()) {
            Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (quote.attributionStatus != AttributionStatus.VERIFIED) {
            Spacer(Modifier.height(4.dp))
            AttributionBadge(quote.attributionStatus)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagChips(tags: List<Tag>, onClick: (Tag) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tags.forEach { tag -> SuggestionChip(onClick = { onClick(tag) }, label = { Text(tag.name) }) }
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics { heading() },
    )
}

@Composable
fun EmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
fun LoadingBox(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

fun shareQuote(context: Context, quote: Quote) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, QuoteFormatter.shareText(quote))
    }
    context.startActivity(Intent.createChooser(send, "Share quote"))
}
