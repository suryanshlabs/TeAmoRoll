package dev.teamoroll.android.domain.playback

import dev.teamoroll.android.core.model.Anime
import dev.teamoroll.android.core.model.Episode
import dev.teamoroll.android.core.model.ExternalLink
import dev.teamoroll.android.core.model.PlaybackMode
import dev.teamoroll.android.core.model.PlaybackPlan
import dev.teamoroll.android.core.model.PlaybackSelection
import dev.teamoroll.android.core.model.PlaybackSource
import dev.teamoroll.android.core.model.PlaybackSourceKind
import dev.teamoroll.android.core.model.WatchProgress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.net.URI

interface PlaybackSourceRepository {
    suspend fun addLocalSource(
        animeId: Long,
        episodeNumber: Int,
        uri: String,
        title: String,
        mimeType: String? = null,
    ): PlaybackSource

    suspend fun removeLocalSource(id: String)
    suspend fun sourcesFor(animeId: Long, episodeNumber: Int): List<PlaybackSource>
    suspend fun linkedLocalSourcesForAnime(animeId: Long): List<PlaybackSource>
}

/**
 * Optional adapter for a licensed, authorised in-app streaming provider.
 *
 * No adapter is bundled because no provider currently permits this app to
 * stream its catalogue. Every implementation must document its official site,
 * developer documentation, authorised integration method, playback methods,
 * region limits, offline download permission and audio/subtitle support.
 * Metadata catalogue providers must never implement this interface.
 */
interface PlaybackProvider {
    val id: String
    val name: String
    val officialWebsite: String get() = ""
    val developerDocumentation: String get() = ""
    val integrationMethod: String get() = "Authorized in-app Media3 playback"
    val playbackMethods: List<String> get() = listOf("Authorized in-app Media3 playback")
    val regionRestrictions: String get() = "Not documented"
    val offlineDownloadAllowed: Boolean get() = false
    val audioSubtitleSupport: String get() = "Not documented"
    /** Experimental providers are disabled by default and listed separately. */
    val isExperimental: Boolean get() = false
    suspend fun sourcesFor(anime: Anime, episodeNumber: Int): List<PlaybackSource>
}

/**
 * Registry for authorised playback providers only. It is deliberately separate
 * from AnimeMetadataProviderRegistry. An empty registry means no online
 * streaming integration exists; it is never reported as a working stream.
 *
 * Provider errors are kept in memory so Manage Sources can show a failure and
 * clear it after a later successful call.
 */
class AuthorizedPlaybackProviderRegistry(private val providers: Set<PlaybackProvider>) {
    private val _health = MutableStateFlow<Map<String, String>>(emptyMap())
    val health: StateFlow<Map<String, String>> = _health.asStateFlow()

    fun providers(): List<PlaybackProvider> = providers.sortedBy { it.id }

    fun reportSuccess(providerId: String) {
        _health.update { current -> current - providerId }
    }

    fun reportFailure(providerId: String, message: String) {
        _health.update { current -> current + (providerId to message) }
    }

    fun clearError(providerId: String) {
        _health.update { current -> current - providerId }
    }
}

/** Validates external playback links. Only HTTPS links with a real host are accepted. */
object ExternalLinkValidator {
    fun normalizeHttps(rawUrl: String?): String? {
        val url = rawUrl?.trim() ?: return null
        if (url.isEmpty() || url.any { it.isWhitespace() || it.isISOControl() }) return null
        return try {
            val uri = URI(url)
            if (!uri.scheme.equals("https", ignoreCase = true)) return null
            val host = uri.host?.lowercase() ?: return null
            if (!host.contains('.') || host.startsWith('.') || host.endsWith('.')) return null
            uri.toASCIIString()
        } catch (_: Exception) {
            null
        }
    }

    fun officialLinks(links: List<ExternalLink>): List<ExternalLink> =
        links.mapNotNull { link ->
            val url = normalizeHttps(link.url) ?: return@mapNotNull null
            link.copy(url = url, site = link.site.trim().ifEmpty { "Official provider" })
        }.distinctBy { it.url }
}

/**
 * Resolves which playback options exist for an episode and chooses the primary
 * option. It never creates a source from an unofficial scrape.
 */
