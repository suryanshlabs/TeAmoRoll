package dev.teamoroll.android.data.extension

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.teamoroll.android.core.common.Formatters
import dev.teamoroll.android.core.diagnostics.DiagnosticCategory
import dev.teamoroll.android.core.diagnostics.Diagnostics
import dev.teamoroll.android.domain.extension.ExtensionDataStore
import dev.teamoroll.android.domain.extension.ExtensionPackage
import dev.teamoroll.android.domain.extension.ExtensionRepository
import dev.teamoroll.android.domain.extension.SourceEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ExtensionDataStoreImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : ExtensionDataStore {

    private object Keys {
        val REPOSITORIES = stringPreferencesKey("ext_repositories")
        val INSTALLED_PACKAGES = stringPreferencesKey("ext_installed_packages")
        val SOURCE_ENTRIES = stringPreferencesKey("ext_source_entries")
        val REPOSITORIES_BACKUP = stringPreferencesKey("ext_repositories_corrupt_backup")
        val INSTALLED_PACKAGES_BACKUP = stringPreferencesKey("ext_installed_packages_corrupt_backup")
        val SOURCE_ENTRIES_BACKUP = stringPreferencesKey("ext_source_entries_corrupt_backup")
    }

    private val codec = ExtensionDataCodec()
    private val writeMutex = Mutex()

    // Read preferences with error handling; on failure emit empty and log diagnostics
    private val rawData: Flow<Preferences>
        get = dataStore.data catch { error ->
            Diagnostics.error(
                category = DiagnosticCategory.STORAGE,
                component = "ExtensionDataStoreImpl",
                code = "DATASTORE_READ_FAILED",
                message = "Could not read extension DataStore. Empty lists are used.",
                throwable = error,
            )
            emit(emptyPreferences())
        }

    // Derived flows decode from rawData; each maps independently so one failure doesn't block others
    override val repositories: Flow<List<ExtensionRepository>>
        get() = rawData.map { prefs -> decode("repositories", prefs[Keys.REPOSITORIES]) { codec.decodeRepositories(it) } }

    override val installedPackages: Flow<List<ExtensionPackage>>
        get() = rawData.map { prefs -> decode("installed packages", prefs[Keys.INSTALLED_PACKAGES]) { codec.decodePackages(it) } }

    override val sourceEntries: Flow<List<SourceEntry>>
        get() = rawData.map { prefs -> decode("source entries", prefs[Keys.SOURCE_ENTRIES]) { codec.decodeSourceEntries(it) } }

    /** Decode a stored JSON string using the provided decoder; on corruption log and return empty list. */
    private fun <T> decode(label: String, json: String?, decoder: (String?) -> List<T>): List<T> {
        return try {
            decoder(json)
        } catch (e: ExtensionDataCorruptionException) {
            Diagnostics.error(
                category = DiagnosticCategory.STORAGE,
                component = "ExtensionDataStoreImpl",
                code = "DATA_CORRUPT",
                message = "Stored $label could not be read. A safe empty list is used; the raw value is kept on the next save.",
                throwable = e,
            )
            emptyList()
        }
    }

    /** Preserve the raw (potentially corrupt) value in backup before replacing it. */
    private fun <T> preserveCorrupt(
        prefs: MutablePreferences,
        sourceKey: Preferences.Key<String>,
        backupKey: Preferences.Key<String>,
        decoder: (String?) -> List<T>,
    ) {
        val raw = prefs[sourceKey] ?: return
        try {
            decoder(raw)
        } catch (_: ExtensionDataCorruptionException) {
            // Keep the unreadable raw value before replacing it so data is not silently lost.
            prefs[backupKey] = raw
        }
    }

    override suspend fun saveRepositories(repositories: List<ExtensionRepository>) {
        writeMutex.withLock {
            dataStore.edit { prefs ->
                preserveCorrupt(prefs, Keys.REPOSITORIES, Keys.REPOSITORIES_BACKUP) { codec.decodeRepositories(it) }
                prefs[Keys.REPOSITORIES] = codec.encodeRepositories(repositories)
            }
        }
    }

    override suspend fun saveInstalledPackages(packages: List<ExtensionPackage>) {
        writeMutex.withLock {
            dataStore.edit { prefs ->
                preserveCorrupt(prefs, Keys.INSTALLED_PACKAGES, Keys.INSTALLED_PACKAGES_BACKUP) { codec.decodePackages(it) }
                prefs[Keys.INSTALLED_PACKAGES] = codec.encodePackages(packages)
            }
        }
    }

    override suspend fun saveSourceEntries(entries: List<SourceEntry>) {
        writeMutex.withLock {
            dataStore.edit { prefs ->
                preserveCorrupt(prefs, Keys.SOURCE_ENTRIES, Keys.SOURCE_ENTRIES_BACKUP) { codec.decodeSourceEntries(it) }
                prefs[Keys.SOURCE_ENTRIES] = codec.encodeSourceEntries(entries)
            }
        }
    }

    /** Fetch repositories from a remote repo URL. Supports V2 index format (index.pb / index.min.json). */
    override suspend fun fetchRepositoriesFromUrl(repoUrl: String): Result<List<ExtensionRepository>> {
        return runCatching {
            val json = fetchJsonFromUrl(repoUrl)
            val repositories = codec.decodeRepositories(json)
            saveRepositories(repositories)
            repositories
        }
    }

    /** Upsert a package into the installed packages list. */
    override suspend fun upsertPackage(pkg: ExtensionPackage) {
        writeMutex.withLock {
            dataStore.edit { prefs ->
                // Decode existing packages from current preferences
                val existingList: List<ExtensionPackage> = decode(
                    "installed packages",
                    prefs[Keys.INSTALLED_PACKAGES],
                    { codec.decodePackages(it) } ?: emptyList()
                )
                // Remove existing package with same packageName
                val filtered = existingList.filter { it.packageName != pkg.packageName }
                // Add new package
                val all = filtered + listOf(pkg)
                prefs[Keys.INSTALLED_PACKAGES] = codec.encodePackages(all)
            }
        }
    }

    /** Remove a package from the installed packages list by package name. */
    override suspend fun removePackage(packageName: String) {
        writeMutex.withLock {
            dataStore.edit { prefs ->
                // Decode existing packages from current preferences
                val existingList: List<ExtensionPackage> = decode(
                    "installed packages",
                    prefs[Keys.INSTALLED_PACKAGES],
                    { codec.decodePackages(it) } ?: emptyList()
                )
                // Remove package
                val filtered = existingList.filter { it.packageName != packageName }
                prefs[Keys.INSTALLED_PACKAGES] = codec.encodePackages(filtered)
            }
        }
    }

    /** Fetch JSON content from a URL with gzip support. */
    private suspend fun fetchJsonFromUrl(url: String): String {
        return try {
            java.net.URL(url).openStream().bufferedReader().use { reader -> reader.readText() }
        } catch (e: Exception) {
            Diagnostics.error(
                category = DiagnosticCategory.STORAGE,
                component = "ExtensionDataStoreImpl",
                code = "EXTENSION_FETCH_FAILED",
                message = "Failed to fetch extension data from $url",
                throwable = e,
            )
            ""
        }
    }
}