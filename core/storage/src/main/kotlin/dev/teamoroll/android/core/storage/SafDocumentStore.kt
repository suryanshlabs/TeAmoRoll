package dev.teamoroll.android.core.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.teamoroll.android.core.model.FileNames
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Thin Storage Access Framework layer. All exported media goes through a
 * user selected document tree; no filesystem paths and no broad storage
 * permissions are used.
 */
@Singleton
class SafDocumentStore @Inject constructor(@ApplicationContext private val context: Context) {

    fun hasPersistedWritePermission(treeUri: Uri): Boolean =
        context.contentResolver.persistedUriPermissions.any {
            it.uri == treeUri && it.isWritePermission && it.isReadPermission
        }

    fun takePersistablePermission(treeUri: Uri): Boolean = try {
        context.contentResolver.takePersistableUriPermission(
            treeUri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        true
    } catch (_: SecurityException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }

    fun releasePersistablePermission(treeUri: Uri) {
        try {
            context.contentResolver.releasePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        } catch (_: SecurityException) {
            // Permission was not held.
        }
    }

    fun treeLabel(treeUri: Uri): String? {
        val fromTree = runCatching { DocumentFile.fromTreeUri(context, treeUri)?.name }.getOrNull()
        return fromTree?.takeIf { it.isNotBlank() } ?: treeUri.lastPathSegment
    }

    fun rootDirectory(treeUri: Uri): DocumentFile? {
        if (!hasPersistedWritePermission(treeUri)) return null
        val tree = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull() ?: return null
        if (!tree.exists() || !tree.isDirectory) return null
        return if (tree.name == FileNames.ROOT_FOLDER) tree else tree
    }

    /** Returns (and creates when needed) the TeAmoRoll folder inside the selected tree. */
    fun ensureTeAmoRoot(treeUri: Uri): DocumentFile? {
        val tree = rootDirectory(treeUri) ?: return null
        // If the user picked the TeAmoRoll folder itself, do not nest it again.
        if (tree.name?.equals(FileNames.ROOT_FOLDER, ignoreCase = true) == true) return tree
        return ensureDirectory(tree, FileNames.ROOT_FOLDER)
    }

    fun ensureDirectory(parent: DocumentFile, rawName: String): DocumentFile? {
        val safeName = FileNames.sanitizeSegment(rawName)
        val existing = parent.findFile(safeName)
        if (existing != null) {
            return existing.takeIf { it.isDirectory && it.canWrite() }
        }
        return runCatching { parent.createDirectory(safeName) }.getOrNull()?.takeIf { it.isDirectory }
    }

    fun ensureExportDirectory(
        treeUri: Uri,
        animeTitle: String,
        seasonNumber: Int,
        isMovie: Boolean,
    ): DocumentFile? {
        var current = ensureTeAmoRoot(treeUri) ?: return null
        for (segment in FileNames.exportFolderSegments(animeTitle, seasonNumber, isMovie)) {
            current = ensureDirectory(current, segment) ?: return null
        }
        return current
    }

    /** Creates a file with a unique display name. Returns null when creation fails. */
    fun createUniqueFile(directory: DocumentFile, displayName: String, mimeType: String): DocumentFile? {
        val safeName = FileNames.sanitizeSegment(displayName.substringBeforeLast('.'), "video") +
            displayName.substringAfterLast('.', "").let { if (it.isBlank()) "" else "." + it }
        val base = safeName.substringBeforeLast('.', safeName)
        val ext = safeName.substringAfterLast('.', "")
        var candidate = safeName
        var index = 1
        while (directory.findFile(candidate) != null && index < 1000) {
            candidate = if (ext.isNotEmpty()) "$base ($index).$ext" else "$base ($index)"
            index++
        }
        val type = mimeType.ifBlank { "application/octet-stream" }
        return runCatching { directory.createFile(type, candidate) }.getOrNull()
    }

    fun findDocumentByName(directory: DocumentFile, displayName: String): DocumentFile? =
        directory.findFile(FileNames.sanitizeSegment(displayName.substringBeforeLast('.'), "video"))

    fun openOutputStream(uri: Uri): OutputStream? =
        runCatching { context.contentResolver.openOutputStream(uri, "w") }.getOrNull()

    fun openInputStream(uri: Uri) =
        runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()

    fun delete(uri: Uri): Boolean = runCatching {
        DocumentFile.fromSingleUri(context, uri)?.delete() ?: false
    }.getOrDefault(false)

    fun documentExists(uri: Uri): Boolean =
        runCatching { DocumentFile.fromSingleUri(context, uri)?.exists() == true }.getOrDefault(false)

    fun canWrite(uri: Uri): Boolean =
        runCatching { DocumentFile.fromSingleUri(context, uri)?.canWrite() == true }.getOrDefault(false)
}
