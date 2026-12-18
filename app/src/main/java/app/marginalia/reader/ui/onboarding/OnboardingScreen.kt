package app.marginalia.reader.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.marginalia.reader.data.catalog.CatalogRepository
import app.marginalia.reader.data.prefs.PreferencesRepository
import app.marginalia.reader.domain.CatalogSearch
import app.marginalia.reader.domain.model.Catalog
import app.marginalia.reader.domain.model.Intensity
import app.marginalia.reader.domain.model.Tag
import app.marginalia.reader.domain.model.toggle
import app.marginalia.reader.ui.appViewModel
import app.marginalia.reader.ui.components.LoadingBox
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OnboardingUiState(
    val catalog: Catalog? = null,
    val authors: Set<String> = emptySet(),
    val themes: Set<String> = emptySet(),
    val moods: Set<String> = emptySet(),
    val intensity: Intensity = Intensity.ANY,
    val authorQuery: String = "",
)

class OnboardingViewModel(
    private val catalogRepository: CatalogRepository,
    private val preferences: PreferencesRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(OnboardingUiState())
    val state: StateFlow<OnboardingUiState> = _state

    init {
        viewModelScope.launch {
            val catalog = catalogRepository.catalog()
            val prefs = preferences.preferences.first()
            _state.value = OnboardingUiState(catalog, prefs.followedAuthors, prefs.followedThemes, prefs.selectedMoods, prefs.intensity)
        }
    }

    fun toggleAuthor(id: String) = _state.update { it.copy(authors = it.authors.toggle(id)) }
    fun clearAuthors() = _state.update { it.copy(authors = emptySet()) }
    fun toggleTheme(id: String) = _state.update { it.copy(themes = it.themes.toggle(id)) }
    fun toggleMood(id: String) = _state.update { it.copy(moods = it.moods.toggle(id)) }
    fun setIntensity(value: Intensity) = _state.update { it.copy(intensity = value) }
    fun setAuthorQuery(value: String) = _state.update { it.copy(authorQuery = value) }

    fun finish(keepChoices: Boolean, onDone: () -> Unit) {
        val s = _state.value
        viewModelScope.launch {
            preferences.update {
                if (keepChoices) {
                    it.copy(
                        onboardingComplete = true,
                        followedAuthors = s.authors,
                        followedThemes = s.themes,
                        selectedMoods = s.moods,
                        intensity = s.intensity,
                    )
                } else {
                    it.copy(onboardingComplete = true)
                }
            }
            onDone()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(onFinished: () -> Unit) {
    val vm = appViewModel { OnboardingViewModel(it.catalog, it.preferences) }
    val state by vm.state.collectAsStateWithLifecycle()
    val catalog = state.catalog
    if (catalog == null) {
        LoadingBox()
        return
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 24.dp),
        ) {
            Text("Welcome to Marginalia", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(8.dp))
            Text(
                "Find a line worth keeping, see exactly where it came from, and shape a reading feed that feels like yours.",
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Pick a few things you like, or skip. You can change these at any time.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Heading("Authors you enjoy")
            OutlinedTextField(
                value = state.authorQuery,
                onValueChange = vm::setAuthorQuery,
                label = { Text("Search authors") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            val authors = catalog.authors
                .filter { CatalogSearch.matches(state.authorQuery, listOf(it.displayName, it.sortName)) }
                .sortedBy { it.sortName }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = state.authors.isEmpty(), onClick = vm::clearAuthors, label = { Text("Not sure yet") })
                authors.forEach { a ->
                    FilterChip(selected = a.id in state.authors, onClick = { vm.toggleAuthor(a.id) }, label = { Text(a.displayName) })
                }
            }

            Heading("Themes")
            ChipGroup(catalog.themes, state.themes, vm::toggleTheme)

            Heading("Moods")
            ChipGroup(catalog.moods, state.moods, vm::toggleMood)

            Heading("Intensity")
            Text(
                "Lighter keeps heavier subjects such as death and despair in the background. Challenging brings them forward.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                Intensity.entries.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = state.intensity == option,
                        onClick = { vm.setIntensity(option) },
                        shape = SegmentedButtonDefaults.itemShape(index, Intensity.entries.size),
                    ) { Text(option.label, maxLines = 1) }
                }
            }

            Spacer(Modifier.height(24.dp))
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium) {
                Text(
                    "Your choices, likes and saves shape the order of your feed. They stay on this device and are never shown to anyone. You can reset them or switch personalization off in Profile.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(16.dp),
                )
            }

            Spacer(Modifier.height(24.dp))
            Button(onClick = { vm.finish(keepChoices = true, onDone = onFinished) }, modifier = Modifier.fillMaxWidth()) {
                Text("Start reading")
            }
            TextButton(onClick = { vm.finish(keepChoices = false, onDone = onFinished) }, modifier = Modifier.fillMaxWidth()) {
                Text("Skip for now")
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Spacer(Modifier.height(24.dp))
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
    Spacer(Modifier.height(8.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipGroup(tags: List<Tag>, selected: Set<String>, onToggle: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tags.forEach { tag ->
            FilterChip(selected = tag.id in selected, onClick = { onToggle(tag.id) }, label = { Text(tag.name) })
        }
    }
}
