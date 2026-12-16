package dev.teamoroll.android.data.playback

import dev.teamoroll.android.core.common.IoDispatcher
import dev.teamoroll.android.core.database.AnimeDao
import dev.teamoroll.android.core.database.DownloadDao
import dev.teamoroll.android.core.database.PlaybackSourceEntity
import dev.teamoroll.android.core.model.DownloadStatus
import dev.teamoroll.android.core.model.DownloadStorageType
import dev.teamoroll.android.core.model.PlaybackSource
import dev.teamoroll.android.core.model.PlaybackSourceKind
import dev.teamoroll.android.domain.playback.PlaybackSourceRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Combines three local source types:
 * - local video files linked by the user to an episode (content URI),
 * - completed exported downloads (SAF document URI),
 * - completed managed offline packages (Media3 cache URL).
 *
 * Authorised in-app stream sources come from PlaybackProvider adapters in the
 * domain layer. No scraped or unofficial sources exist in this repository.
 */
@Singleton
class PlaybackSourceRepositoryImpl @Inject constructor(
    private val animeDao: AnimeDao,
    private val downloadDao: DownloadDao,
    @IoDispatcher private val io: CoroutineDispatcher,
) : PlaybackSourceRepository {

    override suspend fun addLocalSource(
        animeId: Long,
        episodeNumber: Int,
        uri: String,
        title: String,
        mimeType: String?,
    ): PlaybackSource = withContext(io) {
        animeDao.deleteLocalSources(animeId, episodeNumber)
        val entity = PlaybackSourceEntity(
            id = "local:$animeId:$episodeNumber:${UUID.randomUUID()}",
            animeId = animeId,
            episodeNumber = episodeNumber,
            providerId = "local",
            providerName = "Local file",
            kind = PlaybackSourceKind.LOCAL_FILE.name,
            title = title.ifBlank { "Local video file" },
            url = uri,
            mimeType = mimeType,
            qualityLabel = "Original file",
            downloadable = true,
            downloadUrl = uri,
            drmProtected = false,
            createdAt = System.currentTimeMillis(),
        )
        animeDao.upsertSource(entity)
        entity.toDomain()
    }

    override suspend fun removeLocalSource(id: String) = withContext(io) {
        animeDao.deleteSource(id)
    }

    override suspend fun linkedLocalSourcesForAnime(animeId: Long): List<PlaybackSource> = withContext(io) {
        animeDao.getSourcesForAnime(animeId)
            .filter { it.kind == PlaybackSourceKind.LOCAL_FILE.name }
            .map { it.toDomain() }
    }

    override suspend fun sourcesFor(animeId: Long, episodeNumber: Int): List<PlaybackSource> = withContext(io) {
        val linked = animeDao.getSources(animeId, episodeNumber)
            .filter { it.kind == PlaybackSourceKind.LOCAL_FILE.name }
            .map { it.toDomain() }

        val exported = mutableListOf<PlaybackSource>()
        val managed = mutableListOf<PlaybackSource>()
        downloadDao.getAll()
            .filter {
                it.animeId == animeId &&
                    it.episodeNumber == episodeNumber &&
                    it.status == DownloadStatus.COMPLETED.name
            }
            .forEach { download ->
                val uri = download.localUri ?: return@forEach
                val kind = if (download.storageType == DownloadStorageType.MANAGED_OFFLINE.name) {
                    PlaybackSourceKind.MANAGED_OFFLINE
                } else {
                    PlaybackSourceKind.EXPORTED_FILE
                }
                val source = PlaybackSource(
                    id = "download:${download.id}",
                    animeId = animeId,
                    episodeNumber = episodeNumber,
                    providerId = "download",
                    providerName = download.sourceProvider,
                    kind = kind,
                    title = download.qualityLabel ?: "Downloaded episode",
                    url = uri,
                    mimeType = download.mimeType,
                    qualityLabel = download.qualityLabel,
                    downloadable = false,
                    storageLocation = download.locationLabel,
                )
                if (kind == PlaybackSourceKind.MANAGED_OFFLINE) managed += source else exported += source
            }

        linked + exported + managed
    }

    private fun PlaybackSourceEntity.toDomain(): PlaybackSource = PlaybackSource(
        id = id,
        animeId = animeId,
        episodeNumber = episodeNumber,
        providerId = providerId,
        providerName = providerName,
        kind = runCatching { PlaybackSourceKind.valueOf(kind) }.getOrDefault(PlaybackSourceKind.LOCAL_FILE),
        title = title,
        url = url,
        mimeType = mimeType,
        qualityLabel = qualityLabel,
        downloadable = downloadable,
        downloadUrl = downloadUrl,
        drmProtected = drmProtected,
    )
}
