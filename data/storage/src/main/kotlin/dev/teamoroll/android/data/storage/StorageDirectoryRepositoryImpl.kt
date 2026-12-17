package dev.teamoroll.android.data.storage

import android.content.Context
import android.net.Uri
import android.os.StatFs
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.teamoroll.android.core.common.IoDispatcher
import dev.teamoroll.android.core.diagnostics.DiagnosticCategory
import dev.teamoroll.android.core.diagnostics.Diagnostics
import dev.teamoroll.android.core.model.FileNames
import dev.teamoroll.android.core.model.StorageLocation
import dev.teamoroll.android.core.storage.SafDocumentStore
import dev.teamoroll.android.domain.storage.SettingsRepository
import dev.teamoroll.android.domain.storage.StorageDirectoryRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StorageDirectoryRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val saf: SafDocumentStore,
    @IoDispatcher private val io: CoroutineDispatcher,
) : StorageDirectoryRepository {

    override val location: Flow<StorageLocation> = settingsRepository.settings.map { settings ->
        val uri = settings.exportDirectoryUri
        StorageLocation(
            treeUri = uri,
            label = settings.exportDirectoryLabel,
            accessible = !uri.isNullOrBlank() && saf.hasPersistedWritePermission(Uri.parse(uri)),
            rootFolderName = FileNames.ROOT_FOLDER,
        )
    }

    override suspend fun setDirectory(treeUri: String, label: String?): Result<StorageLocation> =
        withContext(io) {
            runCatching {
                val uri = Uri.parse(treeUri)
                require(uri.scheme == "content") { "Choose a folder with the system folder picker." }
                val permissionOk = saf.hasPersistedWritePermission(uri) || saf.takePersistablePermission(uri)
                require(permissionOk) { "Folder access was denied. Choose another folder." }
                val root = saf.ensureTeAmoRoot(uri)
                    ?: error("The selected folder cannot be written. Choose another folder.")
                val labelValue = label?.takeIf { it.isNotBlank() }
                    ?: saf.treeLabel(uri)
                    ?: uri.lastPathSegment
                settingsRepository.setExportDirectory(treeUri, labelValue)
                StorageLocation(
                    treeUri = treeUri,
                    label = labelValue,
                    accessible = true,
                    rootFolderName = root.name ?: FileNames.ROOT_FOLDER,
                )
            }.onFailure { error ->
                Diagnostics.error(
                    category = DiagnosticCategory.STORAGE,
                    component = "StorageDirectoryRepositoryImpl",
                    code = "DOWNLOAD_FOLDER_SETUP_FAILED",
                    message = "Could not use the selected download folder.",
                    throwable = error,
                )
            }
        }

    override suspend fun restoreAccess(): Boolean = withContext(io) {
        val uri = settingsRepository.settings.first().exportDirectoryUri ?: return@withContext false
        saf.hasPersistedWritePermission(Uri.parse(uri))
    }

    override suspend fun clear(): Result<Unit> = withContext(io) {
        runCatching {
            // Existing exported files and their permissions are intentionally left
            // untouched so earlier downloads stay playable and visible.
            settingsRepository.setExportDirectory(null, null)
        }.onFailure { error ->
            Diagnostics.error(
                category = DiagnosticCategory.STORAGE,
                component = "StorageDirectoryRepositoryImpl",
                code = "DOWNLOAD_FOLDER_CLEAR_FAILED",
                message = "Could not clear the saved download folder selection.",
                throwable = error,
            )
        }
    }

    override suspend fun freeSpaceBytes(): Long = withContext(io) {
        val path = context.getExternalFilesDir(null)?.path ?: context.filesDir.path
        runCatching { StatFs(path).availableBytes }.getOrDefault(0L)
    }
}
