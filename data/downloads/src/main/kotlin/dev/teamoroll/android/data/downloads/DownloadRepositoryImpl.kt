package dev.teamoroll.android.data.downloads

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.teamoroll.android.core.common.Formatters
import dev.teamoroll.android.core.common.IoDispatcher
import dev.teamoroll.android.core.common.MainDispatcher
import dev.teamoroll.android.core.common.NetworkMonitor
import dev.teamoroll.android.core.database.DownloadDao
import dev.teamoroll.android.core.database.DownloadEntity
import dev.teamoroll.android.core.downloads.OfflineDownloadManager
import dev.teamoroll.android.core.downloads.TeAmoDownloadService
import dev.teamoroll.android.core.diagnostics.DiagnosticCategory
import dev.teamoroll.android.core.diagnostics.Diagnostics
import dev.teamoroll.android.core.model.DownloadRecord
import dev.teamoroll.android.core.model.DownloadRequestDraft
import dev.teamoroll.android.core.model.DownloadStatus
import dev.teamoroll.android.core.model.DownloadStorageType
import dev.teamoroll.android.core.model.DownloadTelemetry
import dev.teamoroll.android.core.model.FileNames
import dev.teamoroll.android.core.network.FileTransferClient
import dev.teamoroll.android.core.network.NetworkModule
import dev.teamoroll.android.core.storage.SafDocumentStore
import dev.teamoroll.android.domain.downloads.DownloadRepository
import dev.teamoroll.android.domain.downloads.DownloadRules
import dev.teamoroll.android.domain.storage.SettingsRepository
import dev.teamoroll.android.domain.storage.StorageDirectoryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implements manual, user-confirmed downloads in two separate storage systems:
 *
 * Type A - EXPORTED_FILE: an authorised standalone file is saved as a normal
 *   video file in the user-selected document tree under
 *   TeAmoRoll/<Anime>/Season NN/Episode NN.<ext> (Type A) or
 *   TeAmoRoll/<Anime>/Movie.<ext> for movies.
 *
 * Type B - MANAGED_OFFLINE: authorised HLS/DASH downloads are kept as a Media3
 *   managed offline package inside app-specific storage. They are not renamed
 *   or exposed as MP4 files.
 */
