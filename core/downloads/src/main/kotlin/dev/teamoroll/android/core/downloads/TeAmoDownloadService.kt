package dev.teamoroll.android.core.downloads

import android.app.Notification
import android.content.Context
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Scheduler
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Foreground service that keeps authorised segmented offline downloads running.
 * Only Media3 DownloadManager tasks are handled here; exported file copies run
 * inside the download repository with their own progress records.
 */
@OptIn(UnstableApi::class)
@AndroidEntryPoint
class TeAmoDownloadService : DownloadService(
    FOREGROUND_NOTIFICATION_ID,
    FOREGROUND_UPDATE_INTERVAL_MS,
    CHANNEL_ID,
    R.string.download_channel_name,
    R.string.download_channel_description,
) {
    @Inject
    lateinit var offlineDownloadManager: OfflineDownloadManager

    override fun getDownloadManager(): DownloadManager = offlineDownloadManager.downloadManager

    override fun getScheduler(): Scheduler? = null

    override fun getForegroundNotification(
        downloads: List<Download>,
        notMetRequirements: Int,
    ): Notification {
        val active = downloads.count {
            it.state == Download.STATE_DOWNLOADING ||
                it.state == Download.STATE_QUEUED ||
                it.state == Download.STATE_STOPPED
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(getString(R.string.download_notification_title))
            .setContentText(resources.getQuantityString(R.plurals.download_notification_text, active, active))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "teamo_downloads"
        const val FOREGROUND_NOTIFICATION_ID = 4301
        private const val FOREGROUND_UPDATE_INTERVAL_MS = 1000L

        fun start(context: Context): Boolean = runCatching {
            DownloadService.start(context, TeAmoDownloadService::class.java)
            true
        }.getOrDefault(false)

        fun addDownload(context: Context, request: DownloadRequest): Boolean = runCatching {
            DownloadService.sendAddDownload(context, TeAmoDownloadService::class.java, request, true)
            true
        }.getOrDefault(false)
    }
}
