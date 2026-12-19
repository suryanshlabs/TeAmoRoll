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
    val installProgress: Flow<ExtensionInstallProgress>

    /** Seed the store from a bundled `repo.json` document. Merge, never drop installed data. */
    suspend fun seedStore(bundledRepoJson: String)

    /** Pull a store index (repo.json) from a URL and replace the store list. */
    suspend fun refreshStore(url: String): Result<Int>

    /** Install one package from the store (downloads the APK, verifies SHA-256 and size, then loads it). */
    suspend fun installPackage(packageName: String): Result<Unit>

    /** Install a local extension APK selected by the user (SAF). */
    suspend fun installFromApk(bytes: ByteArray, fileName: String): Result<String>

    /** Remove an installed extension and its sources. */
    suspend fun uninstallPackage(packageName: String): Result<Unit>

    /** Reload all installed extension APKs into the runtime. */
    suspend fun reloadInstalled()

    /** Add a custom repository URL to the store list. */
    suspend fun addRepository(name: String, url: String): Result<Unit>

    /** Remove one repository and its stored entries. The bundled core repository cannot be removed. */
    suspend fun removeRepository(id: String): Result<Unit>

    /** Move one repository up or down in the list. */
    suspend fun moveRepository(id: String, up: Boolean): Result<Unit>

    /** Edit a repository name and URL. */
    suspend fun updateRepository(id: String, name: String, url: String): Result<Unit>

    /** Fetch and parse one repository index, updating its store entries and lastUpdated time. */
    suspend fun refreshRepository(id: String): Result<Int>

    /** Replace the trusted signing key hashes of one repository. */
    suspend fun setRepositorySigningKeys(id: String, hashes: Set<String>): Result<Unit>

    /** Import a user-picked repo.json document as a new custom repository. */
    suspend fun importRepoJson(json: String, sourceName: String): Result<Int>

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
