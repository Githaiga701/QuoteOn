package app.marginalia.reader.ui.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.marginalia.reader.data.LibraryRepository
import app.marginalia.reader.data.catalog.CatalogRepository
import app.marginalia.reader.domain.model.Quote
import app.marginalia.reader.ui.appViewModel
import app.marginalia.reader.ui.components.QuoteRow
import app.marginalia.reader.ui.components.ScreenScaffold
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ReportIssue(val label: String) {
    WRONG_AUTHOR("Wrong author"),
    WRONG_WORK("Wrong work or source"),
    TRANSCRIPTION("Transcription error"),
    MISSING_SOURCE("Missing source"),
    RIGHTS("Rights concern"),
    OTHER("Something else"),
}

data class ReportUiState(
    val quote: Quote? = null,
    val issue: ReportIssue? = null,
    val details: String = "",
    val sourceReference: String = "",
    val submitting: Boolean = false,
    val submitted: Boolean = false,
)

class ReportViewModel(
    private val quoteId: String,
    catalog: CatalogRepository,
    private val library: LibraryRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ReportUiState())
    val state: StateFlow<ReportUiState> = _state

    init {
        viewModelScope.launch { _state.update { it.copy(quote = catalog.catalog().quotesById[quoteId]) } }
    }

    fun setIssue(issue: ReportIssue) = _state.update { it.copy(issue = issue) }
    fun setDetails(value: String) = _state.update { it.copy(details = value) }
    fun setSource(value: String) = _state.update { it.copy(sourceReference = value) }

    fun submit() {
        val s = _state.value
        val issue = s.issue ?: return
        if (s.submitting) return
        _state.update { it.copy(submitting = true) }
        viewModelScope.launch {
            library.submitReport(quoteId, issue.name, s.details.trim(), s.sourceReference.trim())
            _state.update { it.copy(submitting = false, submitted = true) }
        }
    }
}

@Composable
fun ReportScreen(quoteId: String, onBack: () -> Unit) {
    val vm = appViewModel { ReportViewModel(quoteId, it.catalog, it.library) }
    val state by vm.state.collectAsStateWithLifecycle()

    ScreenScaffold(title = "Report an issue", onBack = onBack) { padding ->
        if (state.submitted) {
            Column(
                Modifier.padding(padding).fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(12.dp))
                Text("Report received", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Thank you. Your report is saved with this quote's ID ($quoteId). " +
                        "This version of the app stores reports on your device; they will be sent to the editors once corrections are connected to the catalog service.",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onBack) { Text("Done") }
            }
            return@ScreenScaffold
        }

        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .imePadding(),
        ) {
            state.quote?.let { QuoteRow(it, onClick = {}) }
            Text(
                "What's wrong?",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp).semantics { heading() },
            )
            Column(Modifier.selectableGroup()) {
                ReportIssue.entries.forEach { issue ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected = state.issue == issue, onClick = { vm.setIssue(issue) }, role = Role.RadioButton)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = state.issue == issue, onClick = null)
                        Text(issue.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
            OutlinedTextField(
                value = state.details,
                onValueChange = vm::setDetails,
                label = { Text("Details (optional)") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            OutlinedTextField(
                value = state.sourceReference,
                onValueChange = vm::setSource,
                label = { Text("Supporting source (optional)") },
                supportingText = { Text("A book, edition, page or link that shows the correct text or attribution.") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Button(
                onClick = vm::submit,
                enabled = state.issue != null && !state.submitting,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            ) { Text("Send report") }
        }
    }
}
