package dev.teamoroll.android.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.teamoroll.android.core.model.ExternalLink

@Entity(tableName = "browser_bookmarks")
data class BrowserBookmarkEntity(
    @PrimaryKey val url: String,
    val title: String,
    val createdAt: Long,
)

@Entity(tableName = "browser_history", indices = [Index("visitedAt")])
data class BrowserHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val url: String,
    val title: String,
    val visitedAt: Long,
)

@Entity(
    tableName = "anime",
    indices = [
        Index("normalizedTitle"),
        Index(value = ["providerId", "providerEntryId"], unique = true),
    ],
)
data class AnimeEntity(
    @PrimaryKey val id: Long,
    val providerId: String,
    val providerEntryId: String,
    val romajiTitle: String,
    val englishTitle: String?,
    val nativeTitle: String?,
    val normalizedTitle: String,
    val synopsis: String,
    val posterUrl: String?,
    val bannerUrl: String?,
    val genres: List<String>,
    val averageScore: Int?,
    val episodeCount: Int?,
    val durationMinutes: Int?,
    val status: String?,
    val season: String?,
    val seasonYear: Int?,
    val format: String?,
    val studios: List<String>,
    val streamingLinks: List<ExternalLink>,
    val updatedAt: Long,
)

@Entity(
    tableName = "anime_aliases",
    primaryKeys = ["animeId", "normalizedAlias"],
    indices = [Index("normalizedAlias")],
    foreignKeys = [
        ForeignKey(
            entity = AnimeEntity::class,
            parentColumns = ["id"],
            childColumns = ["animeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class AnimeAliasEntity(
    val animeId: Long,
    val alias: String,
    val normalizedAlias: String,
)

@Entity(
    tableName = "provider_mappings",
    primaryKeys = ["providerId", "providerEntryId"],
    indices = [Index("animeId")],
    foreignKeys = [
        ForeignKey(
            entity = AnimeEntity::class,
            parentColumns = ["id"],
            childColumns = ["animeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ProviderMappingEntity(
    val providerId: String,
    val providerEntryId: String,
    val animeId: Long,
    val confidence: Double,
    val updatedAt: Long,
)

@Entity(
    tableName = "anime_relations",
    primaryKeys = ["animeId", "relationType", "relatedProviderEntryId"],
    indices = [Index("animeId")],
    foreignKeys = [
        ForeignKey(
            entity = AnimeEntity::class,
            parentColumns = ["id"],
            childColumns = ["animeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class AnimeRelationEntity(
    val animeId: Long,
    val relationType: String,
    val relatedProviderEntryId: String,
    val relatedTitle: String,
    val relatedFormat: String?,
    val relatedYear: Int?,
)

@Entity(
    tableName = "episodes",
    primaryKeys = ["animeId", "number"],
    indices = [Index("animeId")],
    foreignKeys = [
        ForeignKey(
            entity = AnimeEntity::class,
            parentColumns = ["id"],
            childColumns = ["animeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class EpisodeEntity(
    val animeId: Long,
    val number: Int,
    val title: String?,
    val thumbnailUrl: String?,
)

@Entity(
    tableName = "playback_sources",
    primaryKeys = ["id"],
    indices = [Index("animeId"), Index(value = ["animeId", "episodeNumber"])],
    foreignKeys = [
        ForeignKey(
            entity = AnimeEntity::class,
            parentColumns = ["id"],
            childColumns = ["animeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class PlaybackSourceEntity(
    val id: String,
    val animeId: Long,
    val episodeNumber: Int,
    val providerId: String,
    val providerName: String,
    val kind: String,
    val title: String,
    val url: String,
    val mimeType: String?,
    val qualityLabel: String?,
    val downloadable: Boolean,
    val downloadUrl: String?,
    val drmProtected: Boolean,
    val createdAt: Long,
)

@Entity(
    tableName = "watchlist",
    primaryKeys = ["animeId"],
    indices = [Index("status"), Index("updatedAt")],
    foreignKeys = [
        ForeignKey(
            entity = AnimeEntity::class,
            parentColumns = ["id"],
            childColumns = ["animeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class WatchlistEntity(
    val animeId: Long,
    val status: String,
    val favorite: Boolean,
    val addedAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "watch_progress",
    primaryKeys = ["animeId"],
    foreignKeys = [
        ForeignKey(
            entity = AnimeEntity::class,
            parentColumns = ["id"],
            childColumns = ["animeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class WatchProgressEntity(
    val animeId: Long,
    val episodeNumber: Int,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "playback_history",
    indices = [Index("animeId"), Index("watchedAt")],
    foreignKeys = [
        ForeignKey(
            entity = AnimeEntity::class,
            parentColumns = ["id"],
            childColumns = ["animeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class PlaybackHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val animeId: Long,
    val episodeNumber: Int,
    val episodeTitle: String?,
    val playbackMode: String,
    val watchedAt: Long,
)

@Entity(
    tableName = "downloads",
    indices = [Index("animeId"), Index("status")],
)
data class DownloadEntity(
    @PrimaryKey val id: String,
    val animeId: Long,
    val animeTitle: String,
    val episodeNumber: Int,
    val episodeTitle: String?,
    val seasonNumber: Int,
    val isMovie: Boolean,
    val storageType: String,
    val sourceProvider: String,
    val sourceUrl: String,
    val mimeType: String?,
    val qualityLabel: String?,
    val status: String,
    val bytesDownloaded: Long,
    val totalBytes: Long?,
    val localUri: String?,
    val locationLabel: String?,
    val error: String?,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "user_preferences", primaryKeys = ["key"])
data class UserPreferenceEntity(
    val key: String,
    val value: String,
)

/**
 * One compact row of the optional GitHub anime dataset.
 * Rows are written in generations so a new download never overwrites a
 * working local copy until parsing and insertion have completed.
 */
@Entity(
    tableName = "github_anime_entries",
    primaryKeys = ["generation", "id"],
    indices = [
        Index(value = ["generation", "score"], name = "index_github_anime_entries_generation_score"),
        Index(value = ["generation", "year"], name = "index_github_anime_entries_generation_year"),
        Index(value = ["generation", "titleLower"], name = "index_github_anime_entries_generation_title_lower"),
    ],
)
data class GitHubAnimeEntryEntity(
    val generation: Long,
    val id: String,
    val title: String,
    val titleLower: String,
    val synonyms: List<String>,
    val searchText: String,
    val type: String?,
    val episodes: Int?,
    val status: String?,
    val season: String?,
    val year: Int?,
    val pictureUrl: String?,
    val durationSeconds: Int?,
    val score: Double?,
    val tags: List<String>,
    val tagsSearch: String,
    val studios: List<String>,
)

/** Metadata and rate-limit state for the disk-backed GitHub index. */
@Entity(tableName = "github_anime_meta")
data class GitHubAnimeMetaEntity(
    @PrimaryKey val key: String,
    val releaseTag: String?,
    val publishedAt: String?,
    val etag: String?,
    val lastCheckedAt: Long,
    val activeGeneration: Long,
    val entryCount: Int,
    val genres: List<String>,
    val updatedAt: Long,
    val apiRemaining: Int?,
    val apiResetEpochSeconds: Long?,
    val apiBlockedUntilMs: Long,
    val lastError: String?,
)
