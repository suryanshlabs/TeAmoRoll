package dev.teamoroll.android.core.diagnostics

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Readable plain-text format for the Logs screen and clipboard copy actions. */
object DiagnosticLogFormatter {
    private val timestampFormat: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS").withZone(ZoneId.systemDefault())

    fun formatTimestamp(timestampMs: Long): String =
        timestampFormat.format(Instant.ofEpochMilli(timestampMs))

    fun formatEntry(entry: DiagnosticEntry): String = buildString {
        append(formatTimestamp(entry.timestamp))
        append(" [")
        append(entry.severity.name)
        append("] [")
        append(entry.category.label)
        append("] ")
        append(DiagnosticSanitizer.sanitize(entry.component).ifBlank { "App" })
        append(" / ")
        append(DiagnosticSanitizer.sanitize(entry.code).ifBlank { "NO_CODE" })
        append('\n')
        append("Message: ")
        append(DiagnosticSanitizer.sanitize(entry.message).ifBlank { "(no message)" })
        entry.exceptionType?.takeIf { it.isNotBlank() }?.let { type ->
            append('\n')
            append("Exception: ")
            append(DiagnosticSanitizer.sanitize(type))
        }
        entry.stackTrace?.let(DiagnosticSanitizer::sanitizeStackTrace)?.takeIf { it.isNotBlank() }?.let { trace ->
            append('\n')
            append("Stack trace:\n")
            append(trace)
        }
    }

    fun formatLatestError(entries: List<DiagnosticEntry>): String {
        val latest = DiagnosticLogFilter.latestError(entries)
            ?: return "TeAmoRoll - Latest error\n\nNo error is recorded."
        return buildString {
            appendLine("TeAmoRoll - Latest error")
            appendLine()
            append(formatEntry(latest))
        }.trimEnd()
    }

    fun formatRecentLogs(entries: List<DiagnosticEntry>, limit: Int = DEFAULT_LOG_LIMIT): String {
        if (entries.isEmpty()) return "TeAmoRoll - Recent logs\n\nNo logs are recorded."
        val selected = entries.takeLast(limit.coerceAtLeast(1))
        return buildString {
            appendLine("TeAmoRoll - Recent logs (${selected.size} of ${entries.size}, newest last)")
            appendLine()
            append(selected.reversed().joinToString("\n\n") { formatEntry(it) })
        }.trimEnd()
    }

    fun formatReport(
        device: DiagnosticDeviceInfo,
        entries: List<DiagnosticEntry>,
        generatedAt: Long = System.currentTimeMillis(),
    ): String {
        val errors = entries.count { it.severity == DiagnosticSeverity.ERROR }
        val latestError = DiagnosticLogFilter.latestError(entries)
        val selected = entries.takeLast(DEFAULT_REPORT_LIMIT).reversed()
        return buildString {
            appendLine("TeAmoRoll - Diagnostic report")
            appendLine("Generated: ${formatTimestamp(generatedAt)}")
            appendLine("App: ${device.appName}")
            appendLine("Version: ${device.versionName} (${device.versionCode})")
            appendLine("Android: ${device.androidRelease} (API ${device.sdkInt})")
            appendLine("Device: ${device.manufacturer} ${device.model}")
            appendLine("Stored log entries: ${entries.size}")
            appendLine("Error count: $errors")
            appendLine("Latest error: ${latestError?.let { formatTimestamp(it.timestamp) } ?: "None"}")
            appendLine()
            appendLine("--- Recent entries (newest first) ---")
            if (selected.isEmpty()) {
                appendLine("No logs are recorded.")
            } else {
                append(selected.joinToString("\n\n") { formatEntry(it) })
                appendLine()
            }
        }.trimEnd()
    }

    private const val DEFAULT_LOG_LIMIT = 50
    private const val DEFAULT_REPORT_LIMIT = 50
}
