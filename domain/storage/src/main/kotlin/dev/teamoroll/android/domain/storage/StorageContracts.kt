package dev.teamoroll.android.domain.storage

import dev.teamoroll.android.core.model.StorageLocation
import dev.teamoroll.android.core.model.ThemeMode
import dev.teamoroll.android.core.model.SeekInterval
import dev.teamoroll.android.core.model.UserSettings
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val settings: Flow<UserSettings>
    suspend fun setDataSaverEnabled(enabled: Boolean)
    suspend fun setDataSaverMaxHeight(height: Int)
    suspend fun setWifiOnlyDownloads(enabled: Boolean)
    suspend fun setAutoplayNext(enabled: Boolean)
    suspend fun setPreferredAudioLanguage(language: String?)
    suspend fun setPreferredSubtitleLanguage(language: String?)
    suspend fun setExportDirectory(uri: String?, label: String?)
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setConnectionsPerDownload(count: Int)
    suspend fun setSimultaneousDownloads(count: Int)
    suspend fun setMetadataProviderEnabled(providerId: String, enabled: Boolean)
    suspend fun setSeekInterval(interval: SeekInterval)
    suspend fun setDoubleTapSeekEnabled(enabled: Boolean)
    suspend fun setExperimentalPlaybackProviderEnabled(providerId: String, enabled: Boolean)
    suspend fun setWebsiteBookmark(siteId: String, bookmarked: Boolean)
    suspend fun addUserWebsite(url: String)
    suspend fun removeUserWebsite(url: String)
}

interface StorageDirectoryRepository {
    val location: Flow<StorageLocation>
    suspend fun setDirectory(treeUri: String, label: String? = null): Result<StorageLocation>
    suspend fun restoreAccess(): Boolean
    suspend fun clear(): Result<Unit>
    suspend fun freeSpaceBytes(): Long
}
