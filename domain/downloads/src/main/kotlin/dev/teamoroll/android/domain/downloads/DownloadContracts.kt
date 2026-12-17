package dev.teamoroll.android.domain.downloads

import dev.teamoroll.android.core.model.DownloadRecord
import dev.teamoroll.android.core.model.DownloadRequestDraft
import kotlinx.coroutines.flow.Flow

interface DownloadRepository {
    fun observeDownloads(): Flow<List<DownloadRecord>>

    /** Queue an authorised download. The caller must have explicit user confirmation. */
    suspend fun enqueue(draft: DownloadRequestDraft): Result<String>

    /** Copy a user-selected local file into the chosen TeAmoRoll folder (Type A). */
    suspend fun enqueueLocalCopy(
        animeId: Long,
        animeTitle: String,
        episodeNumber: Int,
        episodeTitle: String?,
        seasonNumber: Int,
        isMovie: Boolean,
        contentUri: String,
        displayName: String?,
        mimeType: String?,
        sizeBytes: Long?,
    ): Result<String>

    suspend fun pause(id: String): Result<Unit>
    suspend fun resume(id: String): Result<Unit>
    suspend fun cancel(id: String): Result<Unit>
    suspend fun retry(id: String): Result<Unit>
    suspend fun delete(id: String): Result<Unit>
    suspend fun deleteAllForAnime(animeId: Long): Result<Unit>
}

/** Pure rules shared by the download repository and unit tests. */
object DownloadRules {
    const val SAFETY_MARGIN_BYTES = 32L * 1024 * 1024

    /** Checks free space before a download. Unknown size still needs a small buffer. */
    fun hasEnoughSpace(freeBytes: Long, requiredBytes: Long?): Boolean {
        val needed = if (requiredBytes != null && requiredBytes > 0L) {
            requiredBytes + SAFETY_MARGIN_BYTES
        } else {
            SAFETY_MARGIN_BYTES
        }
        return freeBytes >= needed
    }

    fun isHttpUrl(url: String?): Boolean {
        val value = url?.trim()?.lowercase() ?: return false
        return value.startsWith("https://") || value.startsWith("http://")
    }

    fun isContentUri(uri: String?): Boolean = uri?.trim()?.lowercase()?.startsWith("content://") == true

    /** Sources allowed for a manual download: HTTPS or a user-picked content URI. */
    fun isAllowedDownloadSource(url: String?): Boolean {
        val value = url?.trim()?.lowercase() ?: return false
        if (value.isEmpty()) return false
        return value.startsWith("https://") || value.startsWith("content://")
    }

    /** Statuses that count as an active or finished task for duplicate prevention. */
    fun isActiveOrCompleted(status: String?): Boolean =
        status == "QUEUED" || status == "DOWNLOADING" || status == "PAUSED" || status == "COMPLETED"

    /** A second request for the same episode and storage type reuses the existing task. */
    fun isDuplicateTask(existingStorageType: String?, existingStatus: String?, requestedStorageType: String): Boolean =
        existingStorageType == requestedStorageType && isActiveOrCompleted(existingStatus)

    fun allTransitions(from: String): Set<String> = when (from) {
        "QUEUED" -> setOf("DOWNLOADING", "PAUSED", "CANCELED", "FAILED")
        "DOWNLOADING" -> setOf("PAUSED", "COMPLETED", "FAILED", "CANCELED")
        "PAUSED" -> setOf("QUEUED", "DOWNLOADING", "CANCELED")
        "FAILED" -> setOf("QUEUED", "DOWNLOADING", "CANCELED")
        "COMPLETED" -> setOf("CANCELED")
        "CANCELED" -> emptySet()
        else -> emptySet()
    }

    fun isAllowedTransition(from: String, to: String): Boolean = to in allTransitions(from)
}
