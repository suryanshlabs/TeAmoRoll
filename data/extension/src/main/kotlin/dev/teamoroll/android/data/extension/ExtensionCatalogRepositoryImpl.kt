package dev.teamoroll.android.data.extension

import dev.teamoroll.android.core.diagnostics.DiagnosticCategory
import dev.teamoroll.android.core.diagnostics.Diagnostics
import dev.teamoroll.android.domain.extension.ExtensionCatalogRepository
import dev.teamoroll.android.domain.extension.ExtensionDataStore
import dev.teamoroll.android.domain.extension.ExtensionInstallProgress
import dev.teamoroll.android.domain.extension.ExtensionPackage
import dev.teamoroll.android.domain.extension.ExtensionRepository
import dev.teamoroll.android.domain.extension.ExtensionStoreEntry
import dev.teamoroll.android.domain.extension.SourceEntry
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ExtensionCatalogRepositoryImpl @Inject constructor(
    private val dataStore: ExtensionDataStore,
    private val runtime: ExtensionRuntime,
) : ExtensionCatalogRepository {

    override val repositories: Flow<List<ExtensionRepository>> = dataStore.repositories
    override val installedPackages: Flow<List<ExtensionPackage>> = dataStore.installedPackages
    override val sourceEntries: Flow<List<SourceEntry>> = dataStore.sourceEntries
    private val progress = MutableStateFlow(ExtensionInstallProgress())
    override val storeEntries: Flow<List<ExtensionStoreEntry>> = dataStore.storeEntries
    override val installProgress: Flow<ExtensionInstallProgress> = progress

    private val io: CoroutineDispatcher = Dispatchers.IO

    override suspend fun seedStore(bundledRepoJson: String): Unit = withContext(io) {
        runCatching {
            val parsed = ExtensionDataCodec().decodeStoreEntries(bundledRepoJson)
            if (parsed.repo != null) {
                val repos = dataStore.repositories.first()
                val existing = repos.firstOrNull { it.id == parsed.repo.id }
                if (existing == null) {
                    dataStore.saveRepositories(repos + parsed.repo)
                } else if (existing.signingKeyHashes.isEmpty() && parsed.repo.signingKeyHashes.isNotEmpty()) {
                    // The bundled seed carries build-time trust data. Never overwrite user settings.
                    dataStore.saveRepositories(
                        repos.map { if (it.id == parsed.repo.id) it.copy(signingKeyHashes = parsed.repo.signingKeyHashes) else it },
                    )
                }
            }
            if (parsed.entries.isNotEmpty()) {
                val current = dataStore.storeEntries.first().associateBy { it.pkg }.toMutableMap()
                parsed.entries.forEach { entry -> current[entry.pkg] = entry }
                dataStore.saveStoreEntries(current.values.toList())
            }
        }.onFailure { error ->
            Diagnostics.error(
                category = DiagnosticCategory.STORAGE,
                component = "ExtensionCatalogRepository",
                code = "STORE_SEED_FAILED",
                message = "Bundled repo.json could not be seeded.",
                throwable = error,
            )
        }
    }

    override suspend fun refreshStore(url: String): Result<Int> = withContext(io) {
        runCatching {
            val raw = dataStore.fetchBytes(url) ?: error("Could not fetch store index.")
            val parsed = ExtensionDataCodec().decodeStoreEntries(String(raw, Charsets.UTF_8))
            if (parsed.entries.isEmpty()) error("Store index has no extensionList entries.")
            val jittered = parsed.entries.map { entry ->
                entry.copy(repositoryId = parsed.repo?.id ?: entry.repositoryId)
            }
            dataStore.saveStoreEntries(jittered)
            if (parsed.repo != null) {
                val repos = dataStore.repositories.first()
                    .filter { it.id != parsed.repo.id } + parsed.repo.copy(lastUpdated = System.currentTimeMillis())
                dataStore.saveRepositories(repos)
            }
            jittered.size
        }
    }

    override suspend fun installPackage(packageName: String): Result<Unit> = withContext(io) {
        runCatching {
            val pkgName = packageName.trim()
            if (pkgName.isEmpty()) error("Package name is empty.")
            val entry = dataStore.storeEntries.first().firstOrNull { it.pkg == pkgName }
                ?: error("Extension is not in the store. Refresh the store first.")
            if (entry.apkUrl.isBlank()) error("Store entry has no APK URL.")
            val expectedSha = entry.sha256.trim().lowercase()
            if (expectedSha.isBlank()) {
                error("Store entry has no SHA-256 checksum. Refresh the store from the release repo.json first.")
            }
            progress.value = ExtensionInstallProgress(pkgName, 0L, entry.sizeBytes, "Downloading")
            val bytes = try {
                dataStore.fetchBytes(entry.apkUrl) ?: error("Could not download extension APK.")
            } catch (error: Throwable) {
                progress.value = ExtensionInstallProgress()
                throw error
            }
            progress.value = ExtensionInstallProgress(pkgName, bytes.size.toLong(), entry.sizeBytes, "Verifying")
            val actualSha = sha256(bytes)
            if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                logFailure(pkgName, "checksum mismatch: expected $expectedSha, got $actualSha")
                error("Extension APK checksum mismatch. The download was rejected.")
            }
            if (entry.sizeBytes > 0L && bytes.size.toLong() != entry.sizeBytes) {
                logFailure(pkgName, "size mismatch: expected ${entry.sizeBytes}, got ${bytes.size}")
                error("Extension APK size mismatch. The download was rejected.")
            }
            progress.value = ExtensionInstallProgress(pkgName, bytes.size.toLong(), entry.sizeBytes, "Installing")
            val file = runtime.installApk(pkgName, bytes)
            val trusted = dataStore.repositories.first().flatMap { it.signingKeyHashes }.toSet()
            val loaded = runtime.loadApk(file, trusted).getOrThrow()
            persistLoaded(listOf(loaded), keepExisting = true)
            if (loaded.packageInfo.status != dev.teamoroll.android.domain.extension.ExtensionStatus.INSTALLED) {
                error("Extension installed but not loaded: it is marked UNTRUSTED.")
            }
            Diagnostics.info(
                category = DiagnosticCategory.STORAGE,
                component = "ExtensionCatalogRepository",
                code = "EXTENSION_INSTALLED",
                message = "Installed $pkgName from store (sha256 verified).",
            )
            progress.value = ExtensionInstallProgress()
            Unit
        }.onFailure { error ->
            progress.value = ExtensionInstallProgress()
            Diagnostics.error(
                category = DiagnosticCategory.STORAGE,
                component = "ExtensionCatalogRepository",
                code = "EXTENSION_INSTALL_FAILED",
                message = "Store install failed for $packageName: ${error.message ?: "unknown error"}",
                throwable = error,
            )
        }
    }

    override suspend fun installFromApk(bytes: ByteArray, fileName: String): Result<String> = withContext(io) {
        runCatching {
            if (bytes.isEmpty()) error("The selected file is empty.")
            val temp = File(runtime.extensionDir(), "incoming.apk")
            runCatching { temp.setWritable(true) }
            temp.writeBytes(bytes)
            val info = runtime.readPackageInfo(temp) ?: run {
                runCatching { temp.delete() }
                error("The selected file is not a valid APK.")
            }
            val packageName = info.packageName.orEmpty()
            runCatching { temp.delete() }
            if (packageName.isBlank()) error("The selected APK has no package name.")
            // Same locked-folder helper as store install: old file deleted while writable,
            // new file written, then file and folder set read-only.
            val file = runtime.installApk(packageName, bytes)
            val trusted = dataStore.repositories.first().flatMap { it.signingKeyHashes }.toSet()
            val loaded = runtime.loadApk(file, trusted).getOrThrow()
            persistLoaded(listOf(loaded), keepExisting = true)
            if (loaded.packageInfo.status != dev.teamoroll.android.domain.extension.ExtensionStatus.INSTALLED) {
                error("APK loaded but marked UNTRUSTED: ${loaded.packageInfo.sourceClassNames.firstOrNull() ?: "missing entry point"}.")
            }
            loaded.packageInfo.packageName
        }.onFailure { error ->
            Diagnostics.error(
                category = DiagnosticCategory.STORAGE,
                component = "ExtensionCatalogRepository",
                code = "EXTENSION_FILE_INSTALL_FAILED",
                message = "Install from file failed: ${error.message ?: "unknown error"}",
                throwable = error,
            )
        }
    }

    override suspend fun uninstallPackage(packageName: String): Result<Unit> = withContext(io) {
        runCatching {
            val pkgName = packageName.trim()
            if (pkgName.isEmpty()) error("Package name is empty.")
            runtime.unload(pkgName)
            runtime.deleteApk(pkgName)
            val packages = dataStore.installedPackages.first().filter { it.packageName != pkgName }
            val entries = dataStore.sourceEntries.first().filter { it.extensionPackageId != pkgName }
            dataStore.saveInstalledPackages(packages)
            dataStore.saveSourceEntries(entries)
            Unit
        }
    }

    override suspend fun reloadInstalled(): Unit = withContext(io) {
        runtime.clear()
        val trusted = dataStore.repositories.first().flatMap { it.signingKeyHashes }.toSet()
        runtime.lockExtensionDir()
        val files = runtime.extensionDir().listFiles { file -> file.isFile && file.extension == "apk" }?.toList().orEmpty()
        val loaded = files.mapNotNull { file ->
            runtime.loadApk(file, trusted).getOrNull()
        }
        persistLoaded(loaded, keepExisting = false)
    }

    override suspend fun addRepository(name: String, url: String): Result<Unit> = withContext(io) {
        runCatching {
            val cleanUrl = url.trim()
            if (!cleanUrl.startsWith("https://")) error("Repository URL must start with https://")
            val repos = dataStore.repositories.first()
            if (repos.any { it.url.equals(cleanUrl, ignoreCase = true) }) error("That repository URL is already in the list.")
            val repo = ExtensionRepository(
                id = "custom-${UUID.randomUUID().toString().take(8)}",
                url = cleanUrl,
                signingKeyHashes = emptySet(),
                name = name.trim().ifBlank { cleanUrl.substringAfter("://").substringBefore('/') },
                lastUpdated = 0L,
            )
            dataStore.saveRepositories(repos + repo)
            Unit
        }
    }

    override suspend fun removeRepository(id: String): Result<Unit> = withContext(io) {
        runCatching {
            if (id == CORE_REPOSITORY_ID) error("The core repository cannot be removed.")
            val repos = dataStore.repositories.first()
            dataStore.saveRepositories(repos.filter { it.id != id })
            val entries = dataStore.storeEntries.first().filter { it.repositoryId != id }
            dataStore.saveStoreEntries(entries)
            Unit
        }
    }

    override suspend fun moveRepository(id: String, up: Boolean): Result<Unit> = withContext(io) {
        runCatching {
            val repos = dataStore.repositories.first().toMutableList()
            val index = repos.indexOfFirst { it.id == id }
            if (index < 0) error("Repository not found.")
            val target = if (up) index - 1 else index + 1
            if (target in repos.indices) {
                val item = repos.removeAt(index)
                repos.add(target, item)
                dataStore.saveRepositories(repos)
            }
            Unit
        }
    }

    override suspend fun updateRepository(id: String, name: String, url: String): Result<Unit> = withContext(io) {
        runCatching {
            val cleanUrl = url.trim()
            if (!cleanUrl.startsWith("https://")) error("Repository URL must start with https://")
            val repos = dataStore.repositories.first().map { repo ->
                if (repo.id == id) repo.copy(name = name.trim().ifBlank { repo.name }, url = cleanUrl) else repo
            }
            dataStore.saveRepositories(repos)
            Unit
        }
    }

    override suspend fun refreshRepository(id: String): Result<Int> = withContext(io) {
        runCatching {
            val repo = dataStore.repositories.first().firstOrNull { it.id == id }
                ?: error("Repository not found. Add it first.")
            val raw = dataStore.fetchBytes(repo.url) ?: error("Could not fetch repository index.")
            val parsed = ExtensionDataCodec().decodeStoreEntries(String(raw, Charsets.UTF_8))
            if (parsed.entries.isEmpty()) error("Repository index has no extensionList entries.")
            val entries = parsed.entries.map { it.copy(repositoryId = repo.id) }
            val kept = dataStore.storeEntries.first().filter { it.repositoryId != repo.id }
            dataStore.saveStoreEntries(kept + entries)
            val touched = repo.copy(
                signingKeyHashes = repo.signingKeyHashes.ifEmpty { parsed.repo?.signingKeyHashes.orEmpty() }
                    .ifEmpty { repo.signingKeyHashes },
                lastUpdated = System.currentTimeMillis(),
            )
            dataStore.saveRepositories(dataStore.repositories.first().map { if (it.id == id) touched else it })
            entries.size
        }
    }

    override suspend fun setRepositorySigningKeys(id: String, hashes: Set<String>): Result<Unit> = withContext(io) {
        runCatching {
            val clean = hashes.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
            val repos = dataStore.repositories.first().map { repo ->
                if (repo.id == id) repo.copy(signingKeyHashes = clean) else repo
            }
            dataStore.saveRepositories(repos)
            Unit
        }
    }

    override suspend fun importRepoJson(json: String, sourceName: String): Result<Int> = withContext(io) {
        runCatching {
            val parsed = ExtensionDataCodec().decodeStoreEntries(json)
            if (parsed.entries.isEmpty()) error("The file has no extensionList entries.")
            val repoId = parsed.repo?.id?.takeIf { it.isNotBlank() } ?: "custom-${UUID.randomUUID().toString().take(8)}"
            val existing = dataStore.repositories.first()
            val repo = parsed.repo?.copy(id = repoId, name = sourceName.trim().ifBlank { parsed.repo?.name.orEmpty() }, lastUpdated = System.currentTimeMillis())
                ?: ExtensionRepository(
                    id = repoId,
                    url = "file://$sourceName",
                    signingKeyHashes = emptySet(),
                    name = sourceName.trim().ifBlank { "Custom repository" },
                    lastUpdated = System.currentTimeMillis(),
                )
            dataStore.saveRepositories(existing.filter { it.id != repoId } + repo)
            val entries = parsed.entries.map { it.copy(repositoryId = repoId) }
            val kept = dataStore.storeEntries.first().filter { it.repositoryId != repoId }
            dataStore.saveStoreEntries(kept + entries)
            entries.size
        }
    }

    private suspend fun persistLoaded(loaded: List<LoadedExtension>, keepExisting: Boolean) {
        val existingPackages = if (keepExisting) dataStore.installedPackages.first() else emptyList()
        val existingSources = if (keepExisting) dataStore.sourceEntries.first() else emptyList()
        val newNames = loaded.map { it.packageInfo.packageName }.toSet()
        val packagesByName = existingPackages.associateBy { it.packageName }.toMutableMap()
        loaded.forEach { ext ->
            val current = packagesByName[ext.packageInfo.packageName]
            if (current == null || ext.packageInfo.versionCode >= current.versionCode) {
                packagesByName[ext.packageInfo.packageName] = ext.packageInfo
            }
        }
        val allPackages = packagesByName.values.filter { keepExisting || it.packageName in newNames }
        val allSources = existingSources.filter { it.extensionPackageId !in newNames } +
            loaded.flatMap { ext -> ext.sources.map { it.entry } }
        dataStore.saveInstalledPackages(allPackages)
        dataStore.saveSourceEntries(allSources)
    }

    override suspend fun querySource(
        sourceId: String,
        action: String,
        arg1: String,
        arg2: String,
    ): Result<String> = withContext(io) {
        runtime.query(sourceId, action, arg1, arg2)
    }

    private fun logFailure(packageName: String, reason: String) {
        Diagnostics.error(
            category = DiagnosticCategory.STORAGE,
            component = "ExtensionCatalogRepository",
            code = "EXTENSION_VERIFY_FAILED",
            message = "Rejected $packageName: $reason",
        )
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    companion object {
        const val CORE_REPOSITORY_ID = "teamoroll-core"
    }
}
