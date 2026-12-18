package dev.teamoroll.android.feature.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.FlowRow
  import androidx.compose.foundation.lazy.LazyColumn
  import androidx.compose.foundation.lazy.LazyRow
  import androidx.compose.foundation.lazy.items
  import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.teamoroll.android.core.common.Formatters
import dev.teamoroll.android.core.designsystem.component.MetaPill
import dev.teamoroll.android.core.designsystem.theme.TeAmoSpacing
import dev.teamoroll.android.core.diagnostics.DiagnosticCategory
import dev.teamoroll.android.core.diagnostics.DiagnosticEntry
import dev.teamoroll.android.core.diagnostics.DiagnosticLogFormatter
import dev.teamoroll.android.core.diagnostics.DiagnosticSeverity
import kotlinx.coroutines.delay

@Composable
fun DiagnosticsRoute(
    onBack: () -> Unit,
    viewModel: DiagnosticsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    DiagnosticsScreen(
        state = state,
        onBack = onBack,
        onFilter = viewModel::setFilter,
        onCopyLatestError = viewModel::latestErrorText,
        onCopyRecentLogs = viewModel::recentLogsText,
        onCopyReport = viewModel::diagnosticReportText,
        onClearLogs = viewModel::clearLogs,
    )
}

@Composable
fun DiagnosticsScreen(
    state: DiagnosticsUiState,
    onBack: () -> Unit,
    onFilter: (DiagnosticCategory?) -> Unit,
    onCopyLatestError: () -> String,
    onCopyRecentLogs: () -> String,
    onCopyReport: () -> String,
    onClearLogs: () -> Unit,
) {
    val context = LocalContext.current
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var expandedEntryId by remember { mutableStateOf<String?>(null) }
    val entriesNewestFirst = remember(state.filteredEntries) { state.filteredEntries.reversed() }

    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            delay(2_600)
            statusMessage = null
        }
    }

    fun copyToClipboard(label: String, text: String) {
        val copied = runCatching {
            val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            manager.setPrimaryClip(ClipData.newPlainText("TeAmoRoll diagnostics", text))
        }.isSuccess
        statusMessage = if (copied) "$label copied to clipboard." else "Could not copy. Try again."
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = TeAmoSpacing.xxl),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "topbar") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Error & Logs", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Diagnostics & Logs",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        statusMessage?.let { message ->
            item(key = "status") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
                ) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
        }

        item(key = "summary") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Recent errors", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        SummaryValue(label = "Errors", value = state.errorCount.toString())
                        SummaryValue(
                            label = "Latest error",
                            value = state.latestErrorTimestamp?.let { DiagnosticLogFormatter.formatTimestamp(it) } ?: "None",
                        )
                        SummaryValue(label = "Stored entries", value = state.allEntries.size.toString())
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Failures are recorded locally. Secrets, tokens, private paths and URL query values are removed before saving.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item(key = "actions") {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Copy & clear", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { copyToClipboard("Latest error", onCopyLatestError()) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) { Text("Copy latest error") }
                    OutlinedButton(
                        onClick = { copyToClipboard("Diagnostic report", onCopyReport()) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) { Text("Copy report") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { copyToClipboard("Recent logs", onCopyRecentLogs()) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) { Text("Copy recent logs") }
                    OutlinedButton(
                        onClick = { confirmClear = true },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) { Text("Clear logs") }
                }
                Text(
                    text = "The report includes app version, Android version, device model, error timestamps, module, error code and sanitized stack traces. Paste it into a troubleshooting chat.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item(key = "filters") {
            Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text(
                    text = "Filter",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal),
                )
                FlowRow(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    wrapFlowAlignment = WrapFlowAlignment.start,
                    contentPadding = PaddingValues(horizontal = TeAmoSpacing.screenHorizontal, vertical = 4.dp),
                ) {
                    FilterChip(
                        selected = state.filter == null,
                        onClick = { onFilter(null) },
                        label = { Text("All") },
                    )
                     items(DiagnosticCategory.entries, key = { "filter-${it.name}" }) { category ->
                         FilterChip(
                             selected = state.filter == category,
                             onClick = { onFilter(category) },
                             label = { Text(category.label) },
                         )
                    }
                }
            }
        }

        if (entriesNewestFirst.isEmpty()) {
            item(key = "empty") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = if (state.filter == null) "No logs are recorded" else "No ${state.filter?.label?.lowercase()} logs",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Failures from network requests, catalogue search, sources, playback, downloads and storage appear here. Successful requests are not logged.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        items(
            items = entriesNewestFirst,
            key = { entry -> "${entry.timestamp}-${entry.component}-${entry.code}-${entry.message.hashCode()}" },
        ) { entry ->
            val id = "${entry.timestamp}-${entry.component}-${entry.code}-${entry.message.hashCode()}"
            DiagnosticEntryCard(
                entry = entry,
                expanded = expandedEntryId == id,
                onToggle = { expandedEntryId = if (expandedEntryId == id) null else id },
            )
        }

        item(key = "privacy-note") {
            Text(
                text = "Logs stay in app-private storage. Maximum: 300 entries and two files of 256 KB. Old entries rotate out automatically.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = 8.dp),
            )
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear all logs?") },
            text = { Text("This removes every saved diagnostic entry from this device. Downloads, the Library and settings are not affected.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        onClearLogs()
                        statusMessage = "Logs cleared."
                    },
                ) { Text("Clear logs") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SummaryValue(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun DiagnosticEntryCard(
    entry: DiagnosticEntry,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val severityColor = when (entry.severity) {
        DiagnosticSeverity.ERROR -> MaterialTheme.colorScheme.error
        DiagnosticSeverity.WARN -> Color(0xFFFFB74D)
        DiagnosticSeverity.INFO -> MaterialTheme.colorScheme.primary
        DiagnosticSeverity.DEBUG -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = TeAmoSpacing.screenHorizontal)
            .clickable(onClick = onToggle),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = entry.severity.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = severityColor,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                MetaPill(entry.category.label)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = DiagnosticLogFormatter.formatTimestamp(entry.timestamp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${entry.component.ifBlank { "App" }} · ${entry.code.ifBlank { "NO_CODE" }}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.tertiary,
            )
            Spacer(Modifier.height(4.dp))
            Text(entry.message.ifBlank { "(no message)" }, style = MaterialTheme.typography.bodySmall)
            entry.exceptionType?.takeIf { it.isNotBlank() }?.let { type ->
                Spacer(Modifier.height(4.dp))
                Text(
                    text = type,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val trace = entry.stackTrace
            if (!trace.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (expanded) "Hide stack trace" else "Show stack trace",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (expanded) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = trace,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
