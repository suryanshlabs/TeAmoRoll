package dev.teamoroll.android.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.teamoroll.android.core.diagnostics.DiagnosticCategory
import dev.teamoroll.android.core.diagnostics.DiagnosticEntry
import dev.teamoroll.android.core.diagnostics.DiagnosticLogFilter
import dev.teamoroll.android.core.diagnostics.DiagnosticLogFormatter
import dev.teamoroll.android.core.diagnostics.Diagnostics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class DiagnosticsUiState(
    val allEntries: List<DiagnosticEntry> = emptyList(),
    val filteredEntries: List<DiagnosticEntry> = emptyList(),
    val filter: DiagnosticCategory? = null,
) {
    val errorCount: Int
        get() = DiagnosticLogFilter.errorCount(allEntries)

    val latestErrorTimestamp: Long?
        get() = DiagnosticLogFilter.latestErrorTimestamp(allEntries)
}

@HiltViewModel
class DiagnosticsViewModel @Inject constructor() : ViewModel() {

    private val filter = MutableStateFlow<DiagnosticCategory?>(null)
    private val entries = Diagnostics.entries

    val state: StateFlow<DiagnosticsUiState> = combine(entries, filter) { list, selected ->
        DiagnosticsUiState(
            allEntries = list,
            filteredEntries = DiagnosticLogFilter.filter(list, selected),
            filter = selected,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        DiagnosticsUiState(allEntries = entries.value),
    )

    fun setFilter(category: DiagnosticCategory?) {
        filter.value = category
    }

    fun latestErrorText(): String = DiagnosticLogFormatter.formatLatestError(entries.value)

    fun recentLogsText(): String = DiagnosticLogFormatter.formatRecentLogs(entries.value)

    fun diagnosticReportText(): String =
        DiagnosticLogFormatter.formatReport(Diagnostics.deviceInfo(), entries.value)

    fun clearLogs() {
        Diagnostics.clear()
    }
}
