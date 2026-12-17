package dev.teamoroll.android.domain.extension

import kotlinx.coroutines.flow.Flow

/**
 * Domain entry point for the extension layer used by Manage Sources.
 * It exposes persisted repositories, installed packages and registered
 * sources. No fake sources are created here.
 */
interface ExtensionCatalogRepository {
    val repositories: Flow<List<ExtensionRepository>>
    val installedPackages: Flow<List<ExtensionPackage>>
    val sourceEntries: Flow<List<SourceEntry>>

    /**
     * Requests installation of one already discovered package. Returns failure
     * when no compatible extension loader/installer is connected.
     */
    suspend fun installPackage(packageName: String): Result<Unit>
}
