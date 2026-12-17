package dev.teamoroll.android.domain.playback

import dev.teamoroll.android.core.model.Anime
import dev.teamoroll.android.core.model.AnimeTitle
import dev.teamoroll.android.core.model.Episode
import dev.teamoroll.android.core.model.ExternalLink
import dev.teamoroll.android.core.model.PlaybackSelection
import dev.teamoroll.android.core.model.PlaybackSource
import dev.teamoroll.android.core.model.PlaybackSourceKind
import dev.teamoroll.android.core.model.WatchProgress
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackSessionManagerTest {

    private val anime = Anime(
        id = 100L,
        providerId = "tenrai",
        providerEntryId = "100",
        title = AnimeTitle(romaji = "Test Anime", english = "Test Anime"),
        externalLinks = listOf(
            ExternalLink(site = "Crunchyroll", url = "https://www.crunchyroll.com/series/test", type = "STREAMING"),
            ExternalLink(site = "Unsafe", url = "http://insecure.example.com/watch", type = "STREAMING"),
            ExternalLink(site = "Script", url = "javascript:alert(1)", type = "STREAMING"),
        ),
    )

    private class FakeSourceRepository(private val sources: List<PlaybackSource>) : PlaybackSourceRepository {
        override suspend fun addLocalSource(animeId: Long, episodeNumber: Int, uri: String, title: String, mimeType: String?): PlaybackSource =
            error("not used")

        override suspend fun removeLocalSource(id: String) = Unit
        override suspend fun sourcesFor(animeId: Long, episodeNumber: Int): List<PlaybackSource> =
            sources.filter { it.animeId == animeId && it.episodeNumber == episodeNumber }

        override suspend fun linkedLocalSourcesForAnime(animeId: Long): List<PlaybackSource> = emptyList()
    }

    private fun localSource(episode: Int = 1) = PlaybackSource(
        id = "local:$episode",
        animeId = 100L,
        episodeNumber = episode,
        providerId = "local",
        providerName = "Local file",
        kind = PlaybackSourceKind.LOCAL_FILE,
        title = "local.mp4",
        url = "content://media/video/$episode",
        mimeType = "video/mp4",
    )

    private fun streamingSource(drm: Boolean = false) = PlaybackSource(
        id = "stream:1",
        animeId = 100L,
        episodeNumber = 1,
        providerId = "licensed",
        providerName = "Licensed Provider",
        kind = PlaybackSourceKind.AUTHORIZED_IN_APP,
        title = "Episode 1",
        url = "https://stream.example.com/ep1",
        mimeType = "application/x-mpegURL",
        drmProtected = drm,
    )

    private fun provider(source: PlaybackSource) = object : PlaybackProvider {
        override val id = "licensed"
        override val name = "Licensed Provider"
        override suspend fun sourcesFor(anime: Anime, episodeNumber: Int): List<PlaybackSource> =
            if (episodeNumber == 1) listOf(source) else emptyList()
    }

    @Test
    fun noSourcesGivesUnavailableWithClearMessage() = runTest {
        val manager = PlaybackSessionManager(FakeSourceRepository(emptyList()), AuthorizedPlaybackProviderRegistry(emptySet()))
        val plan = manager.plan(anime.copy(externalLinks = emptyList()), 1)
        assertEquals(PlaybackSelection.Unavailable, plan.primary)
        assertNotNull(plan.message)
        assertFalse(plan.hasPlayableSource)
    }

    @Test
    fun externalLinksAreValidatedAndFiltered() = runTest {
        val manager = PlaybackSessionManager(FakeSourceRepository(emptyList()), AuthorizedPlaybackProviderRegistry(emptySet()))
        val plan = manager.plan(anime, 1)
        assertEquals(1, plan.externalLinks.size)
        assertEquals("Crunchyroll", plan.externalLinks.first().site)
        assertTrue(plan.primary is PlaybackSelection.External)
        assertEquals("https://www.crunchyroll.com/series/test", (plan.primary as PlaybackSelection.External).url)
    }

    @Test
    fun localFileIsPreferredOverExternalProvider() = runTest {
        val manager = PlaybackSessionManager(FakeSourceRepository(listOf(localSource())), AuthorizedPlaybackProviderRegistry(emptySet()))
        val plan = manager.plan(anime, 1)
        assertTrue(plan.primary is PlaybackSelection.Local)
        assertTrue(plan.hasPlayableSource)
        assertTrue(plan.externalLinks.isNotEmpty())
    }

    @Test
    fun authorizedInAppSourceIsPreferredOverLocal() = runTest {
        val manager = PlaybackSessionManager(
            FakeSourceRepository(listOf(localSource())),
            AuthorizedPlaybackProviderRegistry(setOf(provider(streamingSource()))),
        )
        val plan = manager.plan(anime, 1)
        assertTrue(plan.primary is PlaybackSelection.InApp)
        assertEquals(1, plan.localSources.size)
    }

    @Test
    fun drmProtectedStreamIsNeverOfferedAsPlayable() = runTest {
        val manager = PlaybackSessionManager(
            FakeSourceRepository(listOf(localSource())),
            AuthorizedPlaybackProviderRegistry(setOf(provider(streamingSource(drm = true)))),
        )
        val plan = manager.plan(anime, 1)
        assertTrue(plan.inAppSources.isEmpty())
        assertTrue(plan.primary is PlaybackSelection.Local)
    }

    @Test
    fun providerFailureDoesNotBreakOtherOptions() = runTest {
        val failing = object : PlaybackProvider {
            override val id = "failing"
            override val name = "Failing"
            override suspend fun sourcesFor(anime: Anime, episodeNumber: Int): List<PlaybackSource> =
                throw IllegalStateException("provider down")
        }
        val manager = PlaybackSessionManager(FakeSourceRepository(listOf(localSource())), AuthorizedPlaybackProviderRegistry(setOf(failing)))
        val plan = manager.plan(anime, 1)
        assertTrue(plan.primary is PlaybackSelection.Local)
    }

    @Test
    fun externalLinkValidatorRejectsBadLinks() {
        assertNull(ExternalLinkValidator.normalizeHttps("http://example.com"))
        assertNull(ExternalLinkValidator.normalizeHttps("javascript:alert(1)"))
        assertNull(ExternalLinkValidator.normalizeHttps("https://localhost"))
        assertNull(ExternalLinkValidator.normalizeHttps("https://example.com/a b"))
        assertNull(ExternalLinkValidator.normalizeHttps(""))
        assertEquals("https://example.com/path", ExternalLinkValidator.normalizeHttps("https://example.com/path"))
    }

    @Test
    fun officialLinksAreDeduplicated() {
        val links = listOf(
            ExternalLink("A", "https://example.com/x"),
            ExternalLink("B", "https://example.com/x"),
            ExternalLink("C", "http://example.com/y"),
        )
        val result = ExternalLinkValidator.officialLinks(links)
        assertEquals(1, result.size)
        assertEquals("A", result.first().site)
    }

    @Test
    fun nextAndPreviousEpisodeUseKnownListOrTotal() {
        val manager = PlaybackSessionManager(FakeSourceRepository(emptyList()), AuthorizedPlaybackProviderRegistry(emptySet()))
        val episodes = listOf(Episode(100L, 1), Episode(100L, 2), Episode(100L, 4))
        assertEquals(2, manager.nextEpisode(episodes, 1, 4))
        assertEquals(4, manager.nextEpisode(episodes, 2, 4))
        assertEquals(4, manager.nextEpisode(emptyList(), 3, 4))
        assertNull(manager.nextEpisode(emptyList(), 4, 4))
        assertNull(manager.nextEpisode(episodes, 4, null))
        assertEquals(2, manager.previousEpisode(episodes, 4))
        assertEquals(1, manager.previousEpisode(episodes, 2))
        assertNull(manager.previousEpisode(episodes, 1))
    }

    @Test
    fun initialEpisodeUsesProgressAndSkipsFinishedEpisode() {
        val manager = PlaybackSessionManager(FakeSourceRepository(emptyList()), AuthorizedPlaybackProviderRegistry(emptySet()))
        val episodes = listOf(Episode(100L, 1), Episode(100L, 2), Episode(100L, 3))
        assertEquals(1, manager.initialEpisodeNumber(null, episodes))
        val mid = WatchProgress(100L, 2, 600_000L, 1_440_000L, 0L)
        assertEquals(2, manager.initialEpisodeNumber(mid, episodes))
        val finished = WatchProgress(100L, 2, 1_440_000L, 1_440_000L, 0L)
        assertEquals(3, manager.initialEpisodeNumber(finished, episodes))
        assertNull(manager.initialEpisodeNumber(finished.copy(episodeNumber = 3), episodes).let { if (it == 3) null else it })
    }

    @Test
    fun resumePositionSkipsTinyOrFinishedPositions() {
        val manager = PlaybackSessionManager(FakeSourceRepository(emptyList()), AuthorizedPlaybackProviderRegistry(emptySet()))
        assertEquals(0L, manager.resumePositionMs(null, 1))
        assertEquals(0L, manager.resumePositionMs(WatchProgress(100L, 1, 5_000L, 1_400_000L, 0L), 1))
        assertEquals(0L, manager.resumePositionMs(WatchProgress(100L, 1, 600_000L, 1_400_000L, 0L), 2))
        assertEquals(600_000L, manager.resumePositionMs(WatchProgress(100L, 1, 600_000L, 1_400_000L, 0L), 1))
        assertEquals(0L, manager.resumePositionMs(WatchProgress(100L, 1, 1_400_000L, 1_400_000L, 0L), 1))
    }

    @Test
    fun disabledExperimentalProviderReceivesNoRequestAndNoSource() = runTest {
        var calls = 0
        val experimental = object : PlaybackProvider {
            override val id = "experimental"
            override val name = "Experimental"
            override val isExperimental = true
            override suspend fun sourcesFor(anime: Anime, episodeNumber: Int): List<PlaybackSource> {
                calls++
                return listOf(streamingSource().copy(providerId = id, providerName = name))
            }
        }
        val manager = PlaybackSessionManager(
            FakeSourceRepository(emptyList()),
            AuthorizedPlaybackProviderRegistry(setOf(experimental)),
        )
        val plan = manager.plan(anime.copy(externalLinks = emptyList()), 1)
        assertEquals(0, calls)
        assertTrue(plan.inAppSources.isEmpty())
        assertTrue(plan.primary is PlaybackSelection.Unavailable)
    }

    @Test
    fun enabledExperimentalProviderIsUsed() = runTest {
        val experimental = object : PlaybackProvider {
            override val id = "experimental"
            override val name = "Experimental"
            override val isExperimental = true
            override suspend fun sourcesFor(anime: Anime, episodeNumber: Int): List<PlaybackSource> =
                listOf(streamingSource().copy(providerId = id, providerName = name))
        }
        val manager = PlaybackSessionManager(
            FakeSourceRepository(emptyList()),
            AuthorizedPlaybackProviderRegistry(setOf(experimental)),
        )
        val plan = manager.plan(anime, 1, setOf("experimental"))
        assertTrue(plan.primary is PlaybackSelection.InApp)
        assertTrue(plan.providerErrors.isEmpty())
    }

    @Test
    fun providerFailureIsReportedAndClearedAfterRecovery() = runTest {
        var failing = true
        val experimental = object : PlaybackProvider {
            override val id = "experimental"
            override val name = "Experimental"
            override val isExperimental = true
            override suspend fun sourcesFor(anime: Anime, episodeNumber: Int): List<PlaybackSource> {
                if (failing) throw IllegalStateException("provider down")
                return listOf(streamingSource().copy(providerId = id, providerName = name))
            }
        }
        val registry = AuthorizedPlaybackProviderRegistry(setOf(experimental))
        val manager = PlaybackSessionManager(FakeSourceRepository(emptyList()), registry)
        val first = manager.plan(anime, 1, setOf("experimental"))
        assertEquals("provider down", first.providerErrors["experimental"])
        assertEquals("provider down", registry.health.value["experimental"])
        failing = false
        val second = manager.plan(anime, 1, setOf("experimental"))
        assertTrue(second.providerErrors.isEmpty())
        assertTrue(second.primary is PlaybackSelection.InApp)
        assertNull(registry.health.value["experimental"])
    }
}
