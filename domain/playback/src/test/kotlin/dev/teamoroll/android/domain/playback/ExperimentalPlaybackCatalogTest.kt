package dev.teamoroll.android.domain.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExperimentalPlaybackCatalogTest {

    @Test
    fun catalogIdsAreUniqueAndUrlsAreHttps() {
        val ids = ExperimentalPlaybackCatalog.sources.map { it.id }
        assertEquals(ids.size, ids.distinct().size)
        ExperimentalPlaybackCatalog.sources.forEach { source ->
            assertTrue("${source.id} uses HTTPS", source.url.startsWith("https://"))
            assertTrue(source.description.contains("Not anime", ignoreCase = true))
            assertTrue(source.name.isNotBlank())
            assertTrue(source.title.isNotBlank())
        }
    }

    @Test
    fun enabledReturnsOnlyExplicitlyEnabledSources() {
        val enabled = ExperimentalPlaybackCatalog.enabled(setOf("public_hls_mux"))
        assertEquals(listOf("public_hls_mux"), enabled.map { it.id })
        assertTrue(ExperimentalPlaybackCatalog.enabled(emptySet()).isEmpty())
    }

    @Test
    fun lookupFindsKnownAndRejectsUnknownIds() {
        assertNotNull(ExperimentalPlaybackCatalog.byId("public_dash_shaka"))
        assertNull(ExperimentalPlaybackCatalog.byId("missing"))
    }
}
