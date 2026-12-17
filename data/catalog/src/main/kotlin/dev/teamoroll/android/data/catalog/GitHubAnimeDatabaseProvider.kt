package dev.teamoroll.android.data.catalog

import com.google.gson.Gson
import com.google.gson.JsonParseException
import dev.teamoroll.android.core.diagnostics.DiagnosticCategory
import dev.teamoroll.android.core.diagnostics.Diagnostics
import dev.teamoroll.android.core.model.AnimeTitle
import dev.teamoroll.android.core.network.GitHubApi
import dev.teamoroll.android.domain.catalog.AnimeMetadataProvider
import dev.teamoroll.android.domain.catalog.CatalogProviderIds
import dev.teamoroll.android.domain.catalog.CatalogSort
import dev.teamoroll.android.domain.catalog.MetadataException
import dev.teamoroll.android.domain.catalog.ProviderAnime
import dev.teamoroll.android.domain.catalog.ProviderDetail
import dev.teamoroll.android.domain.catalog.ProviderEpisode
import dev.teamoroll.android.domain.catalog.ProviderHome
import dev.teamoroll.android.domain.catalog.ProviderInfo
import dev.teamoroll.android.domain.catalog.ProviderPage
import dev.teamoroll.android.domain.catalog.TopCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

/**
 * Experimental GitHub-based metadata provider.
 *
 * It uses the documented GitHub REST API to resolve the latest release of the
 * ODbL-licensed `cedya77/anime-offline-database` project, then downloads the
 * release asset `anime-offline-database-minified.json` and keeps a compact
 * in-memory index. It is a native metadata adapter, not an extension APK.
 *
 * - Off by default (`defaultEnabled = false`); disabled means no requests.
 * - Metadata only: no streaming or playback links are produced.
 * - Unauthenticated GitHub REST calls (60/hour). No token is embedded.
 * - The licence is ODbL v1.0 + DbCL v1.0; attribution is shown in Manage Sources.
 */
