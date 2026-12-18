package dev.teamoroll.android.core.downloads

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shared Media3 offline download infrastructure (Type B).
 *
 * Segmented HLS/DASH offline media is stored in app-specific storage as a
 * managed media package. It is intentionally separate from user-visible
 * exported files and is never renamed to look like an MP4.
 */
@Singleton
class OfflineDownloadManager @Inject constructor(@ApplicationContext private val context: Context) {

    @OptIn(UnstableApi::class)
    private val databaseProvider: StandaloneDatabaseProvider by lazy {
        StandaloneDatabaseProvider(context.applicationContext)
    }

    @OptIn(UnstableApi::class)
    val cache: SimpleCache by lazy {
        val directory = File(context.filesDir, "offline_media")
        if (!directory.exists()) directory.mkdirs()
        SimpleCache(directory, NoOpCacheEvictor(), databaseProvider)
    }

    @OptIn(UnstableApi::class)
    val upstreamDataSourceFactory: DefaultDataSource.Factory by lazy {
        DefaultDataSource.Factory(context.applicationContext)
    }

    /** Reads cached data first, so completed managed downloads play offline. */
    @OptIn(UnstableApi::class)
    val playbackDataSourceFactory: CacheDataSource.Factory by lazy {
        CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstreamDataSourceFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    /** Must be created and used on the main thread. */
    @OptIn(UnstableApi::class)
    val downloadManager: DownloadManager by lazy {
        DownloadManager(
            context.applicationContext,
            databaseProvider,
            cache,
            upstreamDataSourceFactory,
            Runnable::run,
        )
    }

    @OptIn(UnstableApi::class)
    fun buildRequest(id: String, sourceUrl: String, mimeType: String?): DownloadRequest =
        DownloadRequest.Builder(id, Uri.parse(sourceUrl))
            .apply { if (!mimeType.isNullOrBlank()) setMimeType(mimeType) }
            .build()

    @OptIn(UnstableApi::class)
    fun offlineDirectory(): File = File(context.filesDir, "offline_media")
}
