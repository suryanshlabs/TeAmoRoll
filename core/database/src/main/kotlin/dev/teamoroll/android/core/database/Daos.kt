package dev.teamoroll.android.core.database

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow

@Dao
interface AnimeDao {
    @Query("SELECT * FROM anime WHERE id = :id")
    suspend fun getAnime(id: Long): AnimeEntity?

    @Query("SELECT * FROM anime WHERE id = :id")
    fun observeAnime(id: Long): Flow<AnimeEntity?>

    @Query("SELECT * FROM anime ORDER BY updatedAt DESC")
    suspend fun getAllAnime(): List<AnimeEntity>

    @Query("SELECT * FROM provider_mappings")
    suspend fun getAllMappings(): List<ProviderMappingEntity>

    @Query("SELECT * FROM provider_mappings WHERE animeId = :animeId AND providerId = :providerId LIMIT 1")
    suspend fun getMapping(animeId: Long, providerId: String): ProviderMappingEntity?

    @Query("SELECT * FROM anime_aliases")
    suspend fun getAllAliases(): List<AnimeAliasEntity>

    @Upsert
    suspend fun upsertAnime(anime: AnimeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMappings(mappings: List<ProviderMappingEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAliases(aliases: List<AnimeAliasEntity>)

    @Query("DELETE FROM anime_relations WHERE animeId = :animeId")
    suspend fun clearRelations(animeId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRelations(relations: List<AnimeRelationEntity>)

    @Query("SELECT * FROM anime_relations WHERE animeId = :animeId")
    suspend fun getRelations(animeId: Long): List<AnimeRelationEntity>

    @Query("DELETE FROM episodes WHERE animeId = :animeId")
    suspend fun clearEpisodes(animeId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEpisodes(episodes: List<EpisodeEntity>)

    @Query("SELECT * FROM episodes WHERE animeId = :animeId ORDER BY number ASC")
    suspend fun getEpisodes(animeId: Long): List<EpisodeEntity>

    @Query(
        "SELECT COALESCE(NULLIF(englishTitle, ''), romajiTitle) FROM anime " +
            "WHERE normalizedTitle LIKE :prefix || '%' OR lower(COALESCE(englishTitle, '')) LIKE :prefix || '%' " +
            "ORDER BY averageScore DESC LIMIT :limit",
    )
    suspend fun suggestTitles(prefix: String, limit: Int): List<String>

    @Query("SELECT * FROM playback_sources WHERE animeId = :animeId AND episodeNumber = :episodeNumber ORDER BY createdAt ASC")
    suspend fun getSources(animeId: Long, episodeNumber: Int): List<PlaybackSourceEntity>

    @Query("SELECT * FROM playback_sources WHERE animeId = :animeId ORDER BY episodeNumber ASC, createdAt ASC")
    suspend fun getSourcesForAnime(animeId: Long): List<PlaybackSourceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSource(source: PlaybackSourceEntity)

    @Query("DELETE FROM playback_sources WHERE id = :id")
    suspend fun deleteSource(id: String)

    @Query("DELETE FROM playback_sources WHERE animeId = :animeId AND episodeNumber = :episodeNumber AND kind = 'LOCAL_FILE'")
    suspend fun deleteLocalSources(animeId: Long, episodeNumber: Int)

    /**
     * Removes cached catalogue rows that the user has not saved, watched or
     * downloaded. Library rows, progress, history and downloads stay.
     */
    @Query(
        "DELETE FROM anime WHERE id NOT IN (SELECT animeId FROM watchlist) " +
            "AND id NOT IN (SELECT animeId FROM watch_progress) " +
            "AND id NOT IN (SELECT animeId FROM playback_history) " +
            "AND id NOT IN (SELECT animeId FROM downloads)",
    )
    suspend fun deleteUnreferencedAnime(): Int
}

data class WatchlistRow(
    @Embedded val anime: AnimeEntity,
    @ColumnInfo(name = "watchStatus") val status: String,
    @ColumnInfo(name = "watchFavorite") val favorite: Boolean,
    @ColumnInfo(name = "watchUpdatedAt") val updatedAt: Long,
)

data class ContinueWatchingRow(
    @Embedded val anime: AnimeEntity,
    @ColumnInfo(name = "progressEpisode") val episodeNumber: Int,
    @ColumnInfo(name = "progressPositionMs") val positionMs: Long,
    @ColumnInfo(name = "progressDurationMs") val durationMs: Long,
    @ColumnInfo(name = "progressUpdatedAt") val updatedAt: Long,
)

data class HistoryRow(
    @Embedded val anime: AnimeEntity,
    @ColumnInfo(name = "historyId") val historyId: Long,
    @ColumnInfo(name = "historyEpisodeNumber") val episodeNumber: Int,
    @ColumnInfo(name = "historyEpisodeTitle") val episodeTitle: String?,
    @ColumnInfo(name = "historyPlaybackMode") val playbackMode: String,
    @ColumnInfo(name = "historyWatchedAt") val watchedAt: Long,
)

@Dao
interface LibraryDao {
    @Query(
        "SELECT a.*, w.status AS watchStatus, w.favorite AS watchFavorite, w.updatedAt AS watchUpdatedAt " +
            "FROM watchlist w INNER JOIN anime a ON a.id = w.animeId ORDER BY w.updatedAt DESC",
    )
    fun observeWatchlistRows(): Flow<List<WatchlistRow>>

    @Query(
        "SELECT a.*, w.status AS watchStatus, w.favorite AS watchFavorite, w.updatedAt AS watchUpdatedAt " +
            "FROM watchlist w INNER JOIN anime a ON a.id = w.animeId WHERE w.status = :status ORDER BY w.updatedAt DESC",
    )
    fun observeWatchlistRowsByStatus(status: String): Flow<List<WatchlistRow>>

    @Query(
        "SELECT a.*, w.status AS watchStatus, w.favorite AS watchFavorite, w.updatedAt AS watchUpdatedAt " +
            "FROM watchlist w INNER JOIN anime a ON a.id = w.animeId WHERE w.favorite = 1 ORDER BY w.updatedAt DESC",
    )
    fun observeFavoriteRows(): Flow<List<WatchlistRow>>

    @Query(
        "SELECT a.*, w.status AS watchStatus, w.favorite AS watchFavorite, w.updatedAt AS watchUpdatedAt " +
            "FROM watchlist w INNER JOIN anime a ON a.id = w.animeId WHERE w.animeId = :animeId",
    )
    fun observeEntryRow(animeId: Long): Flow<WatchlistRow?>

    @Query("SELECT * FROM watchlist WHERE animeId = :animeId")
    suspend fun getWatchlistEntry(animeId: Long): WatchlistEntity?

    @Upsert
    suspend fun upsertWatchlist(entry: WatchlistEntity)

    @Query("DELETE FROM watchlist WHERE animeId = :animeId")
    suspend fun deleteWatchlist(animeId: Long)

    @Query("UPDATE watchlist SET favorite = :favorite, updatedAt = :updatedAt WHERE animeId = :animeId")
    suspend fun setFavorite(animeId: Long, favorite: Boolean, updatedAt: Long)

    @Query(
        "SELECT a.*, p.episodeNumber AS progressEpisode, p.positionMs AS progressPositionMs, " +
            "p.durationMs AS progressDurationMs, p.updatedAt AS progressUpdatedAt " +
            "FROM watch_progress p INNER JOIN anime a ON a.id = p.animeId " +
            "WHERE p.positionMs > 0 AND (p.durationMs <= 0 OR CAST(p.positionMs AS REAL) / p.durationMs < 0.95) " +
            "ORDER BY p.updatedAt DESC LIMIT :limit",
    )
    fun observeContinueWatching(limit: Int): Flow<List<ContinueWatchingRow>>

    @Query("SELECT * FROM watch_progress WHERE animeId = :animeId")
    suspend fun getProgress(animeId: Long): WatchProgressEntity?

    @Query("SELECT * FROM watch_progress WHERE animeId = :animeId")
    fun observeProgress(animeId: Long): Flow<WatchProgressEntity?>

    @Upsert
    suspend fun upsertProgress(progress: WatchProgressEntity)

    @Insert
    suspend fun insertHistory(entry: PlaybackHistoryEntity): Long

    @Query(
        "SELECT a.*, h.id AS historyId, h.episodeNumber AS historyEpisodeNumber, " +
            "h.episodeTitle AS historyEpisodeTitle, h.playbackMode AS historyPlaybackMode, " +
            "h.watchedAt AS historyWatchedAt " +
            "FROM playback_history h INNER JOIN anime a ON a.id = h.animeId " +
            "ORDER BY h.watchedAt DESC LIMIT :limit",
    )
    fun observeHistory(limit: Int): Flow<List<HistoryRow>>

    @Query("DELETE FROM playback_history WHERE id = :id")
    suspend fun deleteHistory(id: Long)

    @Query("DELETE FROM playback_history")
    suspend fun clearHistory()
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id")
    suspend fun getById(id: String): DownloadEntity?

    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    suspend fun getAll(): List<DownloadEntity>

    @Upsert
    suspend fun upsert(entity: DownloadEntity)

    @Query(
        "UPDATE downloads SET status = :status, bytesDownloaded = :bytesDownloaded, totalBytes = :totalBytes, " +
            "localUri = :localUri, locationLabel = :locationLabel, error = :error, updatedAt = :updatedAt WHERE id = :id",
    )
    suspend fun updateState(
        id: String,
        status: String,
        bytesDownloaded: Long,
        totalBytes: Long?,
        localUri: String?,
        locationLabel: String?,
        error: String?,
        updatedAt: Long,
    )

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun delete(id: String)

    @Query(
        "SELECT * FROM downloads WHERE animeId = :animeId AND episodeNumber = :episodeNumber " +
            "AND status IN ('QUEUED', 'DOWNLOADING', 'PAUSED', 'COMPLETED')",
    )
    suspend fun findActiveOrCompleted(animeId: Long, episodeNumber: Int): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE status IN ('QUEUED', 'DOWNLOADING', 'PAUSED')")
    suspend fun getUnfinished(): List<DownloadEntity>
}

@Dao
interface PreferenceDao {
    @Query("SELECT value FROM user_preferences WHERE `key` = :key")
    suspend fun get(key: String): String?

    @Upsert
    suspend fun put(preference: UserPreferenceEntity)

    @Query("DELETE FROM user_preferences WHERE `key` = :key")
    suspend fun delete(key: String)
}

@Dao
interface BrowserDao {
    @Query("SELECT * FROM browser_bookmarks ORDER BY createdAt DESC")
    fun observeBookmarks(): Flow<List<BrowserBookmarkEntity>>

    @Query("SELECT * FROM browser_history ORDER BY visitedAt DESC LIMIT :limit")
    fun observeHistory(limit: Int): Flow<List<BrowserHistoryEntity>>

    @Query("SELECT * FROM browser_bookmarks WHERE url = :url")
    suspend fun findBookmark(url: String): BrowserBookmarkEntity?

    @Upsert
    suspend fun upsertBookmark(bookmark: BrowserBookmarkEntity)

    @Query("DELETE FROM browser_bookmarks WHERE url = :url")
    suspend fun deleteBookmark(url: String)

    @Insert
    suspend fun insertHistory(entry: BrowserHistoryEntity)

    @Query("DELETE FROM browser_history WHERE url = :url")
    suspend fun deleteHistoryUrl(url: String)

    @Query("DELETE FROM browser_history")
    suspend fun clearHistory()
}

@Dao
interface GitHubAnimeDao {
    @Query("SELECT * FROM github_anime_meta WHERE `key` = :key LIMIT 1")
    suspend fun getMeta(key: String): GitHubAnimeMetaEntity?

    @Upsert
    suspend fun upsertMeta(meta: GitHubAnimeMetaEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntries(entries: List<GitHubAnimeEntryEntity>)

    @Query("SELECT * FROM github_anime_entries WHERE generation = :generation AND id = :id LIMIT 1")
    suspend fun findById(generation: Long, id: String): GitHubAnimeEntryEntity?

    @Query("DELETE FROM github_anime_entries WHERE generation = :generation")
    suspend fun deleteGeneration(generation: Long)

    @Query("DELETE FROM github_anime_entries WHERE generation != :generation")
    suspend fun deleteOtherGenerations(generation: Long)

    @Query("DELETE FROM github_anime_entries")
    suspend fun clearEntries()

    @Query("DELETE FROM github_anime_meta")
    suspend fun clearMeta()

    @RawQuery(observedEntities = [GitHubAnimeEntryEntity::class])
    suspend fun rawEntries(query: SupportSQLiteQuery): List<GitHubAnimeEntryEntity>
}
