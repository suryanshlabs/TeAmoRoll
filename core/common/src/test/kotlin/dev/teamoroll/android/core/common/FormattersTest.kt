package dev.teamoroll.android.core.common

import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersTest {
    @Test
    fun durationShowsMinutesAndSeconds() {
        assertEquals("0:00", Formatters.duration(0L))
        assertEquals("1:05", Formatters.duration(65_000L))
        assertEquals("1:02:05", Formatters.duration(3_725_000L))
        assertEquals("0:00", Formatters.duration(-5_000L))
    }

    @Test
    fun bytesUseReadableUnits() {
        assertEquals("512 B", Formatters.bytes(512L))
        assertEquals("1.5 KB", Formatters.bytes(1536L))
        assertEquals("2.0 MB", Formatters.bytes(2L * 1024L * 1024L))
        assertEquals("Unknown", Formatters.bytes(null))
    }
}
