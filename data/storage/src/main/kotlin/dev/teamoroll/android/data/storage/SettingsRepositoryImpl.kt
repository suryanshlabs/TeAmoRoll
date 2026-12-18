package dev.teamoroll.android.data.storage

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import dev.teamoroll.android.core.diagnostics.DiagnosticCategory
import dev.teamoroll.android.core.diagnostics.Diagnostics
import dev.teamoroll.android.core.model.SeekInterval
import dev.teamoroll.android.core.model.ThemeMode
import dev.teamoroll.android.core.model.UserSettings
import dev.teamoroll.android.domain.storage.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    private object Keys {
        val DATA_SAVER_ENABLED = booleanPreferencesKey("data_saver_enabled")
        val DATA_SAVER_MAX_HEIGHT = intPreferencesKey("data_saver_max_height")
        val WIFI_ONLY_DOWNLOADS = booleanPreferencesKey("wifi_only_downloads")
        val AUTOPLAY_NEXT = booleanPreferencesKey("autoplay_next")
        val PREFERRED_AUDIO = stringPreferencesKey("preferred_audio_language")
        val PREFERRED_SUBTITLE = stringPreferencesKey("preferred_subtitle_language")
        val EXPORT_URI = stringPreferencesKey("export_directory_uri")
        val EXPORT_LABEL = stringPreferencesKey("export_directory_label")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val CONNECTIONS_PER_DOWNLOAD = intPreferencesKey("connections_per_download")
        val SIMULTANEOUS_DOWNLOADS = intPreferencesKey("simultaneous_downloads")
        val ENABLED_METADATA_PROVIDERS = stringSetPreferencesKey("enabled_metadata_providers")
        val SEEK_INTERVAL = stringPreferencesKey("seek_interval")
        val DOUBLE_TAP_SEEK_ENABLED = booleanPreferencesKey("double_tap_seek_enabled")
        val ENABLED_EXPERIMENTAL_PLAYBACK_PROVIDERS = stringSetPreferencesKey("enabled_experimental_playback_providers")
        val WEBSITE_BOOKMARKS = stringSetPreferencesKey("website_bookmarks")
        val USER_WEBSITES = stringSetPreferencesKey("user_websites")
    }

    override val settings: Flow<UserSettings> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                Diagnostics.error(
                    category = DiagnosticCategory.STORAGE,
                    component = "SettingsRepositoryImpl",
                    code = "DATASTORE_READ_FAILED",
                    message = "Could not read saved settings. Default settings are used.",
                    throwable = error,
                )
                emit(emptyPreferences())
            } else {
                Diagnostics.error(
                    category = DiagnosticCategory.STORAGE,
                    component = "SettingsRepositoryImpl",
                    code = "DATASTORE_ERROR",
                    message = "Settings could not be read.",
                    throwable = error,
                )
                throw error
            }
        }
        .map { prefs ->
            UserSettings(
                dataSaverEnabled = prefs[Keys.DATA_SAVER_ENABLED] ?: false,
                dataSaverMaxHeight = prefs[Keys.DATA_SAVER_MAX_HEIGHT] ?: 720,
                wifiOnlyDownloads = prefs[Keys.WIFI_ONLY_DOWNLOADS] ?: true,
                autoplayNext = prefs[Keys.AUTOPLAY_NEXT] ?: true,
                preferredAudioLanguage = prefs[Keys.PREFERRED_AUDIO],
                preferredSubtitleLanguage = prefs[Keys.PREFERRED_SUBTITLE],
                exportDirectoryUri = prefs[Keys.EXPORT_URI],
                exportDirectoryLabel = prefs[Keys.EXPORT_LABEL],
                themeMode = runCatching {
                    ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
                }.getOrDefault(ThemeMode.DARK),
                connectionsPerDownload = prefs[Keys.CONNECTIONS_PER_DOWNLOAD]
                    ?: UserSettings.DEFAULT_CONNECTIONS_PER_DOWNLOAD,
                simultaneousDownloads = prefs[Keys.SIMULTANEOUS_DOWNLOADS]
                    ?: UserSettings.DEFAULT_SIMULTANEOUS_DOWNLOADS,
                enabledMetadataProviders = prefs[Keys.ENABLED_METADATA_PROVIDERS]
                    ?: UserSettings.DEFAULT_METADATA_PROVIDERS,
                seekInterval = prefs[Keys.SEEK_INTERVAL]?.let { stored ->
                    runCatching { SeekInterval.valueOf(stored) }.getOrNull() ?: SeekInterval.TEN
                } ?: SeekInterval.TEN,
                doubleTapSeekEnabled = prefs[Keys.DOUBLE_TAP_SEEK_ENABLED] ?: true,
                enabledExperimentalPlaybackProviders = prefs[Keys.ENABLED_EXPERIMENTAL_PLAYBACK_PROVIDERS] ?: emptySet(),
                websiteBookmarks = prefs[Keys.WEBSITE_BOOKMARKS] ?: emptySet(),
                userWebsites = prefs[Keys.USER_WEBSITES]?.toList() ?: emptyList(),
            )
        }

    override suspend fun setDataSaverEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.DATA_SAVER_ENABLED] = enabled }
    }

    override suspend fun setDataSaverMaxHeight(height: Int) {
        dataStore.edit { it[Keys.DATA_SAVER_MAX_HEIGHT] = height.coerceIn(144, 2160) }
    }

    override suspend fun setWifiOnlyDownloads(enabled: Boolean) {
        dataStore.edit { it[Keys.WIFI_ONLY_DOWNLOADS] = enabled }
    }

    override suspend fun setAutoplayNext(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTOPLAY_NEXT] = enabled }
    }

    override suspend fun setPreferredAudioLanguage(language: String?) {
        dataStore.edit { prefs ->
            if (language.isNullOrBlank()) prefs.remove(Keys.PREFERRED_AUDIO) else prefs[Keys.PREFERRED_AUDIO] = language
        }
    }

    override suspend fun setPreferredSubtitleLanguage(language: String?) {
        dataStore.edit { prefs ->
            if (language.isNullOrBlank()) prefs.remove(Keys.PREFERRED_SUBTITLE) else prefs[Keys.PREFERRED_SUBTITLE] = language
        }
    }

    override suspend fun setExportDirectory(uri: String?, label: String?) {
        dataStore.edit { prefs ->
            if (uri.isNullOrBlank()) {
                prefs.remove(Keys.EXPORT_URI)
                prefs.remove(Keys.EXPORT_LABEL)
            } else {
                prefs[Keys.EXPORT_URI] = uri
                if (label.isNullOrBlank()) prefs.remove(Keys.EXPORT_LABEL) else prefs[Keys.EXPORT_LABEL] = label
            }
        }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    override suspend fun setConnectionsPerDownload(count: Int) {
        val safe = if (count in UserSettings.CONNECTION_OPTIONS) {
            count
        } else {
            UserSettings.DEFAULT_CONNECTIONS_PER_DOWNLOAD
        }
        dataStore.edit { it[Keys.CONNECTIONS_PER_DOWNLOAD] = safe }
    }

    override suspend fun setSimultaneousDownloads(count: Int) {
        val safe = if (count in UserSettings.SIMULTANEOUS_OPTIONS) {
            count
        } else {
            UserSettings.DEFAULT_SIMULTANEOUS_DOWNLOADS
        }
        dataStore.edit { it[Keys.SIMULTANEOUS_DOWNLOADS] = safe }
    }

    override suspend fun setMetadataProviderEnabled(providerId: String, enabled: Boolean) {
        val id = providerId.trim().lowercase()
        if (id.isEmpty()) return
        dataStore.edit { prefs ->
            val current = prefs[Keys.ENABLED_METADATA_PROVIDERS] ?: UserSettings.DEFAULT_METADATA_PROVIDERS
            val next = if (enabled) current + id else current - id
            prefs[Keys.ENABLED_METADATA_PROVIDERS] = next
        }
    }

    override suspend fun setSeekInterval(interval: SeekInterval) {
        dataStore.edit { it[Keys.SEEK_INTERVAL] = interval.name }
    }

    override suspend fun setDoubleTapSeekEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.DOUBLE_TAP_SEEK_ENABLED] = enabled }
    }

    override suspend fun setExperimentalPlaybackProviderEnabled(providerId: String, enabled: Boolean) {
        val id = providerId.trim().lowercase()
        if (id.isEmpty()) return
        dataStore.edit { prefs ->
            val current = prefs[Keys.ENABLED_EXPERIMENTAL_PLAYBACK_PROVIDERS] ?: emptySet()
            prefs[Keys.ENABLED_EXPERIMENTAL_PLAYBACK_PROVIDERS] = if (enabled) current + id else current - id
        }
    }

    override suspend fun setWebsiteBookmark(siteId: String, bookmarked: Boolean) {
        val id = siteId.trim()
        if (id.isEmpty()) return
        dataStore.edit { prefs ->
            val current = prefs[Keys.WEBSITE_BOOKMARKS] ?: emptySet()
            prefs[Keys.WEBSITE_BOOKMARKS] = if (bookmarked) current + id else current - id
        }
    }

    override suspend fun addUserWebsite(url: String) {
        val clean = url.trim()
        if (clean.isEmpty()) return
        dataStore.edit { prefs ->
            val current = prefs[Keys.USER_WEBSITES] ?: emptySet<String>()
            if (clean in current) return@edit
            prefs[Keys.USER_WEBSITES] = current + clean
        }
    }

    override suspend fun removeUserWebsite(url: String) {
        val clean = url.trim()
        if (clean.isEmpty()) return
        dataStore.edit { prefs ->
            val current = prefs[Keys.USER_WEBSITES] ?: emptySet<String>()
            if (clean !in current) return@edit
            prefs[Keys.USER_WEBSITES] = current - clean
        }
    }
}
