package app.marginalia.reader.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.marginalia.reader.BuildConfig
import app.marginalia.reader.data.LibraryRepository
import app.marginalia.reader.data.catalog.CatalogRepository
import app.marginalia.reader.data.prefs.PreferencesRepository
import app.marginalia.reader.domain.model.Catalog
import app.marginalia.reader.domain.model.Intensity
import app.marginalia.reader.domain.model.ThemeMode
import app.marginalia.reader.domain.model.UserPreferences
import app.marginalia.reader.ui.appViewModel
import app.marginalia.reader.ui.components.LoadingBox
import app.marginalia.reader.ui.components.QuoteText
import app.marginalia.reader.ui.components.ScreenScaffold
import app.marginalia.reader.ui.components.SectionHeader
import app.marginalia.reader.ui.theme.LocalReadingPrefs
import app.marginalia.reader.ui.theme.ReadingPrefs
import androidx.compose.runtime.CompositionLocalProvider
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProfileViewModel(
    catalog: CatalogRepository,
    private val preferences: PreferencesRepository,
    private val library: LibraryRepository,
) : ViewModel() {
    val state: StateFlow<Pair<Catalog, UserPreferences>?> =
        combine(catalog.catalogFlow, preferences.preferences) { c, p -> c to p }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun update(transform: (UserPreferences) -> UserPreferences) {
        viewModelScope.launch { preferences.update(transform) }
    }

    fun resetRecommendations() {
        viewModelScope.launch { library.resetRecommendations() }
    }

    fun clearHistory() {
        viewModelScope.launch { library.clearHistory() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(onEditInterests: () -> Unit) {
    val vm = appViewModel { ProfileViewModel(it.catalog, it.preferences, it.library) }
    val loaded by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var confirmReset by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    ScreenScaffold(title = "Profile", snackbarHostState = snackbar) { padding ->
        val (catalog, p) = loaded ?: run {
            LoadingBox(Modifier.padding(padding))
            return@ScreenScaffold
        }
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
            SectionHeader("Your interests")
            InterestGroup("Authors", p.followedAuthors.mapNotNull { id -> catalog.authorsById[id]?.let { id to it.displayName } }) { id ->
                vm.update { it.copy(followedAuthors = it.followedAuthors - id) }
            }
            InterestGroup("Themes", p.followedThemes.mapNotNull { id -> catalog.tagsById[id]?.let { id to it.name } }) { id ->
                vm.update { it.copy(followedThemes = it.followedThemes - id) }
            }
            InterestGroup("Moods", p.selectedMoods.mapNotNull { id -> catalog.tagsById[id]?.let { id to it.name } }) { id ->
                vm.update { it.copy(selectedMoods = it.selectedMoods - id) }
            }
            Text("Intensity", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Intensity.entries.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = p.intensity == option,
                        onClick = { vm.update { it.copy(intensity = option) } },
                        shape = SegmentedButtonDefaults.itemShape(index, Intensity.entries.size),
                    ) { Text(option.label, maxLines = 1) }
                }
            }
            OutlinedButton(onClick = onEditInterests, modifier = Modifier.padding(16.dp)) { Text("Change interests") }

            HorizontalDivider()
            SectionHeader("Feed")
            SwitchRow(
                title = "Personalized feed",
                subtitle = "Use your follows, likes and saves to order quotes. When off, you'll see an even mix.",
                checked = p.personalizationEnabled,
            ) { value -> vm.update { it.copy(personalizationEnabled = value) } }
            SwitchRow(
                title = "Show disputed quotes",
                subtitle = "Include quotes whose attribution is in doubt. They are always labelled.",
                checked = p.showDisputed,
            ) { value -> vm.update { it.copy(showDisputed = value) } }
            InterestGroup("Hidden authors", p.hiddenAuthors.mapNotNull { id -> catalog.authorsById[id]?.let { id to it.displayName } }, emptyText = "None") { id ->
                vm.update { it.copy(hiddenAuthors = it.hiddenAuthors - id) }
            }
            InterestGroup("Hidden themes and moods", p.hiddenThemes.mapNotNull { id -> catalog.tagsById[id]?.let { id to it.name } }, emptyText = "None") { id ->
                vm.update { it.copy(hiddenThemes = it.hiddenThemes - id) }
            }
            OutlinedButton(onClick = { confirmReset = true }, modifier = Modifier.padding(16.dp)) { Text("Reset recommendations") }

            HorizontalDivider()
            SectionHeader("History")
            SwitchRow(
                title = "Keep reading history",
                subtitle = "Remembers which quotes you've seen so the feed can avoid repeats. Stored only on this device.",
                checked = p.historyEnabled,
            ) { value -> vm.update { it.copy(historyEnabled = value) } }
            OutlinedButton(onClick = { confirmClear = true }, modifier = Modifier.padding(16.dp)) { Text("Clear reading history") }

            HorizontalDivider()
            SectionHeader("Appearance")
            Text("Theme", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                ThemeMode.entries.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = p.themeMode == option,
                        onClick = { vm.update { it.copy(themeMode = option) } },
                        shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                    ) { Text(option.label) }
                }
            }
            Spacer(Modifier.height(8.dp))
            SwitchRow(title = "Serif type for quotes", subtitle = null, checked = p.serifQuotes) { value ->
                vm.update { it.copy(serifQuotes = value) }
            }
            TextSizeControl(p) { value -> vm.update { it.copy(textScale = value) } }

            HorizontalDivider()
            SectionHeader("Privacy and sources")
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Your saved quotes, likes, interests and history are kept only on this device. This version of Marginalia does not connect to the internet and has no account.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "Every quote shows its source, how confident we are in the attribution, and its rights status. If something looks wrong, open the quote and choose “Report an issue”.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "Version ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset recommendations?") },
            text = {
                Text("This clears your likes, “less like this” choices and reading history. Your saved quotes and followed authors and themes stay as they are.")
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.resetRecommendations()
                    confirmReset = false
                    scope.launch { snackbar.showSnackbar("Recommendations reset") }
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear reading history?") },
            text = { Text("The feed will no longer know which quotes you've already seen.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.clearHistory()
                    confirmClear = false
                    scope.launch { snackbar.showSnackbar("Reading history cleared") }
                }) { Text("Clear") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InterestGroup(
    title: String,
    items: List<Pair<String, String>>,
    emptyText: String = "None yet",
    onRemove: (String) -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge)
        if (items.isEmpty()) {
            Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items.sortedBy { it.second }.forEach { (id, name) ->
                    InputChip(
                        selected = false,
                        onClick = { onRemove(id) },
                        label = { Text(name) },
                        trailingIcon = {
                            Icon(Icons.Outlined.Close, contentDescription = "Remove $name", modifier = Modifier.size(InputChipDefaults.IconSize))
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun TextSizeControl(p: UserPreferences, onCommit: (Float) -> Unit) {
    var scale by remember(p.textScale) { mutableFloatStateOf(p.textScale) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("Quote text size", style = MaterialTheme.typography.bodyLarge)
        Slider(
            value = scale,
            onValueChange = { scale = it },
            onValueChangeFinished = { onCommit(scale) },
            valueRange = 0.85f..1.5f,
            steps = 12,
        )
        CompositionLocalProvider(LocalReadingPrefs provides ReadingPrefs(serif = p.serifQuotes, scale = scale)) {
            QuoteText("A thing of beauty is a joy for ever:")
        }
    }
}
