package dev.teamoroll.android.data.extension

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dev.teamoroll.android.domain.extension.ExtensionDataStore
import dev.teamoroll.android.domain.extension.ExtensionPackage
import dev.teamoroll.android.domain.extension.ExtensionRepository
import dev.teamoroll.android.domain.extension.SourceEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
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
    }

    private val gson = Gson()

    override val repositories: Flow<List<ExtensionRepository>> = dataStore.data
        .catch { emptyPreferences() }
        .map { prefs -> readList<ExtensionRepository>(prefs[Keys.REPOSITORIES]) }

    override val installedPackages: Flow<List<ExtensionPackage>> = dataStore.data
        .catch { emptyPreferences() }
        .map { prefs -> readList<ExtensionPackage>(prefs[Keys.INSTALLED_PACKAGES]) }

    override val sourceEntries: Flow<List<SourceEntry>> = dataStore.data
        .catch { emptyPreferences() }
        .map { prefs -> readList<SourceEntry>(prefs[Keys.SOURCE_ENTRIES]) }

    override suspend fun saveRepositories(repositories: List<ExtensionRepository>) {
        dataStore.edit { prefs -> prefs[Keys.REPOSITORIES] = gson.toJson(repositories) }
    }

    override suspend fun saveInstalledPackages(packages: List<ExtensionPackage>) {
        dataStore.edit { prefs -> prefs[Keys.INSTALLED_PACKAGES] = gson.toJson(packages) }
    }

    override suspend fun saveSourceEntries(entries: List<SourceEntry>) {
        dataStore.edit { prefs -> prefs[Keys.SOURCE_ENTRIES] = gson.toJson(entries) }
    }

    private fun <T> readList(json: String?): List<T> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            @Suppress("UNCHECKED_CAST")
            val type = object : TypeToken<List<T>>() {}.type
            gson.fromJson(json, type) as? List<T> ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }
}
