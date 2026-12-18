package dev.teamoroll.android.data.catalog

import androidx.room.withTransaction
import androidx.sqlite.db.SimpleSQLiteQuery
import dev.teamoroll.android.core.database.GitHubAnimeDao
import dev.teamoroll.android.core.database.GitHubAnimeEntryEntity
import dev.teamoroll.android.core.database.GitHubAnimeMetaEntity
import dev.teamoroll.android.core.database.TeAmoDatabase
import dev.teamoroll.android.domain.catalog.CatalogSort
import dev.teamoroll.android.domain.catalog.TopCategory
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Room-backed implementation. Entries are stored on disk and queried with
 * SQL filters, ORDER BY and LIMIT/OFFSET. A new download writes to a new
 * generation; the old generation stays active until commitGeneration().
 */
@Singleton
class RoomGitHubAnimeIndex @Inject constructor(
    private val database: TeAmoDatabase,
    private val dao: GitHubAnimeDao,
) : GitHubAnimeIndex {

    override suspend fun meta(): GitHubIndexMeta = dao.getMeta(META_KEY)?.toModel() ?: GitHubIndexMeta()

    override suspend fun putMeta(meta: GitHubIndexMeta) {
        dao.upsertMeta(meta.toEntity())
    }

    override suspend fun insertEntries(generation: Long, entries: List<GitHubAnimeEntry>) {
        if (entries.isEmpty()) return
        dao.insertEntries(entries.map { it.toEntity(generation) })
    }

    override suspend fun commitGeneration(generation: Long, meta: GitHubIndexMeta) {
        database.withTransaction {
            dao.deleteOtherGenerations(generation)
            dao.upsertMeta(meta.toEntity())
        }
    }

    override suspend fun discardGeneration(generation: Long) {
        dao.deleteGeneration(generation)
    }

    override suspend fun deleteGenerationsExcept(generation: Long) {
        dao.deleteOtherGenerations(generation)
    }

    override suspend fun search(query: GitHubSearchQuery): GitHubEntryPage {
        val where = mutableListOf("generation = ?")
        val args = mutableListOf<Any?>(query.generation)
        for (token in query.tokens) {
            where += "searchText LIKE ? ESCAPE '\\'"
            args += "%${escapeLike(token)}%"
        }
        query.format?.let { format ->
            if (format == "TV_SHORT") {
                where += "(type IN ('TV_SHORT', 'TV_SPECIAL', 'SPECIAL'))"
            } else {
                where += "type = ?"
                args += format
            }
        }
        query.year?.let { year ->
            where += "year = ?"
            args += year
        }
        for (genre in query.genres) {
            where += "tagsSearch LIKE ? ESCAPE '\\'"
            args += "%|${escapeLike(genre)}|%"
        }

        val orderArgs = mutableListOf<Any?>()
        val orderBy = when (query.sort) {
            CatalogSort.RELEVANCE -> {
                if (query.tokens.isEmpty()) {
                    "COALESCE(score, 0) DESC, titleLower ASC"
                } else {
                    val joined = query.tokens.joinToString(" ")
                    orderArgs += joined
                    orderArgs += "${escapeLike(joined)}%"
                    "CASE WHEN titleLower = ? THEN 0 WHEN titleLower LIKE ? ESCAPE '\\' THEN 1 ELSE 2 END, " +
                        "COALESCE(score, 0) DESC, titleLower ASC"
                }
            }
            CatalogSort.POPULARITY, CatalogSort.SCORE ->
                "COALESCE(score, 0) DESC, titleLower ASC"
            CatalogSort.NEWEST ->
                "COALESCE(year, 0) DESC, COALESCE(score, 0) DESC, titleLower ASC"
            CatalogSort.TITLE -> "titleLower ASC"
        }
        val page = query.page.coerceAtLeast(1)
        val limit = query.perPage.coerceIn(1, 50)
        val offset = (page - 1) * limit
        val sql = "SELECT * FROM github_anime_entries WHERE ${where.joinToString(" AND ")} " +
            "ORDER BY $orderBy LIMIT ? OFFSET ?"
        val allArgs: List<Any?> = args + orderArgs + listOf(limit + 1, offset)
        return dao.rawEntries(SimpleSQLiteQuery(sql, allArgs.toTypedArray())).toPage(limit)
    }

    override suspend fun top(
        category: TopCategory,
        page: Int,
        perPage: Int,
        generation: Long,
    ): GitHubEntryPage {
        val orderBy = when (category) {
            TopCategory.TRENDING, TopCategory.POPULAR, TopCategory.TOP_RATED ->
                "COALESCE(score, 0) DESC, COALESCE(year, 0) DESC, titleLower ASC"
            TopCategory.RECENT ->
                "COALESCE(year, 0) DESC, COALESCE(score, 0) DESC, titleLower ASC"
        }
        val safePage = page.coerceAtLeast(1)
        val limit = perPage.coerceIn(1, 50)
        val offset = (safePage - 1) * limit
        val sql = "SELECT * FROM github_anime_entries WHERE generation = ? " +
            "ORDER BY $orderBy LIMIT ? OFFSET ?"
        val args = arrayOf<Any?>(generation, limit + 1, offset)
        return dao.rawEntries(SimpleSQLiteQuery(sql, args)).toPage(limit)
    }

    override suspend fun findById(generation: Long, id: String): GitHubAnimeEntry? =
        dao.findById(generation, id)?.toModel()

    override suspend fun clear() {
        database.withTransaction {
            dao.clearEntries()
            dao.clearMeta()
        }
    }

    private fun List<GitHubAnimeEntryEntity>.toPage(limit: Int): GitHubEntryPage {
        val hasNext = size > limit
        val page = if (hasNext) take(limit) else this
        return GitHubEntryPage(entries = page.map { it.toModel() }, hasNextPage = hasNext)
    }

    private fun GitHubAnimeEntry.toEntity(generation: Long): GitHubAnimeEntryEntity {
        val cleanTags = tags.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
        return GitHubAnimeEntryEntity(
            generation = generation,
            id = id,
            title = title,
            titleLower = title.lowercase(),
            synonyms = synonyms,
            searchText = searchText,
            type = type,
            episodes = episodes,
            status = status,
            season = season,
            year = year,
            pictureUrl = pictureUrl,
            durationSeconds = durationSeconds,
            score = score,
            tags = tags,
            tagsSearch = if (cleanTags.isEmpty()) "" else "|${cleanTags.joinToString("|")}|",
            studios = studios,
        )
    }

    private fun GitHubAnimeEntryEntity.toModel(): GitHubAnimeEntry = GitHubAnimeEntry(
        id = id,
        title = title,
        synonyms = synonyms,
        type = type,
        episodes = episodes,
        status = status,
        season = season,
        year = year,
        pictureUrl = pictureUrl,
        durationSeconds = durationSeconds,
        score = score,
        tags = tags,
        studios = studios,
    )

    private fun GitHubIndexMeta.toEntity(): GitHubAnimeMetaEntity = GitHubAnimeMetaEntity(
        key = META_KEY,
        releaseTag = releaseTag,
        publishedAt = publishedAt,
        etag = etag,
        lastCheckedAt = lastCheckedAt,
        activeGeneration = activeGeneration,
        entryCount = entryCount,
        genres = genres,
        updatedAt = updatedAt,
        apiRemaining = apiRemaining,
        apiResetEpochSeconds = apiResetEpochSeconds,
        apiBlockedUntilMs = apiBlockedUntilMs,
        lastError = lastError,
    )

    private fun GitHubAnimeMetaEntity.toModel(): GitHubIndexMeta = GitHubIndexMeta(
        releaseTag = releaseTag,
        publishedAt = publishedAt,
        etag = etag,
        lastCheckedAt = lastCheckedAt,
        activeGeneration = activeGeneration,
        entryCount = entryCount,
        genres = genres,
        updatedAt = updatedAt,
        apiRemaining = apiRemaining,
        apiResetEpochSeconds = apiResetEpochSeconds,
        apiBlockedUntilMs = apiBlockedUntilMs,
        lastError = lastError,
    )

    private fun escapeLike(value: String): String = buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '\\', '%', '_' -> {
                    append('\\')
                    append(ch)
                }
                else -> append(ch)
            }
        }
    }

    companion object {
        private const val META_KEY = "default"
    }
}
