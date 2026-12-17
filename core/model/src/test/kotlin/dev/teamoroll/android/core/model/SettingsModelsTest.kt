package dev.teamoroll.android.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsModelsTest {

    @Test
    fun defaultSeekIntervalIsTenSeconds() {
        val settings = UserSettings()
        assertEquals(SeekInterval.TEN, settings.seekInterval)
        assertEquals(10_000L, settings.seekIntervalMs)
    }

    @Test
    fun seekIntervalOptionsExposeSecondsAndLabels() {
        assertEquals(listOf(5, 10, 15, 30, 60), SeekInterval.entries.map { it.seconds })
        assertEquals(
            listOf("5 seconds", "10 seconds", "15 seconds", "30 seconds", "60 seconds"),
            SeekInterval.entries.map { it.label },
        )
    }

    @Test
    fun seekIntervalMsMatchesSeconds() {
        assertEquals(5_000L, SeekInterval.FIVE.seconds * 1000L)
        assertEquals(10_000L, SeekInterval.TEN.seconds * 1000L)
        assertEquals(15_000L, SeekInterval.FIFTEEN.seconds * 1000L)
        assertEquals(30_000L, SeekInterval.THIRTY.seconds * 1000L)
        assertEquals(60_000L, SeekInterval.SIXTY.seconds * 1000L)
    }

    @Test
    fun doubleTapSeekEnabledDefaultsToTrue() {
        assertTrue(UserSettings().doubleTapSeekEnabled)
    }

    @Test
    fun sharedLabelWorksForButtonsOverlayAndUnknownSteps() {
        assertEquals("15 seconds", SeekInterval.labelForMillis(15_000L))
        assertEquals("60 seconds", SeekInterval.labelForMillis(60_000L))
        assertEquals("12 seconds", SeekInterval.labelForMillis(12_000L))
        assertEquals(SeekInterval.THIRTY, SeekInterval.fromMillis(30_000L))
        assertEquals(null, SeekInterval.fromMillis(7_000L))
        assertEquals(15_000L, SeekInterval.FIFTEEN.millis)
    }

    @Test
    fun seekIntervalIsPreservedInUserSettings() {
        val settings = UserSettings(seekInterval = SeekInterval.FIFTEEN, doubleTapSeekEnabled = false)
        assertEquals(SeekInterval.FIFTEEN, settings.seekInterval)
        assertEquals(15_000L, settings.seekIntervalMs)
        assertEquals(false, settings.doubleTapSeekEnabled)
    }

    @Test
    fun experimentalPlaybackProvidersAreOffByDefault() {
        assertTrue(UserSettings().enabledExperimentalPlaybackProviders.isEmpty())
        val settings = UserSettings(enabledExperimentalPlaybackProviders = setOf("public_hls_mux"))
        assertEquals(setOf("public_hls_mux"), settings.enabledExperimentalPlaybackProviders)
    }

    @Test
    fun downloadDefaultsAndOptionsArePreserved() {
        val settings = UserSettings()
        assertEquals(2, settings.safeConnectionsPerDownload)
        assertEquals(1, settings.safeSimultaneousDownloads)
        assertEquals(listOf(2, 4, 8, 16, 32), UserSettings.CONNECTION_OPTIONS)
        assertEquals(listOf(1, 2, 3), UserSettings.SIMULTANEOUS_OPTIONS)
        assertTrue(settings.wifiOnlyDownloads)
    }
}
