package dev.teamoroll.android.data.extension

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.teamoroll.android.core.diagnostics.DiagnosticCategory
import dev.teamoroll.android.core.diagnostics.Diagnostics
import dev.teamoroll.android.domain.extension.ExtensionDataStore
import dev.teamoroll.android.domain.extension.ExtensionPackage
import dev.teamoroll.android.domain.extension.ExtensionRepository
import dev.teamoroll.android.domain.extension.ExtensionStoreEntry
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
        val STORE_ENTRIES = stringPreferencesKey("ext_store_entries")
        val REPOSITORIES_BACKUP = stringPreferencesKey("ext_repositories_corrupt_backup")
        val INSTALLED_PACKAGES_BACKUP = stringPreferencesKey("ext_installed_packages_corrupt_backup")
        val SOURCE_ENTRIES_BACKUP = stringPreferencesKey("ext_source_entries_corrupt_backup")
    }

    private val codec = ExtensionDataCodec()
    private val writeMutex = Mutex()

    // Read preferences with error handling; on failure emit empty and log diagnostics
    private val rawData: Flow<Preferences>
        get() = dataStore.data.catch { error ->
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

    override val storeEntries: Flow<List<ExtensionStoreEntry>>
        get() = rawData.map { prefs -> decode("store entries", prefs[Keys.STORE_ENTRIES]) { codec.decodeStoreEntriesStored(it) } }

    override suspend fun saveStoreEntries(entries: List<ExtensionStoreEntry>) {
        writeMutex.withLock {
            dataStore.edit { prefs ->
                prefs[Keys.STORE_ENTRIES] = codec.encodeStoreEntries(entries)
            }
        }
    }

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

    /**
     * Fetch repositories from a remote repo URL. Gunzips first, then sniffs the
     * format. When the repo.json object names `indexV2`, that URL is fetched.
     */
    override suspend fun fetchRepositoriesFromUrl(repoUrl: String): Result<List<ExtensionRepository>> {
        return runCatching {
            val raw = fetchBytesFromUrl(repoUrl)
                ?: error("Could not fetch extension repository data.")
            var repositories = codec.decodeRepositoriesFromBytes(raw)
            val indexV2 = findIndexV2Url(raw)
            if (repositories.isEmpty() && indexV2 != null) {
                val rawV2 = fetchBytesFromUrl(indexV2)
                    ?: error("Could not fetch extension indexV2 data.")
                repositories = codec.decodeRepositoriesFromBytes(rawV2)
            }
            if (repositories.isEmpty()) {
                Diagnostics.error(
                    category = DiagnosticCategory.STORAGE,
                    component = "ExtensionDataStoreImpl",
                    code = "EXTENSION_INDEX_EMPTY",
                    message = "Extension repository returned no usable entries for $repoUrl",
                )
            }
            // Replace old repositories in one transaction (delete-then-insert).
            saveRepositories(repositories)
            repositories
        }
    }

    /** Extract `indexV2` from a repo.json object, if present. */
    private fun findIndexV2Url(raw: ByteArray): String? {
        val text = runCatching { String(raw, Charsets.UTF_8) }.getOrNull() ?: return null
        if (!text.trimStart().startsWith("{")) return null
        return runCatching {
            val obj = com.google.gson.JsonParser.parseString(text).asJsonObject
            obj.get("indexV2")?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    /** Upsert a package into the installed packages list. */
    override suspend fun upsertPackage(pkg: ExtensionPackage) {
        writeMutex.withLock {
            dataStore.edit { prefs ->
                // Decode existing packages from current preferences
                val existingList: List<ExtensionPackage> = decode(
                    "installed packages",
                    prefs[Keys.INSTALLED_PACKAGES],
                ) { codec.decodePackages(it) }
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
                ) { codec.decodePackages(it) }
                // Remove package
                val filtered = existingList.filter { it.packageName != packageName }
                prefs[Keys.INSTALLED_PACKAGES] = codec.encodePackages(filtered)
            }
        }
    }

    override suspend fun fetchBytes(url: String): ByteArray? = fetchBytesFromUrl(url)

    /** Fetch raw bytes from a URL. Gzip detection happens on the bytes. */
    private suspend fun fetchBytesFromUrl(url: String): ByteArray? {
        return try {
            java.net.URL(url).openStream().use { stream -> stream.readBytes() }
        } catch (e: Exception) {
            Diagnostics.error(
                category = DiagnosticCategory.STORAGE,
                component = "ExtensionDataStoreImpl",
                code = "EXTENSION_FETCH_FAILED",
                message = "Failed to fetch extension data from $url",
                throwable = e,
            )
            null
        }
    }
}