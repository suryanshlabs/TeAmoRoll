package dev.teamoroll.android.domain.extension

import kotlinx.coroutines.flow.Flow

/**
 * Persists extension repositories, installed extension packages, registered
 * source entries and the seeded extension store.
 */
interface ExtensionDataStore {

    val repositories: Flow<List<ExtensionRepository>>
    val installedPackages: Flow<List<ExtensionPackage>>
    val sourceEntries: Flow<List<SourceEntry>>
    val storeEntries: Flow<List<ExtensionStoreEntry>>

    suspend fun saveRepositories(repositories: List<ExtensionRepository>)
    suspend fun saveInstalledPackages(packages: List<ExtensionPackage>)
    suspend fun saveSourceEntries(entries: List<SourceEntry>)
    suspend fun saveStoreEntries(entries: List<ExtensionStoreEntry>)

    /** Fetch repositories from a remote repo URL. Supports V2 index format (index.pb / index.min.json). */
    suspend fun fetchRepositoriesFromUrl(repoUrl: String): Result<List<ExtensionRepository>>

    /** Upsert a package into the installed packages list. */
    suspend fun upsertPackage(pkg: ExtensionPackage)

    /** Remove a package from the installed packages list by package name. */
    suspend fun removePackage(packageName: String)

    /** Fetch raw bytes from a URL (no transformation; gzip detection is on the bytes). */
    suspend fun fetchBytes(url: String): ByteArray?
}
