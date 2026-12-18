package dev.teamoroll.android.data.extension

import dev.teamoroll.android.core.diagnostics.DiagnosticCategory
import dev.teamoroll.android.core.diagnostics.Diagnostics
import dev.teamoroll.android.domain.extension.ExtensionCatalogRepository
import dev.teamoroll.android.domain.extension.ExtensionDataStore
import dev.teamoroll.android.domain.extension.ExtensionPackage
import dev.teamoroll.android.domain.extension.ExtensionRepository
import dev.teamoroll.android.domain.extension.ExtensionStoreEntry
import dev.teamoroll.android.domain.extension.SourceEntry
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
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
    override val storeEntries: Flow<List<ExtensionStoreEntry>> = dataStore.storeEntries

    private val io: CoroutineDispatcher = Dispatchers.IO

    override suspend fun seedStore(bundledRepoJson: String): Unit = withContext(io) {
        runCatching {
            val parsed = ExtensionDataCodec().decodeStoreEntries(bundledRepoJson)
            if (parsed.repo != null) {
                val repos = dataStore.repositories.first()
                if (repos.none { it.id == parsed.repo.id }) {
                    dataStore.saveRepositories(repos + parsed.repo)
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
            dataStore.saveStoreEntries(parsed.entries)
            if (parsed.repo != null) {
                val repos = dataStore.repositories.first().filter { it.id != parsed.repo.id } + parsed.repo
                dataStore.saveRepositories(repos)
            }
            parsed.entries.size
        }
    }

    override suspend fun installPackage(packageName: String): Result<Unit> = withContext(io) {
        runCatching {
            val pkgName = packageName.trim()
            if (pkgName.isEmpty()) error("Package name is empty.")
            val entry = dataStore.storeEntries.first().firstOrNull { it.pkg == pkgName }
                ?: error("Extension is not in the store. Refresh the store first.")
            if (entry.apkUrl.isBlank()) error("Store entry has no APK URL.")
            val bytes = dataStore.fetchBytes(entry.apkUrl) ?: error("Could not download extension APK.")
            if (entry.sha256.isNotBlank()) {
                val actual = sha256(bytes)
                if (!actual.equals(entry.sha256.trim(), ignoreCase = true)) {
                    error("Extension APK checksum mismatch. The download was rejected.")
                }
            }
            val file = runtime.apkFile(pkgName)
            file.writeBytes(bytes)
            val trusted = dataStore.repositories.first().flatMap { it.signingKeyHashes }.toSet()
            val loaded = runtime.loadApk(file, trusted).getOrThrow()
            persistLoaded(listOf(loaded), keepExisting = true)
            if (loaded.packageInfo.status != dev.teamoroll.android.domain.extension.ExtensionStatus.INSTALLED) {
                error("Extension installed but not loaded: it is marked UNTRUSTED.")
            }
            Unit
        }
    }

    override suspend fun installFromApk(bytes: ByteArray, fileName: String): Result<String> = withContext(io) {
        runCatching {
            if (bytes.isEmpty()) error("The selected file is empty.")
            val temp = File(runtime.extensionDir(), "incoming.apk")
            temp.writeBytes(bytes)
            val info = runtime.readPackageInfo(temp) ?: error("The selected file is not a valid APK.")
            val packageName = info.packageName.orEmpty()
            if (packageName.isBlank()) error("The selected APK has no package name.")
            val file = runtime.apkFile(packageName)
            if (file.exists()) file.delete()
            if (!temp.renameTo(file)) {
                file.writeBytes(bytes)
                temp.delete()
            }
            val trusted = dataStore.repositories.first().flatMap { it.signingKeyHashes }.toSet()
            val loaded = runtime.loadApk(file, trusted).getOrThrow()
            persistLoaded(listOf(loaded), keepExisting = true)
            if (loaded.packageInfo.status != dev.teamoroll.android.domain.extension.ExtensionStatus.INSTALLED) {
                error("APK loaded but marked UNTRUSTED: ${loaded.packageInfo.sourceClassNames.firstOrNull() ?: "missing entry point"}.")
            }
            loaded.packageInfo.packageName
        }
    }

    override suspend fun uninstallPackage(packageName: String): Result<Unit> = withContext(io) {
        runCatching {
            val pkgName = packageName.trim()
            if (pkgName.isEmpty()) error("Package name is empty.")
            runtime.unload(pkgName)
            val file = runtime.apkFile(pkgName)
            if (file.exists()) file.delete()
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
        val files = runtime.extensionDir().listFiles { file -> file.isFile && file.extension == "apk" }?.toList().orEmpty()
        val loaded = files.mapNotNull { file ->
            // Dedupe by package: higher versionCode wins.
            runtime.loadApk(file, trusted).getOrNull()
        }
        persistLoaded(loaded, keepExisting = false)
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

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
