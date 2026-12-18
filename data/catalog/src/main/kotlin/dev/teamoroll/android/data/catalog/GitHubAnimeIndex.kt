package dev.teamoroll.android.data.catalog

import dev.teamoroll.android.domain.catalog.CatalogSort
import dev.teamoroll.android.domain.catalog.TopCategory

/** Persisted metadata and rate-limit state for the GitHub anime index. */
data class GitHubIndexMeta(
    val releaseTag: String? = null,
    val publishedAt: String? = null,
    val etag: String? = null,
    val lastCheckedAt: Long = 0L,
    val activeGeneration: Long = 0L,
    val entryCount: Int = 0,
    val genres: List<String> = emptyList(),
    val updatedAt: Long = 0L,
    val apiRemaining: Int? = null,
    val apiResetEpochSeconds: Long? = null,
    val apiBlockedUntilMs: Long = 0L,
    val lastError: String? = null,
) {
    val hasLocalData: Boolean get() = activeGeneration > 0L && entryCount > 0
}

data class GitHubEntryPage(
    val entries: List<GitHubAnimeEntry>,
    val hasNextPage: Boolean,
)

data class GitHubSearchQuery(
    val generation: Long,
    val tokens: List<String>,
    val genres: List<String>,
    val format: String?,
    val year: Int?,
    val sort: CatalogSort,
    val page: Int,
    val perPage: Int,
)

/**
 * Disk-backed index of the optional GitHub anime dataset. Implementations must
 * query with SQL/LIMIT style pagination and must never require the whole
 * dataset in memory.
 */
interface GitHubAnimeIndex {
    suspend fun meta(): GitHubIndexMeta
    suspend fun putMeta(meta: GitHubIndexMeta)
    suspend fun insertEntries(generation: Long, entries: List<GitHubAnimeEntry>)
    suspend fun commitGeneration(generation: Long, meta: GitHubIndexMeta)
    suspend fun discardGeneration(generation: Long)
    suspend fun deleteGenerationsExcept(generation: Long)
    suspend fun search(query: GitHubSearchQuery): GitHubEntryPage
    suspend fun top(category: TopCategory, page: Int, perPage: Int, generation: Long): GitHubEntryPage
    suspend fun findById(generation: Long, id: String): GitHubAnimeEntry?
    suspend fun clear()
}
