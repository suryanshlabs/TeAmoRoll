package dev.teamoroll.android.core.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticLogFormatterTest {

    private fun entry(
        index: Int,
        severity: DiagnosticSeverity = DiagnosticSeverity.ERROR,
        category: DiagnosticCategory = DiagnosticCategory.SOURCES,
    ) = DiagnosticEntry(
        timestamp = 10_000L + index,
        severity = severity,
        category = category,
        component = "CatalogRepository",
        code = "SEARCH_FAILED",
        message = "Search failed for title $index",
        exceptionType = "java.io.IOException",
        stackTrace = "java.io.IOException: timeout\n    at Catalog.search(Catalog.kt:1)",
    )

    @Test
    fun filtersByCategoryAndAll() {
        val entries = listOf(
            entry(1, category = DiagnosticCategory.SOURCES),
            entry(2, category = DiagnosticCategory.PLAYBACK),
            entry(3, category = DiagnosticCategory.STORAGE),
        )
        assertEquals(entries, DiagnosticLogFilter.filter(entries, null))
        assertEquals(listOf(entries[1]), DiagnosticLogFilter.filter(entries, DiagnosticCategory.PLAYBACK))
        assertTrue(DiagnosticLogFilter.filter(entries, DiagnosticCategory.DOWNLOADS).isEmpty())
    }

    @Test
    fun countsErrorsAndFindsLatestErrorTimestamp() {
        val entries = listOf(
            entry(1, DiagnosticSeverity.ERROR),
            entry(2, DiagnosticSeverity.WARN, DiagnosticCategory.STORAGE),
            entry(3, DiagnosticSeverity.ERROR, DiagnosticCategory.PLAYBACK),
        )
        assertEquals(2, DiagnosticLogFilter.errorCount(entries))
        assertEquals(10_003L, DiagnosticLogFilter.latestErrorTimestamp(entries))
        assertEquals(10_003L, DiagnosticLogFilter.latestError(entries)?.timestamp)
        assertNull(DiagnosticLogFilter.latestError(listOf(entry(1, DiagnosticSeverity.INFO))))
    }

    @Test
    fun latestErrorCopyIsReadableAndHandlesEmptyLog() {
        val text = DiagnosticLogFormatter.formatLatestError(listOf(entry(5)))
        assertTrue(text.contains("TeAmoRoll - Latest error"))
        assertTrue(text.contains("CatalogRepository / SEARCH_FAILED"))
        assertTrue(text.contains("Message: Search failed for title 5"))
        assertTrue(text.contains("Exception: java.io.IOException"))
        assertTrue(text.contains("Stack trace:"))
        assertTrue(DiagnosticLogFormatter.formatLatestError(emptyList()).contains("No error is recorded"))
    }

    @Test
    fun recentLogsShowNewestFirstAndRespectLimit() {
        val entries = (1..5).map { entry(it, DiagnosticSeverity.INFO) }
        val text = DiagnosticLogFormatter.formatRecentLogs(entries, limit = 2)
        assertTrue(text.contains("Recent logs (2 of 5, newest last)"))
        val newer = text.indexOf("title 5")
        val older = text.indexOf("title 4")
        assertTrue("newest entry appears before the next one", newer >= 0 && older > newer)
        assertFalse(text.contains("title 3"))
    }

    @Test
    fun reportIncludesDeviceVersionAndSanitizedEntries() {
        val device = DiagnosticDeviceInfo(
            appName = "TeAmoRoll",
            versionName = "1.3.0",
            versionCode = 4,
            androidRelease = "15",
            sdkInt = 35,
            manufacturer = "Google",
            model = "Pixel 8",
        )
        val dirty = entry(2).copy(message = "GET https://example.com/a.m3u8?token=secret123 failed")
        val report = DiagnosticLogFormatter.formatReport(device, listOf(entry(1), dirty), generatedAt = 20_000L)
        assertTrue(report.contains("TeAmoRoll - Diagnostic report"))
        assertTrue(report.contains("App: TeAmoRoll"))
        assertTrue(report.contains("Version: 1.3.0 (4)"))
        assertTrue(report.contains("Android: 15 (API 35)"))
        assertTrue(report.contains("Device: Google Pixel 8"))
        assertTrue(report.contains("Error count: 2"))
        assertTrue(report.contains("CatalogRepository / SEARCH_FAILED"))
        assertTrue(report.contains("<redacted>"))
        assertFalse(report.contains("secret123"))
        assertTrue(
            "newest entry is listed first",
            report.indexOf("GET https://example.com/a.m3u8") < report.indexOf("title 1"),
        )
    }

    @Test
    fun reportHandlesEmptyLogs() {
        val report = DiagnosticLogFormatter.formatReport(DiagnosticDeviceInfo(), emptyList(), generatedAt = 1L)
        assertTrue(report.contains("Error count: 0"))
        assertTrue(report.contains("Latest error: None"))
        assertTrue(report.contains("No logs are recorded."))
    }
}