class GitHubAnimeDatabaseProvider(
    private val api: GitHubApi,
    private val gson: Gson,
) : AnimeMetadataProvider {

    override val info = ProviderInfo(
        id = CatalogProviderIds.GITHUB_ANIME_DATABASE,
        displayName = "GitHub Anime Database (experimental)",
        attribution = "Anime metadata from cedya77/anime-offline-database via the GitHub REST API. " +
            "Database licence: ODbL v1.0 + DbCL v1.0. TeAmoRoll is not affiliated with this project.",
        enabled = false,
        defaultEnabled = false,
        available = true,
        note = "Experimental and off by default. Uses public GitHub REST API reads (60 requests/hour without a token) " +
            "and downloads the weekly JSON database asset from the latest GitHub Release. Metadata only: no streaming " +
            "or playback links. No GitHub token is embedded. When off, no requests are made.",
        termsUrl = "https://github.com/cedya77/anime-offline-database/blob/main/LICENSE",
        websiteUrl = "https://github.com/cedya77/anime-offline-database",
    )

    private data class Snapshot(
        val releaseTag: String,
        val publishedAt: String?,
        val entries: List<GitHubAnimeEntry>,
        val byId: Map<String, GitHubAnimeEntry>,
        val genres: List<String>,
        val loadedAtMs: Long,
    )

    private val snapshot = AtomicReference<Snapshot?>(null)
    private val loadMutex = Mutex()

    override suspend fun home(): ProviderHome {
        val data = ensureLoaded()
        val byScore = data.entries.sortedByDescending { it.score ?: 0.0 }
        val byYear = data.entries.sortedWith(
            compareByDescending<GitHubAnimeEntry> { it.year ?: 0 }
                .thenByDescending { it.score ?: 0.0 }
                .thenBy { it.title.lowercase() },
        )
        return ProviderHome(
            featured = byScore.take(6).map { it.toProviderAnime() },
            trending = byYear.take(12).map { it.toProviderAnime() },
            popular = byScore.drop(6).take(12).map { it.toProviderAnime() },
            recent = byYear.take(12).map { it.toProviderAnime() },
            genres = data.genres,
        )
    }

    override suspend fun search(
        query: String,
        page: Int,
        perPage: Int,
        genres: List<String>,
        format: String?,
        year: Int?,
        sort: CatalogSort,
    ): ProviderPage {
        val data = ensureLoaded()
        val safePage = page.coerceAtLeast(1)
        val limit = perPage.coerceIn(1, 25)
        val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        val wantedGenres = genres.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val wantedFormat = format?.trim()?.uppercase()?.replace(' ', '_')?.takeIf { it.isNotEmpty() && it != "ANY" }

        val filtered = data.entries.asSequence()
            .filter { entry ->
                (tokens.isEmpty() || tokens.all { entry.searchText.contains(it) }) &&
                    (wantedFormat == null || formatMatches(entry.type, wantedFormat)) &&
                    (year == null || entry.year == year) &&
                    (wantedGenres.isEmpty() || wantedGenres.all { wanted ->
                        entry.tags.any { it.equals(wanted, ignoreCase = true) }
                    })
            }
            .toList()

        val sorted = when (sort) {
            CatalogSort.RELEVANCE -> if (tokens.isEmpty()) {
                filtered.sortedWith(compareByDescending<GitHubAnimeEntry> { it.score ?: 0.0 }.thenBy { it.title.lowercase() })
            } else {
                filtered.sortedWith(
                    compareByDescending<GitHubAnimeEntry> { relevance(it, tokens) }
                        .thenByDescending { it.score ?: 0.0 }
                        .thenBy { it.title.lowercase() },
                )
            }
            CatalogSort.POPULARITY, CatalogSort.SCORE ->
                filtered.sortedWith(compareByDescending<GitHubAnimeEntry> { it.score ?: 0.0 }.thenBy { it.title.lowercase() })
            CatalogSort.NEWEST ->
                filtered.sortedWith(
                    compareByDescending<GitHubAnimeEntry> { it.year ?: 0 }
                        .thenByDescending { it.score ?: 0.0 }
                        .thenBy { it.title.lowercase() },
                )
            CatalogSort.TITLE -> filtered.sortedBy { it.title.lowercase() }
        }

        return slice(sorted.map { it.toProviderAnime() }, safePage, limit)
    }

    override suspend fun top(category: TopCategory, page: Int, perPage: Int): ProviderPage {
        val data = ensureLoaded()
        val limit = perPage.coerceIn(1, 25)
        val entries = data.entries
        val sorted = when (category) {
            TopCategory.TRENDING, TopCategory.POPULAR ->
                entries.sortedWith(compareByDescending<GitHubAnimeEntry> { it.score ?: 0.0 }.thenBy { it.title.lowercase() })
            TopCategory.TOP_RATED ->
                entries.sortedWith(compareByDescending<GitHubAnimeEntry> { it.score ?: 0.0 }.thenBy { it.title.lowercase() })
            TopCategory.RECENT ->
                entries.sortedWith(
                    compareByDescending<GitHubAnimeEntry> { it.year ?: 0 }
                        .thenByDescending { it.score ?: 0.0 }
                        .thenBy { it.title.lowercase() },
                )
        }
        return slice(sorted.take(300).map { it.toProviderAnime() }, page.coerceAtLeast(1), limit)
    }

    override suspend fun details(providerEntryId: String): ProviderDetail {
        val data = ensureLoaded()
        val entry = data.byId[providerEntryId.trim()]
            ?: throw MetadataException("Anime was not found in the GitHub anime database.")
        val count = entry.episodes?.takeIf { it > 0 }?.coerceAtMost(3_000) ?: 0
        val episodes = (1..count).map { ProviderEpisode(number = it) }
        return ProviderDetail(anime = entry.toProviderAnime(), relations = emptyList(), episodes = episodes)
    }

    override suspend fun genres(): List<String> = ensureLoaded().genres

    /** Exposed for tests: drop the in-memory snapshot. */
    internal fun clearCache() {
        snapshot.set(null)
    }

    private suspend fun ensureLoaded(forceRefresh: Boolean = false): Snapshot {
        val now = System.currentTimeMillis()
        snapshot.get()?.let { cached ->
            if (!forceRefresh && now - cached.loadedAtMs < CACHE_TTL_MS) return cached
        }
        return loadMutex.withLock {
            val current = snapshot.get()
            val currentNow = System.currentTimeMillis()
            if (!forceRefresh && current != null && currentNow - current.loadedAtMs < CACHE_TTL_MS) {
                return@withLock current
            }
            val release = providerRequest(
                providerName = "GitHub",
                parse = { element -> GitHubDatabaseParser.parseRelease(element) },
                call = { api.latestRelease() },
            )
            val asset = release.assets.firstOrNull { asset ->
                asset.name == DATABASE_ASSET && !asset.browserDownloadUrl.isNullOrBlank()
            } ?: throw MetadataException("The latest GitHub release has no anime database asset.")
            val declaredSize = asset.size ?: 0L
            if (declaredSize > MAX_ASSET_BYTES) {
                throw MetadataException("The GitHub database asset is larger than expected.")
            }
            val entries = downloadEntries(asset.browserDownloadUrl!!)
            if (entries.isEmpty()) {
                throw MetadataException("The GitHub anime database was empty or unreadable.")
            }
            val genres = entries.asSequence()
                .flatMap { it.tags.asSequence() }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .take(50)
                .map { it.key }
            val loaded = Snapshot(
                releaseTag = release.tagName,
                publishedAt = release.publishedAt,
                entries = entries,
                byId = entries.associateBy { it.id },
                genres = genres,
                loadedAtMs = System.currentTimeMillis(),
            )
            snapshot.set(loaded)
            loaded
        }
    }

    private suspend fun downloadEntries(url: String): List<GitHubAnimeEntry> {
        return try {
            api.downloadAsset(url).use { body ->
                body.charStream().use { reader -> GitHubDatabaseParser.parseDatabase(reader) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            val code = e.code()
            Diagnostics.error(
                category = DiagnosticCategory.NETWORK,
                component = "GitHubAnimeDatabaseProvider",
                code = "GITHUB_DOWNLOAD_HTTP_$code",
                message = "GitHub anime database download failed with HTTP $code.",
                throwable = e,
            )
            throw MetadataException(
                when (code) {
                    403, 429 -> "GitHub is rate limiting requests. Try again later."
                    404 -> "The GitHub anime database asset was not found."
                    else -> "GitHub returned HTTP $code while downloading the anime database."
                },
                cause = e,
            )
        } catch (e: IOException) {
            Diagnostics.error(
                category = DiagnosticCategory.NETWORK,
                component = "GitHubAnimeDatabaseProvider",
                code = "GITHUB_DOWNLOAD_FAILED",
                message = "Could not download the GitHub anime database.",
                throwable = e,
            )
            throw MetadataException(
                "Could not download the GitHub anime database. Check your connection and try again.",
                cause = e,
            )
        } catch (e: JsonParseException) {
            Diagnostics.error(
                category = DiagnosticCategory.SOURCES,
                component = "GitHubAnimeDatabaseProvider",
                code = "GITHUB_DATABASE_UNREADABLE",
                message = "GitHub anime database response could not be parsed.",
                throwable = e,
            )
            throw MetadataException("GitHub returned an unreadable anime database file.", cause = e)
        } catch (e: IllegalStateException) {
            Diagnostics.error(
                category = DiagnosticCategory.SOURCES,
                component = "GitHubAnimeDatabaseProvider",
                code = "GITHUB_DATABASE_UNREADABLE",
                message = "GitHub anime database response could not be parsed.",
                throwable = e,
            )
            throw MetadataException("GitHub returned an unreadable anime database file.", cause = e)
        }
    }

    private fun GitHubAnimeEntry.toProviderAnime(): ProviderAnime = ProviderAnime(
        providerEntryId = id,
        title = AnimeTitle(romaji = title, english = null, native = null),
        alternativeTitles = synonyms,
        synopsis = "",
        posterUrl = pictureUrl,
        bannerUrl = null,
        genres = tags,
        averageScore = score?.let { (it * 10.0).roundToInt().coerceIn(0, 100) },
        episodeCount = episodes?.takeIf { it > 0 },
        durationMinutes = durationSeconds?.let { seconds ->
            if (seconds >= 60) (seconds / 60) else 1
        },
        status = normalizeStatus(status),
        season = season,
        seasonYear = year,
        format = normalizeFormat(type),
        studios = studios,
        externalLinks = emptyList(),
    )

    private fun relevance(entry: GitHubAnimeEntry, tokens: List<String>): Int {
        val title = entry.title.lowercase()
        val joined = tokens.joinToString(" ")
        return when {
            title == joined -> 3
            title.startsWith(joined) -> 2
            tokens.all { title.contains(it) } -> 1
            else -> 0
        }
    }

    private fun formatMatches(entryType: String?, wanted: String): Boolean {
        val normalized = entryType?.trim()?.uppercase()?.replace(' ', '_') ?: return false
        if (normalized == wanted) return true
        return wanted == "TV_SHORT" && (normalized == "TV_SPECIAL" || normalized == "SPECIAL")
    }

    private fun slice(items: List<ProviderAnime>, page: Int, perPage: Int): ProviderPage {
        val from = (page - 1) * perPage
        if (from >= items.size) return ProviderPage(emptyList(), page, hasNextPage = false)
        val end = (from + perPage).coerceAtMost(items.size)
        return ProviderPage(
            items = items.subList(from, end).toList(),
            page = page,
            hasNextPage = end < items.size,
        )
    }

    companion object {
        const val DATABASE_ASSET = "anime-offline-database-minified.json"
        const val MAX_ASSET_BYTES = 120L * 1024L * 1024L
        const val CACHE_TTL_MS = 24L * 60L * 60L * 1000L

        fun normalizeStatus(raw: String?): String? {
            val value = raw?.trim()?.lowercase() ?: return null
            if (value.isEmpty()) return null
            return when {
                value.contains("finished") -> "FINISHED"
                value.contains("upcoming") || value.contains("not yet") -> "NOT_YET_RELEASED"
                value.contains("ongoing") || value.contains("airing") || value.contains("current") -> "RELEASING"
                else -> value.uppercase().replace(' ', '_')
            }
        }

        fun normalizeFormat(raw: String?): String? {
            val value = raw?.trim()?.uppercase()?.replace(' ', '_') ?: return null
            if (value.isEmpty()) return null
            return when (value) {
                "TV", "MOVIE", "OVA", "ONA", "SPECIAL", "TV_SHORT", "MUSIC" -> value
                "TV_SPECIAL" -> "TV_SHORT"
                else -> value
            }
        }
    }
}
