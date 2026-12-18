package dev.teamoroll.android.data.catalog

import com.google.gson.JsonParseException
import dev.teamoroll.android.core.common.IoDispatcher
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
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

/**
 * Experimental GitHub-based metadata provider.
 *
 * It uses the documented GitHub REST API to resolve the latest release of the
 * ODbL-licensed `cedya77/anime-offline-database` project, then streams the
 * release asset `anime-offline-database.jsonl` line by line into a disk-backed
 * Room index. Search, pagination, home and details query SQLite; the full
 * dataset is never held in RAM.
 *
 * - Off by default (`defaultEnabled = false`); disabled means no requests.
 * - Metadata only: no streaming or playback links are produced.
 * - Unauthenticated GitHub REST calls are limited to 60/hour. The provider
 *   persists X-RateLimit-* / Retry-After state, sends ETag conditional
 *   requests, and checks for a new release at most once per refresh interval.
 * - The database is ODbL v1.0 + DbCL v1.0. Attribution to both
 *   cedya77/anime-offline-database and manami-project is shown in the app.
 */
class GitHubAnimeDatabaseProvider(
    private val api: GitHubApi,
    private val index: GitHubAnimeIndex,
    @IoDispatcher private val io: CoroutineDispatcher,
    private val clock: () -> Long = System::currentTimeMillis,
) : AnimeMetadataProvider {

    override val info = ProviderInfo(
        id = CatalogProviderIds.GITHUB_ANIME_DATABASE,
        displayName = "GitHub Anime Database (experimental)",
        attribution = "Anime metadata from cedya77/anime-offline-database, based on manami-project/anime-offline-database. " +
            "Database licence: ODbL v1.0 + DbCL v1.0; attribution to both projects and share-alike rules apply. " +
            "TeAmoRoll is not affiliated with these projects.",
        enabled = false,
        defaultEnabled = false,
        available = true,
        note = "Experimental and off by default. Uses GitHub REST API reads (60 requests/hour without a token) " +
            "with conditional ETag checks at most every 6 hours. Streams the weekly JSONL database into a local " +
            "disk index; search and pages do not keep the full dataset in memory. Metadata only: no streaming or " +
            "playback links. No GitHub token is embedded. When off, no requests are made.",
        termsUrl = "https://github.com/cedya77/anime-offline-database/blob/main/LICENSE",
        websiteUrl = "https://github.com/cedya77/anime-offline-database",
    )

    private val refreshMutex = Mutex()

    override suspend fun home(): ProviderHome {
        val meta = ensureReady()
        val generation = meta.activeGeneration
        val featured = index.top(TopCategory.TOP_RATED, 1, 6, generation).entries
        val popular = index.top(TopCategory.POPULAR, 1, 12, generation).entries
        val trending = index.top(TopCategory.TRENDING, 1, 12, generation).entries
        val recent = index.top(TopCategory.RECENT, 1, 12, generation).entries
        return ProviderHome(
            featured = featured.map { it.toProviderAnime() },
            trending = trending.map { it.toProviderAnime() },
            popular = popular.map { it.toProviderAnime() },
            recent = recent.map { it.toProviderAnime() },
            genres = meta.genres,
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
        val meta = ensureReady()
        val safePage = page.coerceAtLeast(1)
        val limit = perPage.coerceIn(1, 25)
        val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        val wantedGenres = genres.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val wantedFormat = format?.trim()?.uppercase()?.replace(' ', '_')
            ?.takeIf { it.isNotEmpty() && it != "ANY" }
        val result = index.search(
            GitHubSearchQuery(
                generation = meta.activeGeneration,
                tokens = tokens,
                genres = wantedGenres,
                format = wantedFormat,
                year = year,
                sort = sort,
                page = safePage,
                perPage = limit,
            ),
        )
        return ProviderPage(
            items = result.entries.map { it.toProviderAnime() },
            page = safePage,
            hasNextPage = result.hasNextPage,
        )
    }

    override suspend fun top(category: TopCategory, page: Int, perPage: Int): ProviderPage {
        val meta = ensureReady()
        val safePage = page.coerceAtLeast(1)
        val limit = perPage.coerceIn(1, 25)
        val result = index.top(category, safePage, limit, meta.activeGeneration)
        return ProviderPage(
            items = result.entries.map { it.toProviderAnime() },
            page = safePage,
            hasNextPage = result.hasNextPage,
        )
    }

    override suspend fun details(providerEntryId: String): ProviderDetail {
        val meta = ensureReady()
        val entry = index.findById(meta.activeGeneration, providerEntryId.trim())
            ?: throw MetadataException("Anime was not found in the GitHub anime database.")
        val count = entry.episodes?.takeIf { it > 0 }?.coerceAtMost(3_000) ?: 0
        val episodes = (1..count).map { ProviderEpisode(number = it) }
        return ProviderDetail(anime = entry.toProviderAnime(), relations = emptyList(), episodes = episodes)
    }

    override suspend fun genres(): List<String> = ensureReady().genres

    /** Exposed for tests: drop the local index and metadata. */
    internal suspend fun clearCache() {
        index.clear()
    }

    private suspend fun ensureReady(): GitHubIndexMeta {
        val now = clock()
        val current = index.meta()
        if (current.hasLocalData && now - current.lastCheckedAt < REFRESH_INTERVAL_MS) {
            return current
        }
        return refreshMutex.withLock {
            val latestNow = clock()
            val latest = index.meta()
            if (latest.hasLocalData && latestNow - latest.lastCheckedAt < REFRESH_INTERVAL_MS) {
                return@withLock latest
            }
            try {
                refresh(latest, latestNow)
            } catch (e: CancellationException) {
                throw e
            } catch (e: MetadataException) {
                if (latest.hasLocalData) {
                    // Offline, rate-limited or a bad new release: keep serving
                    // the last complete local generation and back off before
                    // trying another release check. Re-read meta so quota
                    // state persisted by the failed refresh is preserved.
                    val failedAt = clock()
                    withContext(NonCancellable) {
                        runCatching {
                            val persisted = index.meta()
                            index.putMeta(
                                persisted.copy(
                                    lastCheckedAt = failedAt,
                                    lastError = e.message,
                                ),
                            )
                        }
                    }
                    Diagnostics.warn(
                        category = DiagnosticCategory.NETWORK,
                        component = "GitHubAnimeDatabaseProvider",
                        code = "GITHUB_CACHE_FALLBACK",
                        message = "GitHub refresh failed; using the local anime database cache.",
                    )
                    latest.copy(lastCheckedAt = failedAt, lastError = e.message)
                } else {
                    throw e
                }
            }
        }
    }

    private suspend fun refresh(meta: GitHubIndexMeta, now: Long): GitHubIndexMeta {
        val quota = GitHubRateLimitPolicy.quotaOf(meta)
        GitHubRateLimitPolicy.beforeRequest(quota, now)?.let { error ->
            throw error
        }

        val response = try {
            api.latestRelease(meta.etag)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            throw networkError(e)
        }
        val receivedAt = clock()
        val headers = response.headers
        val updatedQuota = GitHubRateLimitPolicy.updateFromHeaders(quota, headers, receivedAt)

        if (response.code == 304) {
            if (!meta.hasLocalData) {
                throw MetadataException("GitHub reported no changes, but the local anime database is missing.")
            }
            val updated = GitHubRateLimitPolicy.persistQuota(
                meta = meta.copy(
                    etag = headers["ETag"] ?: meta.etag,
                    lastCheckedAt = receivedAt,
                    lastError = null,
                ),
                quota = updatedQuota,
                lastError = null,
            )
            index.putMeta(updated)
            return updated
        }

        if (!response.isSuccessful) {
            val code = response.code
            val rate = GitHubRateLimitPolicy.onFailure(quota, code, headers, receivedAt)
            if (rate != null) {
                val updated = GitHubRateLimitPolicy.persistQuota(meta, rate.quota, rate.error.message)
                index.putMeta(updated)
                throw rate.error
            }
            val updated = GitHubRateLimitPolicy.persistQuota(
                meta = meta.copy(lastError = "GitHub returned HTTP $code."),
                quota = updatedQuota,
                lastError = "GitHub returned HTTP $code.",
            )
            index.putMeta(updated)
            Diagnostics.error(
                category = DiagnosticCategory.NETWORK,
                component = "GitHubAnimeDatabaseProvider",
                code = "GITHUB_RELEASE_HTTP_$code",
                message = "GitHub release request failed with HTTP $code.",
            )
            throw MetadataException(
                when (code) {
                    404 -> "The GitHub anime database release was not found."
                    else -> "GitHub returned HTTP $code while checking the anime database."
                },
            )
        }

        val release = try {
            response.body?.let { GitHubDatabaseParser.parseRelease(it) }
                ?: throw JsonParseException("GitHub release response has no body.")
        } catch (e: JsonParseException) {
            throw invalidDataset("GitHub returned an unreadable release response.", e)
        }

        val responseEtag = headers["ETag"] ?: meta.etag
        if (meta.hasLocalData && release.tagName == meta.releaseTag) {
            val unchanged = GitHubRateLimitPolicy.persistQuota(
                meta = meta.copy(
                    publishedAt = release.publishedAt ?: meta.publishedAt,
                    etag = responseEtag,
                    lastCheckedAt = receivedAt,
                    lastError = null,
                ),
                quota = updatedQuota,
                lastError = null,
            )
            index.putMeta(unchanged)
            return unchanged
        }

        val asset = release.assets.firstOrNull { asset ->
            asset.name == DATABASE_ASSET && !asset.browserDownloadUrl.isNullOrBlank()
        } ?: throw MetadataException("The latest GitHub release has no anime database asset.")
        val declaredSize = asset.size ?: 0L
        if (declaredSize > MAX_ASSET_BYTES) {
            throw MetadataException("The GitHub database asset is larger than expected.")
        }

        val generation = maxOf(receivedAt, meta.activeGeneration + 1L)
        // Remove orphaned rows from an earlier interrupted download, but keep
        // the active generation until the new one commits.
        index.deleteGenerationsExcept(meta.activeGeneration)
        var count = 0
        val tagCounts = LinkedHashMap<String, Int>()
        var committed = false
        try {
            withContext<Unit>(io) {
                val assetResponse = try {
                    api.downloadAsset(asset.browserDownloadUrl!!)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IOException) {
                    throw downloadNetworkError(e)
                }
                if (!assetResponse.isSuccessful) {
                    val code = assetResponse.code
                    val failedAt = clock()
                    val downloadHeaders = assetResponse.headers
                    assetResponse.body?.close()
                    val rate = GitHubRateLimitPolicy.onFailure(updatedQuota, code, downloadHeaders, failedAt)
                    if (rate != null) {
                        val failedMeta = GitHubRateLimitPolicy.persistQuota(
                            meta = meta.copy(lastError = rate.error.message),
                            quota = rate.quota,
                            lastError = rate.error.message,
                        )
                        index.putMeta(failedMeta)
                        throw rate.error
                    }
                    Diagnostics.error(
                        category = DiagnosticCategory.NETWORK,
                        component = "GitHubAnimeDatabaseProvider",
                        code = "GITHUB_DOWNLOAD_HTTP_$code",
                        message = "GitHub anime database download failed with HTTP $code.",
                    )
                    throw MetadataException(downloadHttpMessage(code))
                }
                val body = assetResponse.body
                    ?: throw MetadataException("GitHub returned an empty anime database download.")
                val reader = body.charStream()
                try {
                    val batch = ArrayList<GitHubAnimeEntry>(BATCH_SIZE)
                    for (entry in GitHubDatabaseParser.jsonLines(reader)) {
                        coroutineContext.ensureActive()
                        count++
                        for (tag in entry.tags) {
                            tagCounts[tag] = (tagCounts[tag] ?: 0) + 1
                        }
                        batch += entry
                        if (batch.size >= BATCH_SIZE) {
                            index.insertEntries(generation, batch.toList())
                            batch.clear()
                        }
                    }
                    if (batch.isNotEmpty()) {
                        coroutineContext.ensureActive()
                        index.insertEntries(generation, batch.toList())
                        batch.clear()
                    }
                } finally {
                    try {
                        reader.close()
                    } catch (_: IOException) {
                    }
                    body.close()
                }
            }
            if (count == 0) {
                throw MetadataException("The GitHub anime database was empty or unreadable.")
            }
            val genres = tagCounts.entries
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .take(50)
                .map { it.key }
            val committedAt = clock()
            val completed = GitHubRateLimitPolicy.persistQuota(
                meta = meta.copy(
                    releaseTag = release.tagName,
                    publishedAt = release.publishedAt,
                    etag = responseEtag,
                    lastCheckedAt = committedAt,
                    activeGeneration = generation,
                    entryCount = count,
                    genres = genres,
                    updatedAt = committedAt,
                    lastError = null,
                ),
                quota = updatedQuota,
                lastError = null,
            )
            index.commitGeneration(generation, completed)
            committed = true
            return completed
        } catch (e: CancellationException) {
            throw e
        } catch (e: MetadataException) {
            throw e
        } catch (e: IOException) {
            throw downloadNetworkError(e)
        } catch (e: JsonParseException) {
            throw invalidDataset("GitHub returned an unreadable anime database file.", e)
        } catch (e: IllegalStateException) {
            throw invalidDataset("GitHub returned an unreadable anime database file.", e)
        } finally {
            if (!committed) {
                withContext(NonCancellable) {
                    runCatching { index.discardGeneration(generation) }
                }
            }
        }
    }

    private fun networkError(cause: IOException): MetadataException {
        Diagnostics.error(
            category = DiagnosticCategory.NETWORK,
            component = "GitHubAnimeDatabaseProvider",
            code = "GITHUB_RELEASE_FAILED",
            message = "Could not reach GitHub for the anime database release.",
            throwable = cause,
        )
        return MetadataException(
            "Could not reach GitHub. Check your connection and try again.",
            cause = cause,
        )
    }

    private fun downloadNetworkError(cause: IOException): MetadataException {
        Diagnostics.error(
            category = DiagnosticCategory.NETWORK,
            component = "GitHubAnimeDatabaseProvider",
            code = "GITHUB_DOWNLOAD_FAILED",
            message = "Could not download the GitHub anime database.",
            throwable = cause,
        )
        return MetadataException(
            "Could not download the GitHub anime database. Check your connection and try again.",
            cause = cause,
        )
    }

    private fun invalidDataset(message: String, cause: Throwable): MetadataException {
        Diagnostics.error(
            category = DiagnosticCategory.SOURCES,
            component = "GitHubAnimeDatabaseProvider",
            code = "GITHUB_DATABASE_UNREADABLE",
            message = message,
            throwable = cause,
        )
        return MetadataException(message, cause = cause)
    }

    private fun downloadHttpMessage(code: Int): String = when (code) {
        404 -> "The GitHub anime database asset was not found."
        else -> "GitHub returned HTTP $code while downloading the anime database."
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

    companion object {
        /** The repository publishes JSONL (one anime per line) and a zstd variant. */
        const val DATABASE_ASSET = "anime-offline-database.jsonl"
        const val MAX_ASSET_BYTES = 80L * 1024L * 1024L
        const val BATCH_SIZE = 250
        const val REFRESH_INTERVAL_MS = 6L * 60L * 60L * 1000L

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
