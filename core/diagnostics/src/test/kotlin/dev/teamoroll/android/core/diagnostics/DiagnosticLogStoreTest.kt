package dev.teamoroll.android.core.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DiagnosticLogStoreTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun entry(index: Int, message: String = "failure $index") = DiagnosticEntry(
        timestamp = 1_000L + index,
        severity = DiagnosticSeverity.ERROR,
        category = DiagnosticCategory.SOURCES,
        component = "Test",
        code = "TEST_FAILURE",
        message = message,
        exceptionType = "java.io.IOException",
        stackTrace = "java.io.IOException: failure\n    at Test.run(Test.kt:$index)",
    )

    @Test
    fun codecRoundTripsAllFields() {
        val original = entry(7)
        val decoded = DiagnosticLogCodec.decode(DiagnosticLogCodec.encode(original))
        assertEquals(original, decoded)
    }

    @Test
    fun codecRedactsBeforeWritingToDisk() {
        val line = DiagnosticLogCodec.encode(
            entry(1, "GET https://example.com/a.m3u8?token=secret123 password=abc"),
        )
        assertFalse(line.contains("secret123"))
        assertFalse(line.contains("password=abc"))
        val decoded = DiagnosticLogCodec.decode(line)!!
        assertTrue(decoded.message.contains("<redacted>"))
    }

    @Test
    fun entryCountIsBoundedAndKeepsNewest() {
        val store = DiagnosticLogStore(File(temporaryFolder.root, "diagnostics.log"), maxEntries = 3)
        (1..10).forEach { store.append(listOf(entry(it))) }
        val loaded = store.load()
        assertEquals(3, loaded.size)
        assertEquals(listOf(1_008L, 1_009L, 1_010L), loaded.map { it.timestamp })
    }

    @Test
    fun storageRotatesAndStaysBounded() {
        val file = File(temporaryFolder.root, "diagnostics.log")
        val store = DiagnosticLogStore(file, maxEntries = 100, maxBytes = 900L)
        val bigMessage = "x".repeat(220)
        (1..12).forEach { store.append(listOf(entry(it, bigMessage))) }
        val loaded = store.load()
        assertTrue("at least one recent entry is kept", loaded.isNotEmpty())
        assertTrue("oldest entries are dropped", loaded.none { it.timestamp <= 1_001L })
        assertEquals(1_012L, loaded.last().timestamp)
        val backup = File(temporaryFolder.root, "diagnostics.log.1")
        assertTrue("older entries rotate into backup file", backup.exists())
        assertTrue("main log stays small", file.length() <= 900L)
        assertTrue("backup log stays small", backup.length() <= 900L)
    }

    @Test
    fun loadSurvivesCorruptLines() {
        val file = File(temporaryFolder.root, "diagnostics.log")
        file.parentFile?.mkdirs()
        file.writeText("not-a-valid-line\n" + DiagnosticLogCodec.encode(entry(1)) + "\nbroken|line\n")
        val store = DiagnosticLogStore(file)
        assertEquals(listOf(1_001L), store.load().map { it.timestamp })
    }

    @Test
    fun clearRemovesBothFiles() {
        val file = File(temporaryFolder.root, "diagnostics.log")
        val store = DiagnosticLogStore(file, maxBytes = 500L)
        repeat(6) { store.append(listOf(entry(it + 1, "y".repeat(200)))) }
        assertTrue(file.exists())
        store.clear()
        assertFalse(file.exists())
        assertFalse(File(temporaryFolder.root, "diagnostics.log.1").exists())
        assertTrue(store.load().isEmpty())
    }

    @Test
    fun emptyAppendDoesNothing() {
        val file = File(temporaryFolder.root, "diagnostics.log")
        val store = DiagnosticLogStore(file)
        store.append(emptyList())
        assertFalse(file.exists())
    }
}
