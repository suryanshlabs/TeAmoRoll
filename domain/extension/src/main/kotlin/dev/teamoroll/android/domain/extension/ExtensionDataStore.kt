package dev.teamoroll.android.domain.extension

import kotlinx.coroutines.flow.Flow

/**
 * Persists extension repositories, installed extension packages and
 * registered source entries.
 */
interface ExtensionDataStore {

    val repositories: Flow<List<ExtensionRepository>>
    val installedPackages: Flow<List<ExtensionPackage>>
    val sourceEntries: Flow<List<SourceEntry>>

    suspend fun saveRepositories(repositories: List<ExtensionRepository>)
    suspend fun saveInstalledPackages(packages: List<ExtensionPackage>)
    suspend fun saveSourceEntries(entries: List<SourceEntry>)
}
