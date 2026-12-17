package dev.teamoroll.android.core.diagnostics

/** Severity used by the structured diagnostics log. */
enum class DiagnosticSeverity { DEBUG, INFO, WARN, ERROR }

/** User-visible filter categories in Settings > Diagnostics & Logs. */
enum class DiagnosticCategory(val label: String) {
    APPLICATION("Application"),
    PLAYBACK("Playback"),
    NETWORK("Network"),
    SOURCES("Sources"),
    DOWNLOADS("Downloads"),
    STORAGE("Storage"),
}

/** One structured diagnostic event. Message and stack trace are sanitized before storage. */
data class DiagnosticEntry(
    val timestamp: Long,
    val severity: DiagnosticSeverity,
    val category: DiagnosticCategory,
    val component: String,
    val code: String,
    val message: String,
    val exceptionType: String? = null,
    val stackTrace: String? = null,
)

/** Device and app data included in a copied diagnostic report. */
data class DiagnosticDeviceInfo(
    val appName: String = "TeAmoRoll",
    val versionName: String = "Unknown",
    val versionCode: Long = 0L,
    val androidRelease: String = "Unknown",
    val sdkInt: Int = 0,
    val manufacturer: String = "Unknown",
    val model: String = "Unknown",
)

/** Pure filtering and summary helpers shared by the UI and tests. */
object DiagnosticLogFilter {
    fun filter(entries: List<DiagnosticEntry>, category: DiagnosticCategory?): List<DiagnosticEntry> =
        if (category == null) entries else entries.filter { it.category == category }

    fun errorCount(entries: List<DiagnosticEntry>): Int =
        entries.count { it.severity == DiagnosticSeverity.ERROR }

    fun latestError(entries: List<DiagnosticEntry>): DiagnosticEntry? =
        entries.filter { it.severity == DiagnosticSeverity.ERROR }.maxByOrNull { it.timestamp }

    fun latestErrorTimestamp(entries: List<DiagnosticEntry>): Long? =
        latestError(entries)?.timestamp
}