class PlaybackSessionManager(
    private val sourceRepository: PlaybackSourceRepository,
    private val providerRegistry: AuthorizedPlaybackProviderRegistry,
) {
    suspend fun plan(
        anime: Anime,
        episodeNumber: Int,
        enabledExperimentalProviderIds: Set<String> = emptySet(),
    ): PlaybackPlan {
        val providerErrors = linkedMapOf<String, String>()
        val inApp = buildList {
            providerRegistry.providers().forEach { provider ->
                if (provider.isExperimental && provider.id !in enabledExperimentalProviderIds) {
                    return@forEach
                }
                try {
                    val sources = provider.sourcesFor(anime, episodeNumber)
                    providerRegistry.reportSuccess(provider.id)
                    addAll(sources)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val message = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                    providerErrors[provider.id] = message
                    providerRegistry.reportFailure(provider.id, message)
                }
            }
        }.filter {
            it.kind == PlaybackSourceKind.AUTHORIZED_IN_APP && !it.url.isNullOrBlank() && !it.drmProtected
        }

        val locals = runCatching { sourceRepository.sourcesFor(anime.id, episodeNumber) }
            .getOrDefault(emptyList())
            .filter { !it.url.isNullOrBlank() }

        val external = ExternalLinkValidator.officialLinks(anime.externalLinks)
        val primary: PlaybackSelection = when {
            inApp.isNotEmpty() -> PlaybackSelection.InApp(inApp.first())
            locals.isNotEmpty() -> PlaybackSelection.Local(locals.first())
            external.isNotEmpty() -> PlaybackSelection.External(external.first().site, external.first().url)
            else -> PlaybackSelection.Unavailable
        }
        val message = if (primary is PlaybackSelection.Unavailable) {
            "No authorised in-app stream is available. Link a local video file or open an official provider link."
        } else {
            null
        }
        return PlaybackPlan(
            inAppSources = inApp,
            localSources = locals,
            externalLinks = external,
            primary = primary,
            message = message,
            providerErrors = providerErrors,
        )
    }

    fun nextEpisode(episodes: List<Episode>, current: Int, totalEpisodes: Int?): Int? {
        val knownNext = episodes.filter { it.number > current }.minOfOrNull { it.number }
        if (knownNext != null) return knownNext
        val total = totalEpisodes ?: return null
        return if (current in 1 until total) current + 1 else null
    }

    fun previousEpisode(episodes: List<Episode>, current: Int): Int? {
        if (current <= 1) return null
        val knownPrev = episodes.filter { it.number < current }.maxOfOrNull { it.number }
        return knownPrev ?: (current - 1)
    }

    fun initialEpisodeNumber(progress: WatchProgress?, episodes: List<Episode>): Int {
        val known = episodes.map { it.number }.toSet()
        val total = known.maxOrNull()
        if (progress == null) return known.minOrNull() ?: 1
        if (!progress.isFinished) return progress.episodeNumber
        val nextKnown = known.filter { it > progress.episodeNumber }.minOrNull()
        if (nextKnown != null) return nextKnown
        val candidate = progress.episodeNumber + 1
        return if (total == null || candidate <= total) candidate else progress.episodeNumber
    }

    /** Resume position, skipping tiny or almost-finished positions. */
    fun resumePositionMs(progress: WatchProgress?, episodeNumber: Int): Long {
        if (progress == null || progress.episodeNumber != episodeNumber) return 0L
        if (progress.durationMs <= 0L) return progress.positionMs.coerceAtLeast(0L)
        if (progress.isFinished) return 0L
        if (progress.positionMs < 10_000L) return 0L
        return progress.positionMs.coerceAtMost(progress.durationMs)
    }
}

/** Playback mode reported to history for a given source kind. */
fun PlaybackSource.toPlaybackMode(): PlaybackMode = when (kind) {
    PlaybackSourceKind.AUTHORIZED_IN_APP -> PlaybackMode.IN_APP
    PlaybackSourceKind.LOCAL_FILE -> PlaybackMode.LOCAL
    PlaybackSourceKind.EXPORTED_FILE,
    PlaybackSourceKind.MANAGED_OFFLINE,
    -> PlaybackMode.OFFLINE
}
