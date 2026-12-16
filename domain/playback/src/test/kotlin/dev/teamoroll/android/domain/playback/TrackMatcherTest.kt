package dev.teamoroll.android.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrackMatcherTest {

    private val tracks = listOf(
        TrackChoice("audio-1", "ja", "Japanese"),
        TrackChoice("audio-2", "en", "English"),
        TrackChoice("audio-3", "en-US", "English (US)"),
        TrackChoice("audio-4", null, "Commentary"),
    )

    @Test
    fun exactLanguageMatchIsPreferred() {
        assertEquals("audio-1", TrackMatcher.findBest(tracks, "ja")?.id)
    }

    @Test
    fun prefixLanguageMatchWorks() {
        assertEquals("audio-3", TrackMatcher.findBest(tracks, "en-us")?.id)
        assertEquals("audio-2", TrackMatcher.findBest(tracks, "en")?.id)
    }

    @Test
    fun labelMatchIsUsedWhenLanguageIsMissing() {
        assertEquals("audio-4", TrackMatcher.findBest(tracks, "commentary")?.id)
    }

    @Test
    fun blankOrUnknownPreferenceReturnsNull() {
        assertNull(TrackMatcher.findBest(tracks, null))
        assertNull(TrackMatcher.findBest(tracks, " "))
        assertNull(TrackMatcher.findBest(tracks, "de"))
        assertNull(TrackMatcher.findBest(emptyList(), "en"))
    }
}
