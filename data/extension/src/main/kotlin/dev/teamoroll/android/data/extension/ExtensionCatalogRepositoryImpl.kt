package dev.teamoroll.android.data.extension

import dev.teamoroll.android.domain.extension.ExtensionCatalogRepository
import dev.teamoroll.android.domain.extension.ExtensionDataStore
import dev.teamoroll.android.domain.extension.ExtensionPackage
import dev.teamoroll.android.domain.extension.ExtensionRepository
import dev.teamoroll.android.domain.extension.SourceEntry
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ExtensionCatalogRepositoryImpl @Inject constructor(
    private val dataStore: ExtensionDataStore,
) : ExtensionCatalogRepository {

    override val repositories: Flow<List<ExtensionRepository>> = dataStore.repositories
    override val installedPackages: Flow<List<ExtensionPackage>> = dataStore.installedPackages
    override val sourceEntries: Flow<List<SourceEntry>> = dataStore.sourceEntries

    override suspend fun installPackage(packageName: String): Result<Unit> {
        val safeName = packageName.trim()
        if (safeName.isEmpty()) {
            return Result.failure(IllegalArgumentException("Package name is empty."))
        }
        // No real Mihon extension loader/installer is connected in this build.
        // Report an honest failure instead of pretending an install happened.
        return Result.failure(
            IllegalStateException(
                "No compatible extension loader is connected. Installation is not available in this build.",
            ),
        )
    }
}
