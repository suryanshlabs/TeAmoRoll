package dev.teamoroll.android.domain.playback

import dev.teamoroll.android.core.model.ExternalLink
import dev.teamoroll.android.core.model.PlaybackPlan
import dev.teamoroll.android.core.model.PlaybackSelection
import dev.teamoroll.android.core.model.PlaybackSource
import dev.teamoroll.android.core.model.PlaybackSourceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WhereToWatchBuilderTest {

    private fun plan(
        inApp: List<PlaybackSource> = emptyList(),
        local: List<PlaybackSource> = emptyList(),
        external: List<ExternalLink> = emptyList(),
    ) = PlaybackPlan(
        inAppSources = inApp,
        localSources = local,
        externalLinks = external,
        primary = PlaybackSelection.Unavailable,
        message = null,
    )

    private fun source(
        id: String,
        kind: PlaybackSourceKind,
        providerName: String = "Provider",
        drm: Boolean = false,
    ) = PlaybackSource(
        id = id,
        animeId = 1L,
        episodeNumber = 1,
        providerId = "p",
        providerName = providerName,
        kind = kind,
        title = "Episode 1",
        url = "https://example.com/video",
        downloadable = false,
        drmProtected = drm,
    )

    @Test
    fun emptyPlanShowsUnavailableMessageAndNoOptions() {
        val result = WhereToWatchBuilder.build(plan())
        assertTrue(result.options.isEmpty())
        assertNotNull(result.unavailableMessage)
        assertTrue(result.unavailableMessage!!.contains("No verified watch option"))
    }

    @Test
    fun authorisedInAppSourceIsListedFirst() {
        val result = WhereToWatchBuilder.build(
            plan(
                inApp = listOf(source("a1", PlaybackSourceKind.AUTHORIZED_IN_APP, "Official App")),
                external = listOf(ExternalLink("Crunchyroll", "https://crunchyroll.com/show")),
            ),
        )
        assertEquals(WatchSourceKind.AUTHORIZED_IN_APP, result.options.first().kind)
        assertEquals("Official App", result.options.first().name)
        assertNull(result.unavailableMessage)
    }

    @Test
    fun drmProtectedSourceIsNeverListed() {
        val result = WhereToWatchBuilder.build(
            plan(inApp = listOf(source("drm", PlaybackSourceKind.AUTHORIZED_IN_APP, drm = true))),
        )
        assertTrue(result.options.isEmpty())
        assertNotNull(result.unavailableMessage)
    }

    @Test
    fun localSourceBecomesOnDeviceOption() {
        val result = WhereToWatchBuilder.build(
            plan(local = listOf(source("l1", PlaybackSourceKind.LOCAL_FILE))),
        )
        assertEquals(1, result.options.size)
        assertEquals(WatchSourceKind.LOCAL_OR_DOWNLOAD, result.options.first().kind)
        assertTrue(result.options.first().detail.contains("1 local or downloaded"))
    }

    @Test
    fun externalLinksAreKeptWithTheirUrlAndDeduplicated() {
        val result = WhereToWatchBuilder.build(
            plan(
                external = listOf(
                    ExternalLink("Crunchyroll", "https://crunchyroll.com/show"),
                    ExternalLink("Crunchyroll", "https://crunchyroll.com/show"),
                    ExternalLink("Netflix", "https://netflix.com/title/1"),
                ),
            ),
        )
        assertEquals(2, result.options.size)
        assertTrue(result.options.all { it.kind == WatchSourceKind.OFFICIAL_EXTERNAL })
        assertEquals("https://crunchyroll.com/show", result.options.first().url)
        assertTrue(result.options.first().detail.contains("outside TeAmoRoll"))
    }
}