@Singleton
class DownloadRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val downloadDao: DownloadDao,
    private val saf: SafDocumentStore,
    private val settingsRepository: SettingsRepository,
    private val storageDirectoryRepository: StorageDirectoryRepository,
    private val offline: OfflineDownloadManager,
    private val networkMonitor: NetworkMonitor,
    @FileTransferClient private val httpClient: OkHttpClient,
    @IoDispatcher private val io: CoroutineDispatcher,
    @MainDispatcher private val main: CoroutineDispatcher,
) : DownloadRepository {

    private val scope = CoroutineScope(SupervisorJob() + io)
    private val exportJobs = ConcurrentHashMap<String, Job>()
    private val localDisplayNames = ConcurrentHashMap<String, String>()
    private val listenerRegistered = AtomicBoolean(false)
    private val downloader = MultiConnectionDownloader(httpClient)
    private val telemetryFlow = MutableStateFlow<Map<String, DownloadTelemetry>>(emptyMap())

    /** Limits simultaneous exported episode jobs. Separate from connections per file. */
    private val exportGate = ExportGate()

    init {
        scope.launch(main) { runCatching { registerOfflineListener() } }
    }

    override fun observeDownloads(): Flow<List<DownloadRecord>> = combine(
        downloadDao.observeAll(),
        telemetryFlow,
    ) { rows, telemetry ->
        rows.filter { it.status != DownloadStatus.CANCELED.name }
            .map { it.toDomain(telemetry[it.id] ?: DownloadTelemetry()) }
    }

    override suspend fun enqueue(draft: DownloadRequestDraft): Result<String> {
        val result = runCatching {
        val settings = settingsRepository.settings.first()
        val sourceUrl = draft.sourceUrl.trim()
        validateDraft(draft, sourceUrl)

        // Duplicate prevention: an active or completed download for this episode
        // and storage type is reused instead of creating a second copy.
        val existing = downloadDao.findActiveOrCompleted(draft.animeId, draft.episodeNumber)
            .firstOrNull { DownloadRules.isDuplicateTask(it.storageType, it.status, draft.storageType.name) }
        if (existing != null) return@runCatching existing.id

        if (DownloadRules.isHttpUrl(sourceUrl)) {
            val online = networkMonitor.isOnline.first()
            if (!online) error("You are offline. Connect to the internet and try again.")
            if (settings.wifiOnlyDownloads && !networkMonitor.isWifiConnected()) {
                error("Wi-Fi only downloads are enabled. Connect to Wi-Fi or turn this off in Settings.")
            }
        }

        when (draft.storageType) {
            DownloadStorageType.EXPORTED_FILE -> {
                if (DownloadRules.isHttpUrl(sourceUrl) && FileNames.isSegmentedMime(draft.mimeType)) {
                    error("This is a segmented stream. It can only be kept as a managed offline package, not as a single folder file.")
                }
                val treeUri = settings.exportDirectoryUri?.takeIf { it.isNotBlank() }
                    ?: error("Choose a download folder first. The suggested folder is Movies/TeAmoRoll.")
                if (!saf.hasPersistedWritePermission(Uri.parse(treeUri))) {
                    error("Folder access was lost. Choose the download folder again in Downloads or Settings.")
                }
            }
            DownloadStorageType.MANAGED_OFFLINE -> {
                if (!DownloadRules.isHttpUrl(sourceUrl)) {
                    error("Managed offline packages need an authorised network source.")
                }
                if (!FileNames.isSegmentedMime(draft.mimeType)) {
                    error("Only HLS or DASH streams can be kept as managed offline packages.")
                }
            }
        }

        checkInitialSpace(draft.totalBytesHint)

        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val entity = DownloadEntity(
            id = id,
            animeId = draft.animeId,
            animeTitle = draft.animeTitle,
            episodeNumber = draft.episodeNumber,
            episodeTitle = draft.episodeTitle,
            seasonNumber = draft.seasonNumber,
            isMovie = draft.isMovie,
            storageType = draft.storageType.name,
            sourceProvider = draft.providerName,
            sourceUrl = sourceUrl,
            mimeType = draft.mimeType,
            qualityLabel = draft.qualityLabel,
            status = DownloadStatus.QUEUED.name,
            bytesDownloaded = 0L,
            totalBytes = draft.totalBytesHint,
            localUri = null,
            locationLabel = null,
            error = null,
            createdAt = now,
            updatedAt = now,
        )
        downloadDao.upsert(entity)
        updateTelemetry(
            id,
            DownloadTelemetry(
                requestedConnections = if (draft.storageType == DownloadStorageType.EXPORTED_FILE) {
                    settings.safeConnectionsPerDownload
                } else {
                    0
                },
                note = if (draft.storageType == DownloadStorageType.MANAGED_OFFLINE) {
                    MANAGED_CONNECTION_NOTE
                } else {
                    "Queued"
                },
            ),
        )
        when (draft.storageType) {
            DownloadStorageType.EXPORTED_FILE -> startExport(entity)
            DownloadStorageType.MANAGED_OFFLINE -> enqueueManaged(entity, draft.mimeType)
        }
        id
        }
        result.onFailure { error ->
            Diagnostics.error(
                category = DiagnosticCategory.DOWNLOADS,
                component = "DownloadRepositoryImpl",
                code = "DOWNLOAD_ENQUEUE_FAILED",
                message = "Could not start a download for ${draft.animeTitle} episode ${draft.episodeNumber}.",
                throwable = error,
            )
        }
        return result
    }

    override suspend fun enqueueLocalCopy(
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
    ): Result<String> = runCatching {
        val uri = Uri.parse(contentUri)
        require(uri.scheme == "content") { "The local file address is not valid. Pick the file again." }
        val resolvedMime = mimeType?.takeIf { it.isNotBlank() }
            ?: runCatching { context.contentResolver.getType(uri) }.getOrNull()
            ?: guessMimeType(displayName)
        val draft = DownloadRequestDraft(
            animeId = animeId,
            animeTitle = animeTitle,
            episodeNumber = episodeNumber,
            episodeTitle = episodeTitle,
            seasonNumber = seasonNumber,
            isMovie = isMovie,
            storageType = DownloadStorageType.EXPORTED_FILE,
            providerName = "Local file",
            sourceUrl = contentUri,
            mimeType = resolvedMime,
            qualityLabel = "Original file",
            totalBytesHint = sizeBytes ?: querySize(uri),
        )
        val id = enqueue(draft).getOrThrow()
        if (!displayName.isNullOrBlank()) localDisplayNames[id] = displayName
        id
    }

    override suspend fun pause(id: String): Result<Unit> = runCatching {
        val entity = downloadDao.getById(id) ?: error("Download not found.")
        when (entity.storageType) {
            DownloadStorageType.EXPORTED_FILE.name -> {
                // Mark PAUSED first so the cancelling job keeps its partial file.
                downloadDao.updateState(
                    id = id,
                    status = DownloadStatus.PAUSED.name,
                    bytesDownloaded = entity.bytesDownloaded,
                    totalBytes = entity.totalBytes,
                    localUri = entity.localUri,
                    locationLabel = entity.locationLabel,
                    error = null,
                    updatedAt = now(),
                )
                exportJobs[id]?.cancel()
                telemetryFlow.update { current ->
                    val existing = current[id] ?: DownloadTelemetry()
                    current + (id to existing.copy(activeConnections = 0, speedBytesPerSec = 0L, note = "Paused"))
                }
            }
            DownloadStorageType.MANAGED_OFFLINE.name -> {
                withContext(main) { offline.downloadManager.setStopReason(id, PAUSE_STOP_REASON) }
                downloadDao.updateState(
                    id = id,
                    status = DownloadStatus.PAUSED.name,
                    bytesDownloaded = entity.bytesDownloaded,
                    totalBytes = entity.totalBytes,
                    localUri = entity.localUri,
                    locationLabel = entity.locationLabel,
                    error = null,
                    updatedAt = now(),
                )
            }
            else -> error("Unsupported download type.")
        }
    }

    override suspend fun resume(id: String): Result<Unit> = runCatching {
        val entity = downloadDao.getById(id) ?: error("Download not found.")
        if (entity.status == DownloadStatus.COMPLETED.name) return@runCatching
        downloadDao.updateState(
            id, DownloadStatus.QUEUED.name, entity.bytesDownloaded, entity.totalBytes,
            entity.localUri, entity.locationLabel, null, now(),
        )
        when (entity.storageType) {
            DownloadStorageType.EXPORTED_FILE.name -> {
                startExport(entity.copy(status = DownloadStatus.QUEUED.name))
            }
            DownloadStorageType.MANAGED_OFFLINE.name -> {
                withContext(main) {
                    val manager = offline.downloadManager
                    manager.setStopReason(id, Download.STOP_REASON_NONE)
                    if (manager.downloadsPaused) manager.resumeDownloads()
                }
                TeAmoDownloadService.start(context)
            }
            else -> error("Unsupported download type.")
        }
    }

    override suspend fun cancel(id: String): Result<Unit> = runCatching {
        val entity = downloadDao.getById(id)
        exportJobs.remove(id)?.cancel()
        if (entity?.storageType == DownloadStorageType.MANAGED_OFFLINE.name) {
            withContext(main) { offline.downloadManager.removeDownload(id) }
        }
        localDisplayNames.remove(id)
        cleanupTemporaryFiles(id)
        telemetryFlow.update { it - id }
        downloadDao.delete(id)
    }

    override suspend fun retry(id: String): Result<Unit> = runCatching {
        val entity = downloadDao.getById(id) ?: error("Download not found.")
        when (entity.storageType) {
            DownloadStorageType.MANAGED_OFFLINE.name -> {
                withContext(main) { offline.downloadManager.removeDownload(id) }
                downloadDao.delete(id)
                cleanupTemporaryFiles(id)
                telemetryFlow.update { it - id }
                enqueue(
                    DownloadRequestDraft(
                        animeId = entity.animeId,
                        animeTitle = entity.animeTitle,
                        episodeNumber = entity.episodeNumber,
                        episodeTitle = entity.episodeTitle,
                        seasonNumber = entity.seasonNumber,
                        isMovie = entity.isMovie,
                        storageType = DownloadStorageType.MANAGED_OFFLINE,
                        providerName = entity.sourceProvider,
                        sourceUrl = entity.sourceUrl,
                        mimeType = entity.mimeType,
                        qualityLabel = entity.qualityLabel,
                        totalBytesHint = entity.totalBytes,
                    ),
                ).getOrThrow()
            }
            DownloadStorageType.EXPORTED_FILE.name -> {
                val settings = settingsRepository.settings.first()
                val updated = entity.copy(
                    status = DownloadStatus.QUEUED.name,
                    bytesDownloaded = 0L,
                    localUri = null,
                    locationLabel = null,
                    error = null,
                    updatedAt = now(),
                )
                downloadDao.upsert(updated)
                updateTelemetry(
                    id,
                    DownloadTelemetry(
                        requestedConnections = settings.safeConnectionsPerDownload,
                        note = if (DownloadRules.isHttpUrl(updated.sourceUrl)) "Retrying; partial data is reused when possible" else "Queued",
                    ),
                )
                startExport(updated)
            }
            else -> error("Unsupported download type.")
        }
        Unit
    }

    override suspend fun delete(id: String): Result<Unit> = runCatching {
        val entity = downloadDao.getById(id)
        exportJobs.remove(id)?.cancel()
        if (entity != null) {
            when (entity.storageType) {
                DownloadStorageType.MANAGED_OFFLINE.name -> {
                    withContext(main) { offline.downloadManager.removeDownload(id) }
                }
                DownloadStorageType.EXPORTED_FILE.name -> {
                    entity.localUri?.let { uri ->
                        val parsed = Uri.parse(uri)
                        if (saf.documentExists(parsed)) saf.delete(parsed)
                    }
                }
            }
            downloadDao.delete(id)
        }
        localDisplayNames.remove(id)
        cleanupTemporaryFiles(id)
        telemetryFlow.update { it - id }
        // Library metadata, watch progress and history live in other tables and
        // are never touched by deleting a download.
    }

    override suspend fun deleteAllForAnime(animeId: Long): Result<Unit> = runCatching {
        downloadDao.getAll().filter { it.animeId == animeId }.forEach { delete(it.id).getOrThrow() }
    }

    // ---------------------------------------------------------------------
    // Type A export pipeline
    // ---------------------------------------------------------------------

    private fun startExport(entity: DownloadEntity) {
        exportJobs.remove(entity.id)?.cancel()
        exportJobs[entity.id] = scope.launch { runExport(entity) }
    }

    private suspend fun runExport(entity: DownloadEntity) {
        val tempFile = File(File(context.cacheDir, EXPORT_TMP_DIR), "${entity.id}.part")
        val metaFile = File(tempFile.parentFile, tempFile.name + ".meta.json")
        val displayName = localDisplayNames.remove(entity.id)
        var createdDocumentUri: String? = null
        var acquired = false
        try {
            val initial = downloadDao.getById(entity.id) ?: return
            if (initial.status == DownloadStatus.PAUSED.name ||
                initial.status == DownloadStatus.CANCELED.name ||
                initial.status == DownloadStatus.COMPLETED.name
            ) return
            val settings = settingsRepository.settings.first()
            // Separate control B: how many independent episode jobs may run at once.
            val desired = settings.safeSimultaneousDownloads.coerceIn(1, MAX_SIMULTANEOUS_EXPORTS)
            exportGate.acquire(desired, MAX_SIMULTANEOUS_EXPORTS)
            acquired = true
            val afterSlot = downloadDao.getById(entity.id) ?: return
            if (afterSlot.status == DownloadStatus.PAUSED.name || afterSlot.status == DownloadStatus.CANCELED.name) return
            downloadDao.updateState(
                entity.id, DownloadStatus.DOWNLOADING.name, afterSlot.bytesDownloaded, afterSlot.totalBytes,
                null, null, null, now(),
            )
            val treeUriString = settings.exportDirectoryUri
                ?: error("No download folder is selected. Choose Movies/TeAmoRoll first.")
            val treeUri = Uri.parse(treeUriString)
            if (!saf.hasPersistedWritePermission(treeUri)) {
                error("Folder access was lost. Choose the download folder again.")
            }
            val directory = saf.ensureExportDirectory(treeUri, entity.animeTitle, entity.seasonNumber, entity.isMovie)
                ?: error("Could not create the TeAmoRoll folders in the selected location.")
            val isHttp = DownloadRules.isHttpUrl(entity.sourceUrl)
            val extension = FileNames.exportExtension(
                mimeType = entity.mimeType,
                sourceUrl = if (isHttp) entity.sourceUrl else null,
                displayName = displayName,
            )
            val fileName = FileNames.exportFileName(entity.isMovie, entity.episodeNumber, extension)
            val mimeType = entity.mimeType?.takeIf { it.isNotBlank() } ?: "video/mp4"
            val folderLabel = (
                listOf(FileNames.ROOT_FOLDER) +
                    FileNames.exportFolderSegments(entity.animeTitle, entity.seasonNumber, entity.isMovie)
                ).joinToString("/")

            if (!isHttp) {
                val uri = Uri.parse(entity.sourceUrl)
                val input = saf.openInputStream(uri)
                    ?: error("Could not read the selected local file. Permission may have been revoked.")
                val knownSize = entity.totalBytes ?: querySize(uri) ?: -1L
                requireExternalSpace(knownSize)
                val doc = saf.createUniqueFile(directory, fileName, mimeType)
                    ?: error("Could not create the file in the selected folder.")
                createdDocumentUri = doc.uri.toString()
                val output = saf.openOutputStream(doc.uri)
                    ?: error("Could not open the destination file for writing.")
                val written = input.use { ins -> output.use { out -> copyTracked(entity.id, ins, out, knownSize) } }
                val finalSize = if (knownSize > 0L) knownSize else written
                downloadDao.updateState(
                    entity.id, DownloadStatus.COMPLETED.name, finalSize, finalSize.takeIf { it > 0L },
                    doc.uri.toString(), "$folderLabel/${doc.name ?: fileName}", null, now(),
                )
            } else {
                val requested = settings.safeConnectionsPerDownload
                val config = MultiConnectionConfig(
                    requestedConnections = requested,
                    maxConnections = deviceConnectionCap(),
                    allowResume = true,
                )
                tempFile.parentFile?.mkdirs()
                var lastTotal = entity.totalBytes
                var spaceChecked = false
                val outcome = downloader.download(
                    url = entity.sourceUrl,
                    tempFile = tempFile,
                    metaFile = metaFile,
                    userAgent = NetworkModule.USER_AGENT,
                    config = config,
                ) { progress ->
                    lastTotal = progress.totalBytes.takeIf { it > 0L } ?: lastTotal
                    if (!spaceChecked && progress.totalBytes > 0L) {
                        requireExternalSpace(progress.totalBytes)
                        requireCacheSpace(progress.totalBytes)
                        spaceChecked = true
                    }
                    updateTelemetry(
                        entity.id,
                        DownloadTelemetry(
                            requestedConnections = progress.requestedConnections,
                            effectiveConnections = progress.effectiveConnections,
                            activeConnections = progress.activeConnections,
                            speedBytesPerSec = progress.speedBytesPerSec,
                            note = progress.note,
                        ),
                    )
                    downloadDao.updateState(
                        entity.id,
                        DownloadStatus.DOWNLOADING.name,
                        progress.bytesDownloaded,
                        progress.totalBytes.takeIf { it > 0L } ?: lastTotal,
                        null,
                        null,
                        null,
                        now(),
                    )
                }
                currentCoroutineContext().ensureActive()
                val doc = saf.createUniqueFile(directory, fileName, mimeType)
                    ?: error("Could not create the file in the selected folder.")
                createdDocumentUri = doc.uri.toString()
                val output = saf.openOutputStream(doc.uri)
                    ?: error("Could not open the destination file for writing.")
                tempFile.inputStream().use { ins -> output.use { out -> ins.copyTo(out, COPY_BUFFER_BYTES) } }
                val size = outcome.bytesDownloaded.takeIf { it > 0L } ?: tempFile.length()
                tempFile.delete()
                metaFile.delete()
                updateTelemetry(
                    entity.id,
                    DownloadTelemetry(
                        requestedConnections = outcome.requestedConnections,
                        effectiveConnections = outcome.effectiveConnections,
                        activeConnections = 0,
                        speedBytesPerSec = 0L,
                        note = outcome.note ?: "Completed",
                    ),
                )
                downloadDao.updateState(
                    entity.id, DownloadStatus.COMPLETED.name, size, size.takeIf { it > 0L },
                    doc.uri.toString(), "$folderLabel/${doc.name ?: fileName}", null, now(),
                )
            }
        } catch (e: CancellationException) {
            // A cancelled export must not leave a half-written document in the user folder.
            if (createdDocumentUri != null) {
                runCatching { saf.delete(Uri.parse(createdDocumentUri)) }
            }
            // Keep the partial file and sidecar when the user paused so Resume continues.
            val record = runCatching { downloadDao.getById(entity.id) }.getOrNull()
            if (record == null || record.status != DownloadStatus.PAUSED.name) {
                tempFile.delete()
                metaFile.delete()
            }
            throw e
        } catch (e: Exception) {
            Diagnostics.error(
                category = DiagnosticCategory.DOWNLOADS,
                component = "DownloadRepositoryImpl",
                code = "DOWNLOAD_FAILED",
                message = "Download failed for ${entity.animeTitle} episode ${entity.episodeNumber}.",
                throwable = e,
            )
            if (createdDocumentUri != null) saf.delete(Uri.parse(createdDocumentUri))
            val record = downloadDao.getById(entity.id)
            if (record != null &&
                record.status != DownloadStatus.PAUSED.name &&
                record.status != DownloadStatus.CANCELED.name
            ) {
                val existingTelemetry = telemetryFlow.value[entity.id] ?: DownloadTelemetry()
                updateTelemetry(
                    entity.id,
                    existingTelemetry.copy(
                        activeConnections = 0,
                        speedBytesPerSec = 0L,
                        note = if (DownloadRules.isHttpUrl(entity.sourceUrl)) "Failed. Retry to resume if the server still supports ranges." else "Failed",
                    ),
                )
                downloadDao.updateState(
                    record.id, DownloadStatus.FAILED.name, record.bytesDownloaded, record.totalBytes,
                    null, null, e.message ?: "Download failed. Try again.", now(),
                )
            }
        } finally {
            if (acquired) exportGate.release(MAX_SIMULTANEOUS_EXPORTS)
            exportJobs.remove(entity.id)
        }
    }

    /**
     * Small fair-ish gate for independent episode export jobs. The limit is
     * taken from settings when a job starts, so changing "Simultaneous episode
     * downloads" affects jobs started afterwards. This is separate from
     * per-file byte-range connections.
     */
    private class ExportGate {
        private data class Waiter(val limit: Int, val signal: CompletableDeferred<Unit>)

        private val waiters = ArrayDeque<Waiter>()
        private var active = 0

        suspend fun acquire(desired: Int, max: Int) {
            val limit = desired.coerceIn(1, max)
            val signal = CompletableDeferred<Unit>()
            val wait = synchronized(this) {
                if (active < limit) {
                    active++
                    false
                } else {
                    waiters.addLast(Waiter(limit, signal))
                    true
                }
            }
            if (!wait) return
            try {
                signal.await()
            } catch (e: CancellationException) {
                val granted = synchronized(this) {
                    if (waiters.removeIf { it.signal === signal }) {
                        false
                    } else {
                        true
                    }
                }
                if (granted) release(max)
                throw e
            }
        }

        fun release(max: Int) {
            synchronized(this) {
                active = (active - 1).coerceAtLeast(0)
                val iterator = waiters.iterator()
                while (iterator.hasNext() && active < max) {
                    val waiter = iterator.next()
                    if (active < waiter.limit) {
                        iterator.remove()
                        active++
                        waiter.signal.complete(Unit)
                    }
                }
            }
        }
    }

    private suspend fun copyTracked(
        id: String,
        input: InputStream,
        output: OutputStream,
        totalBytes: Long,
    ): Long {
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        var copied = 0L
        var lastUpdate = 0L
        val knownTotal = totalBytes.takeIf { it > 0L }
        while (true) {
            currentCoroutineContext().ensureActive()
            val read = input.read(buffer)
            if (read <= 0) break
            output.write(buffer, 0, read)
            copied += read
            val nowMs = System.currentTimeMillis()
            if (nowMs - lastUpdate >= 350L) {
                lastUpdate = nowMs
                downloadDao.updateState(id, DownloadStatus.DOWNLOADING.name, copied, knownTotal, null, null, null, nowMs)
            }
        }
        output.flush()
        downloadDao.updateState(id, DownloadStatus.DOWNLOADING.name, copied, knownTotal, null, null, null, now())
        return copied
    }

    // ---------------------------------------------------------------------
    // Type B managed offline pipeline (Media3 DownloadManager)
    // ---------------------------------------------------------------------

    private suspend fun enqueueManaged(entity: DownloadEntity, mimeType: String?) {
        val normalizedMime = normalizeSegmentedMime(mimeType)
        val settings = settingsRepository.settings.first()
        val maxParallelJobs = settings.safeSimultaneousDownloads.coerceAtLeast(1)
        withContext(main) {
            val request = offline.buildRequest(entity.id, entity.sourceUrl, normalizedMime)
            val manager = offline.downloadManager
            // maxParallelDownloads limits simultaneous media jobs, not TCP connections per file.
            runCatching { manager.maxParallelDownloads = maxParallelJobs }
            if (manager.downloadsPaused) manager.resumeDownloads()
            val serviceStarted = TeAmoDownloadService.addDownload(context, request)
            if (!serviceStarted) {
                // Foreground service start can be refused in restricted states.
                // The manager still runs while the app process is alive.
                manager.addDownload(request)
                if (manager.downloadsPaused) manager.resumeDownloads()
            }
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun registerOfflineListener() {
        if (!listenerRegistered.compareAndSet(false, true)) return
        withContext(main) {
            offline.downloadManager.addListener(object : DownloadManager.Listener {
                override fun onDownloadChanged(
                    downloadManager: DownloadManager,
                    download: Download,
                    finalFailure: Exception?,
                ) {
                    scope.launch { runCatching { syncManagedDownload(download) } }
                }

                override fun onDownloadRemoved(downloadManager: DownloadManager, download: Download) {
                    // The database row is removed by delete/cancel/retry.
                }
            })
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun syncManagedDownload(download: Download) {
        val record = downloadDao.getById(download.request.id) ?: return
        val status = when (download.state) {
            Download.STATE_QUEUED -> DownloadStatus.QUEUED
            Download.STATE_STOPPED -> DownloadStatus.PAUSED
            Download.STATE_DOWNLOADING -> DownloadStatus.DOWNLOADING
            Download.STATE_COMPLETED -> DownloadStatus.COMPLETED
            Download.STATE_FAILED -> DownloadStatus.FAILED
            Download.STATE_REMOVING, Download.STATE_RESTARTING -> return
            else -> return
        }
        val total = download.contentLength.takeIf { it > 0L } ?: record.totalBytes
        val measured = download.bytesDownloaded.coerceAtLeast(0L)
        val bytes = when {
            download.state == Download.STATE_COMPLETED -> total ?: measured
            measured > 0L -> measured
            else -> record.bytesDownloaded
        }
        val error = if (status == DownloadStatus.FAILED) {
            Diagnostics.error(
                category = DiagnosticCategory.DOWNLOADS,
                component = "DownloadRepositoryImpl",
                code = "MANAGED_DOWNLOAD_FAILED",
                message = "Managed offline download failed for ${record.animeTitle} episode ${record.episodeNumber}.",
            )
            "Download failed. Check your connection and try again."
        } else {
            null
        }
        val localUri = if (status == DownloadStatus.COMPLETED) record.sourceUrl else record.localUri
        val location = if (status == DownloadStatus.COMPLETED) {
            "App storage • Managed offline package"
        } else {
            record.locationLabel
        }
        downloadDao.updateState(record.id, status.name, bytes, total, localUri, location, error, now())
        updateTelemetry(
            record.id,
            DownloadTelemetry(
                requestedConnections = 0,
                effectiveConnections = 0,
                activeConnections = 0,
                speedBytesPerSec = 0L,
                note = MANAGED_CONNECTION_NOTE,
            ),
        )
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private fun validateDraft(draft: DownloadRequestDraft, sourceUrl: String) {
        require(draft.animeTitle.isNotBlank()) { "Anime title is missing." }
        require(draft.episodeNumber >= 1) { "Episode number is invalid." }
        require(sourceUrl.isNotBlank()) { "Download source address is missing." }
        if (sourceUrl.startsWith("http://", ignoreCase = true)) {
            // Cleartext is not allowed by the network security policy; reject early.
            error("Only HTTPS sources are allowed for downloads.")
        }
        require(DownloadRules.isAllowedDownloadSource(sourceUrl)) {
            "Only secure web links and local content files are allowed for downloads."
        }
    }

    private fun checkInitialSpace(requiredBytes: Long?) {
        val available = minOf(externalFreeBytes(), cacheFreeBytes())
        if (!DownloadRules.hasEnoughSpace(available, requiredBytes)) {
            error(
                "Not enough free space. Free at least " +
                    Formatters.bytes((requiredBytes ?: 0L) + DownloadRules.SAFETY_MARGIN_BYTES) + " and try again.",
            )
        }
    }

    private fun requireExternalSpace(bytes: Long) {
        if (bytes > 0L && externalFreeBytes() < bytes + DownloadRules.SAFETY_MARGIN_BYTES) {
            error("Not enough free space in the download location.")
        }
    }

    private fun requireCacheSpace(bytes: Long) {
        if (bytes > 0L && cacheFreeBytes() < bytes + DownloadRules.SAFETY_MARGIN_BYTES) {
            error("Not enough temporary free space for this download.")
        }
    }

    private fun externalFreeBytes(): Long {
        val path = context.getExternalFilesDir(null)?.path ?: context.filesDir.path
        return runCatching { StatFs(path).availableBytes }.getOrDefault(0L)
    }

    private fun cacheFreeBytes(): Long =
        runCatching { StatFs(context.cacheDir.path).availableBytes }.getOrDefault(0L)

    private fun querySize(uri: Uri): Long? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (index >= 0 && !cursor.isNull(index)) cursor.getLong(index) else null
            } else {
                null
            }
        }
    }.getOrNull()

    private fun guessMimeType(displayName: String?): String? {
        val ext = displayName?.substringAfterLast('.', "")?.lowercase() ?: return null
        return when (ext) {
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "avi" -> "video/x-msvideo"
            "ts" -> "video/mp2t"
            "3gp" -> "video/3gpp"
            else -> null
        }
    }

    private fun normalizeSegmentedMime(mimeType: String?): String? {
        val mime = mimeType?.lowercase()?.substringBefore(';')?.trim() ?: return null
        return when {
            mime.contains("mpegurl") -> MimeTypes.APPLICATION_M3U8
            mime == "application/dash+xml" -> MimeTypes.APPLICATION_MPD
            else -> mimeType
        }
    }

    private fun now(): Long = System.currentTimeMillis()

    private fun updateTelemetry(id: String, telemetry: DownloadTelemetry) {
        telemetryFlow.update { current -> current + (id to telemetry) }
    }

    private fun cleanupTemporaryFiles(id: String) {
        val tempFile = File(File(context.cacheDir, EXPORT_TMP_DIR), "$id.part")
        tempFile.delete()
        File(tempFile.parentFile, tempFile.name + ".meta.json").delete()
    }

    /** Low-memory devices get fewer parallel range connections. */
    private fun deviceConnectionCap(): Int {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memoryClassMb = manager?.memoryClass ?: 128
        return when {
            memoryClassMb < 128 -> 2
            memoryClassMb < 256 -> 8
            else -> 32
        }
    }

    private fun DownloadEntity.toDomain(telemetry: DownloadTelemetry = DownloadTelemetry()): DownloadRecord = DownloadRecord(
        id = id,
        animeId = animeId,
        animeTitle = animeTitle,
        episodeNumber = episodeNumber,
        episodeTitle = episodeTitle,
        seasonNumber = seasonNumber,
        isMovie = isMovie,
        storageType = runCatching { DownloadStorageType.valueOf(storageType) }
            .getOrDefault(DownloadStorageType.EXPORTED_FILE),
        sourceProvider = sourceProvider,
        sourceUrl = sourceUrl,
        mimeType = mimeType,
        qualityLabel = qualityLabel,
        status = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.FAILED),
        bytesDownloaded = bytesDownloaded,
        totalBytes = totalBytes,
        localUri = localUri,
        locationLabel = locationLabel,
        error = error,
        createdAt = createdAt,
        updatedAt = updatedAt,
        telemetry = telemetry,
    )

    companion object {
        private const val PAUSE_STOP_REASON = 1
        private const val COPY_BUFFER_BYTES = 64 * 1024
        private const val EXPORT_TMP_DIR = "export_tmp"
        private const val MAX_SIMULTANEOUS_EXPORTS = 3
        private const val MANAGED_CONNECTION_NOTE = "Managed offline download: Media3 controls segment downloads. Connections per download apply to direct HTTP files."
    }
}
