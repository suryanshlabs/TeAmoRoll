package dev.teamoroll.android.domain.extension

import kotlinx.coroutines.flow.Flow

/**
 * Domain entry point for the extension layer used by Manage Sources,
 * Settings > Extensions and the category source browsers.
 */
interface ExtensionCatalogRepository {
    val repositories: Flow<List<ExtensionRepository>>
    val installedPackages: Flow<List<ExtensionPackage>>
    val sourceEntries: Flow<List<SourceEntry>>
    val storeEntries: Flow<List<ExtensionStoreEntry>>

    /** Seed the store from a bundled `repo.json` document. Merge, never drop installed data. */
    suspend fun seedStore(bundledRepoJson: String)

    /** Pull a store index (repo.json) from a URL and replace the store list. */
    suspend fun refreshStore(url: String): Result<Int>

    /** Install one package from the store (downloads the APK and loads it). */
    suspend fun installPackage(packageName: String): Result<Unit>

    /** Install a local extension APK selected by the user (SAF). */
    suspend fun installFromApk(bytes: ByteArray, fileName: String): Result<String>

    /** Remove an installed extension and its sources. */
    suspend fun uninstallPackage(packageName: String): Result<Unit>

    /** Reload all installed extension APKs into the runtime. */
    suspend fun reloadInstalled()

    /**
     * Call a source method through the loaded extension APK.
     * Supported actions: popular, latest, search, details, chapters, pages, streamUrl.
     */
    suspend fun querySource(
        sourceId: String,
        action: String,
        arg1: String = "",
        arg2: String = "",
    ): Result<String>
}
