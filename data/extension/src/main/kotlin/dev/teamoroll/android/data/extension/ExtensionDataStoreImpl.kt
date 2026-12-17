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
import dev.teamoroll.android.domain.extension.SourceEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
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

    private val safeData: Flow<Preferences> = dataStore.data.catch { error ->
        if (error is IOException) {
            Diagnostics.error(
                category = DiagnosticCategory.STORAGE,
                component = "ExtensionDataStoreImpl",
                code = "EXTENSION_DATASTORE_READ_FAILED",
                message = "Could not read saved extension data. Empty lists are used.",
                throwable = error,
            )
            emit(emptyPreferences())
        } else {
            throw error
        }
    }

    override val repositories: Flow<List<ExtensionRepository>> = safeData.map { prefs ->
        decode("repositories", prefs[Keys.REPOSITORIES]) { codec.decodeRepositories(it) }
    }

    override val installedPackages: Flow<List<ExtensionPackage>> = safeData.map { prefs ->
        decode("installed packages", prefs[Keys.INSTALLED_PACKAGES]) { codec.decodePackages(it) }
    }

    override val sourceEntries: Flow<List<SourceEntry>> = safeData.map { prefs ->
        decode("source entries", prefs[Keys.SOURCE_ENTRIES]) { codec.decodeSourceEntries(it) }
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

    private fun <T> decode(label: String, json: String?, decoder: (String?) -> List<T>): List<T> {
        return try {
            decoder(json)
        } catch (e: ExtensionDataCorruptionException) {
            Diagnostics.error(
                category = DiagnosticCategory.STORAGE,
                component = "ExtensionDataStoreImpl",
                code = "EXTENSION_DATA_CORRUPT",
                message = "Stored $label could not be read. A safe empty list is used; the raw value is kept on the next save.",
                throwable = e,
            )
            emptyList()
        }
    }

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
}
