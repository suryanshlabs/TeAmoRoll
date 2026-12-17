package dev.teamoroll.android.data.library

import dev.teamoroll.android.core.common.IoDispatcher
import dev.teamoroll.android.core.database.AnimeDao
import dev.teamoroll.android.core.database.AnimeEntity
import dev.teamoroll.android.core.database.ContinueWatchingRow
import dev.teamoroll.android.core.database.HistoryRow
import dev.teamoroll.android.core.database.LibraryDao
import dev.teamoroll.android.core.database.PlaybackHistoryEntity
import dev.teamoroll.android.core.database.WatchProgressEntity
import dev.teamoroll.android.core.database.WatchlistEntity
import dev.teamoroll.android.core.database.WatchlistRow
import dev.teamoroll.android.core.diagnostics.DiagnosticCategory
import dev.teamoroll.android.core.diagnostics.Diagnostics
import dev.teamoroll.android.core.model.Anime
import dev.teamoroll.android.core.model.AnimeTitle
import dev.teamoroll.android.core.model.ContinueWatching
import dev.teamoroll.android.core.model.EpisodeWatchState
import dev.teamoroll.android.core.model.HistoryEntry
import dev.teamoroll.android.core.model.LibraryEntry
import dev.teamoroll.android.core.model.LibraryStatus
import dev.teamoroll.android.core.model.PlaybackMode
import dev.teamoroll.android.core.model.WatchProgress
import dev.teamoroll.android.domain.library.LibraryRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibraryRepositoryImpl @Inject constructor(
    private val libraryDao: LibraryDao,
    private val animeDao: AnimeDao,
    @IoDispatcher private val io: CoroutineDispatcher,
) : LibraryRepository {

    override fun observeWatchlist(status: LibraryStatus?): Flow<List<LibraryEntry>> {
        val source = if (status == null) {
            libraryDao.observeWatchlistRows()
        } else {
            libraryDao.observeWatchlistRowsByStatus(status.name)
        }
        return source.map { rows -> rows.map { it.toDomain() } }
    }

    override fun observeFavorites(): Flow<List<LibraryEntry>> =
        libraryDao.observeFavoriteRows().map { rows -> rows.map { it.toDomain() } }

    override fun observeEntry(animeId: Long): Flow<LibraryEntry?> =
        libraryDao.observeEntryRow(animeId).map { it?.toDomain() }

    override fun observeProgress(animeId: Long): Flow<WatchProgress?> =
        libraryDao.observeProgress(animeId).map { entity ->
            entity?.let {
                WatchProgress(
                    animeId = it.animeId,
                    episodeNumber = it.episodeNumber,
                    positionMs = it.positionMs,
                    durationMs = it.durationMs,
                    updatedAt = it.updatedAt,
                )
            }
        }

    override fun observeContinueWatching(limit: Int): Flow<List<ContinueWatching>> =
        libraryDao.observeContinueWatching(limit.coerceIn(1, 50)).map { rows ->
            rows.map { it.toDomain() }
        }

    override fun observeHistory(limit: Int): Flow<List<HistoryEntry>> =
        libraryDao.observeHistory(limit.coerceIn(1, 500)).map { rows ->
            rows.map { it.toDomain() }
        }

    override suspend fun setStatus(anime: Anime, status: LibraryStatus) = withContext(io) {
        ensureAnime(anime)
        val now = System.currentTimeMillis()
        val existing = libraryDao.getWatchlistEntry(anime.id)
        libraryDao.upsertWatchlist(
            WatchlistEntity(
                animeId = anime.id,
                status = status.name,
                favorite = existing?.favorite ?: false,
                addedAt = existing?.addedAt ?: now,
                updatedAt = now,
            ),
        )
    }

    override suspend fun removeFromWatchlist(animeId: Long) = withContext(io) {
        libraryDao.deleteWatchlist(animeId)
    }

    override suspend fun toggleFavorite(anime: Anime) = withContext(io) {
        ensureAnime(anime)
        val now = System.currentTimeMillis()
        val existing = libraryDao.getWatchlistEntry(anime.id)
        if (existing == null) {
            libraryDao.upsertWatchlist(
                WatchlistEntity(
                    animeId = anime.id,
                    status = LibraryStatus.PLAN_TO_WATCH.name,
                    favorite = true,
                    addedAt = now,
                    updatedAt = now,
                ),
            )
        } else {
            libraryDao.setFavorite(anime.id, !existing.favorite, now)
        }
    }

    override suspend fun saveProgress(
        animeId: Long,
        episodeNumber: Int,
        positionMs: Long,
        durationMs: Long,
        completed: Boolean,
    ) = withContext(io) {
        if (animeId <= 0L) return@withContext
        val duration = durationMs.coerceAtLeast(0L)
        val clamped = if (completed) {
            duration
        } else {
            val max = if (duration > 0L) duration else Long.MAX_VALUE
            positionMs.coerceIn(0L, max)
        }
        val now = System.currentTimeMillis()
        libraryDao.upsertProgress(
            WatchProgressEntity(
                animeId = animeId,
                episodeNumber = episodeNumber.coerceAtLeast(1),
                positionMs = clamped,
                durationMs = duration,
                updatedAt = now,
            ),
        )
    }

    override suspend fun progressFor(animeId: Long, episodeNumber: Int): WatchProgress? = withContext(io) {
        val row = libraryDao.getProgress(animeId) ?: return@withContext null
        if (row.episodeNumber != episodeNumber) return@withContext null
        WatchProgress(row.animeId, row.episodeNumber, row.positionMs, row.durationMs, row.updatedAt)
    }

    override suspend fun episodeWatchStates(
        animeId: Long,
        episodeCount: Int,
    ): Map<Int, EpisodeWatchState> = withContext(io) {
        if (episodeCount <= 0) return@withContext emptyMap()
        val progress = libraryDao.getProgress(animeId) ?: return@withContext emptyMap()
        val model = WatchProgress(
            progress.animeId,
            progress.episodeNumber,
            progress.positionMs,
            progress.durationMs,
            progress.updatedAt,
        )
        buildMap {
            for (number in 1..episodeCount.coerceAtMost(5_000)) {
                put(
                    number,
                    when {
                        number < progress.episodeNumber -> EpisodeWatchState.WATCHED
                        number == progress.episodeNumber && model.isFinished -> EpisodeWatchState.WATCHED
                        number == progress.episodeNumber && progress.positionMs > 0L -> EpisodeWatchState.IN_PROGRESS
                        else -> EpisodeWatchState.UNWATCHED
                    },
                )
            }
        }
    }

    override suspend fun recordPlayback(
        animeId: Long,
        episodeNumber: Int,
        episodeTitle: String?,
        mode: PlaybackMode,
    ): Unit = withContext(io) {
        if (animeId <= 0L) return@withContext
        runCatching {
            libraryDao.insertHistory(
                PlaybackHistoryEntity(
                    animeId = animeId,
                    episodeNumber = episodeNumber,
                    episodeTitle = episodeTitle,
                    playbackMode = mode.name,
                    watchedAt = System.currentTimeMillis(),
                ),
            )
        }.onFailure { error ->
            Diagnostics.error(
                category = DiagnosticCategory.STORAGE,
                component = "LibraryRepositoryImpl",
                code = "DATABASE_WRITE_FAILED",
                message = "Could not save playback history.",
                throwable = error,
            )
        }
        Unit
    }

    override suspend fun deleteHistory(id: Long) = withContext(io) {
        libraryDao.deleteHistory(id)
    }

    override suspend fun clearHistory() = withContext(io) {
        libraryDao.clearHistory()
    }

    private suspend fun ensureAnime(anime: Anime) {
        if (animeDao.getAnime(anime.id) != null) return
        animeDao.upsertAnime(
            AnimeEntity(
                id = anime.id,
                providerId = anime.providerId,
                providerEntryId = anime.providerEntryId,
                romajiTitle = anime.title.romaji,
                englishTitle = anime.title.english,
                nativeTitle = anime.title.native,
                normalizedTitle = anime.title.romaji.lowercase().trim(),
                synopsis = anime.synopsis,
                posterUrl = anime.posterUrl,
                bannerUrl = anime.bannerUrl,
                genres = anime.genres,
                averageScore = anime.averageScore,
                episodeCount = anime.episodeCount,
                durationMinutes = anime.durationMinutes,
                status = anime.status,
                season = anime.season,
                seasonYear = anime.seasonYear,
                format = anime.format,
                studios = anime.studios,
                streamingLinks = anime.externalLinks,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    private fun WatchlistRow.toDomain(): LibraryEntry = LibraryEntry(
        anime = anime.toDomain(),
        status = runCatching { LibraryStatus.valueOf(status) }.getOrDefault(LibraryStatus.PLAN_TO_WATCH),
        favorite = favorite,
        updatedAt = updatedAt,
    )

    private fun ContinueWatchingRow.toDomain(): ContinueWatching = ContinueWatching(
        anime = anime.toDomain(),
        episodeNumber = episodeNumber,
        positionMs = positionMs,
        durationMs = durationMs,
        updatedAt = updatedAt,
    )

    private fun HistoryRow.toDomain(): HistoryEntry = HistoryEntry(
        id = historyId,
        animeId = anime.id,
        animeTitle = anime.englishTitle?.takeIf { it.isNotBlank() } ?: anime.romajiTitle,
        posterUrl = anime.posterUrl,
        episodeNumber = episodeNumber,
        episodeTitle = episodeTitle,
        playbackMode = playbackMode,
        watchedAt = watchedAt,
    )

    private fun AnimeEntity.toDomain(): Anime = Anime(
        id = id,
        providerId = providerId,
        providerEntryId = providerEntryId,
        title = AnimeTitle(romaji = romajiTitle, english = englishTitle, native = nativeTitle),
        synopsis = synopsis,
        posterUrl = posterUrl,
        bannerUrl = bannerUrl,
        genres = genres,
        averageScore = averageScore,
        episodeCount = episodeCount,
        durationMinutes = durationMinutes,
        status = status,
        season = season,
        seasonYear = seasonYear,
        format = format,
        studios = studios,
        externalLinks = streamingLinks,
    )
}
