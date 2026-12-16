package dev.teamoroll.android.core.model

enum class DownloadStorageType(val label: String, val description: String) {
    EXPORTED_FILE(
        "Folder file",
        "Saved as a normal video file in your chosen TeAmoRoll folder.",
    ),
    MANAGED_OFFLINE(
        "Managed offline package",
        "Kept inside app storage as offline media. It is not a normal MP4 file.",
    ),
}

enum class DownloadStatus { QUEUED, DOWNLOADING, PAUSED, COMPLETED, FAILED, CANCELED }

/** Live connection metrics for one download, shown on the download card/detail. */
data class DownloadTelemetry(
    val requestedConnections: Int = 0,
    val effectiveConnections: Int = 0,
    val activeConnections: Int = 0,
    val speedBytesPerSec: Long = 0L,
    val note: String? = null,
)

data class DownloadRecord(
    val id: String,
    val animeId: Long,
    val animeTitle: String,
    val episodeNumber: Int,
    val episodeTitle: String?,
    val seasonNumber: Int,
    val isMovie: Boolean,
    val storageType: DownloadStorageType,
    val sourceProvider: String,
    val sourceUrl: String,
    val mimeType: String?,
    val qualityLabel: String?,
    val status: DownloadStatus,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long? = null,
    val localUri: String? = null,
    val locationLabel: String? = null,
    val error: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val telemetry: DownloadTelemetry = DownloadTelemetry(),
) {
    val fraction: Float
        get() = totalBytes?.takeIf { it > 0L }
            ?.let { (bytesDownloaded.toFloat() / it.toFloat()).coerceIn(0f, 1f) } ?: 0f
}

data class DownloadRequestDraft(
    val animeId: Long,
    val animeTitle: String,
    val episodeNumber: Int,
    val episodeTitle: String?,
    val seasonNumber: Int = 1,
    val isMovie: Boolean = false,
    val storageType: DownloadStorageType,
    val providerName: String,
    val sourceUrl: String,
    val mimeType: String? = null,
    val qualityLabel: String? = null,
    val totalBytesHint: Long? = null,
)

data class StorageLocation(
    val treeUri: String? = null,
    val label: String? = null,
    val accessible: Boolean = false,
    val rootFolderName: String = "TeAmoRoll",
)
