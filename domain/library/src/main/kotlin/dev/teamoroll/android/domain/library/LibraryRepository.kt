package dev.teamoroll.android.domain.library

import dev.teamoroll.android.core.model.Anime
import dev.teamoroll.android.core.model.ContinueWatching
import dev.teamoroll.android.core.model.EpisodeWatchState
import dev.teamoroll.android.core.model.HistoryEntry
import dev.teamoroll.android.core.model.LibraryEntry
import dev.teamoroll.android.core.model.LibraryStatus
import dev.teamoroll.android.core.model.PlaybackMode
import dev.teamoroll.android.core.model.WatchProgress
import kotlinx.coroutines.flow.Flow

interface LibraryRepository {
    fun observeWatchlist(status: LibraryStatus? = null): Flow<List<LibraryEntry>>
    fun observeFavorites(): Flow<List<LibraryEntry>>
    fun observeEntry(animeId: Long): Flow<LibraryEntry?>
    fun observeProgress(animeId: Long): Flow<WatchProgress?>
    fun observeContinueWatching(limit: Int = 12): Flow<List<ContinueWatching>>
    fun observeHistory(limit: Int = 150): Flow<List<HistoryEntry>>

    suspend fun setStatus(anime: Anime, status: LibraryStatus)
    suspend fun removeFromWatchlist(animeId: Long)
    suspend fun toggleFavorite(anime: Anime)

    suspend fun saveProgress(
        animeId: Long,
        episodeNumber: Int,
        positionMs: Long,
        durationMs: Long,
        completed: Boolean = false,
    )

    suspend fun progressFor(animeId: Long, episodeNumber: Int): WatchProgress?
    suspend fun episodeWatchStates(animeId: Long, episodeCount: Int): Map<Int, EpisodeWatchState>

    suspend fun recordPlayback(
        animeId: Long,
        episodeNumber: Int,
        episodeTitle: String?,
        mode: PlaybackMode,
    )

    suspend fun deleteHistory(id: Long)
    suspend fun clearHistory()
}
