package dev.teamoroll.android.feature.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.Coil
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.teamoroll.android.core.common.Formatters
import dev.teamoroll.android.core.common.IoDispatcher
import dev.teamoroll.android.core.model.StorageLocation
import dev.teamoroll.android.core.model.ThemeMode
import dev.teamoroll.android.core.model.UserSettings
import dev.teamoroll.android.domain.catalog.CatalogRepository
import dev.teamoroll.android.domain.catalog.ProviderInfo
import dev.teamoroll.android.domain.storage.SettingsRepository
import dev.teamoroll.android.domain.storage.StorageDirectoryRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

data class SettingsUiState(
    val settings: UserSettings = UserSettings(),
    val location: StorageLocation = StorageLocation(),
    val freeSpaceBytes: Long = 0L,
    val providers: List<ProviderInfo> = emptyList(),
    val enabledProviderIds: Set<String> = emptySet(),
    val cacheMessage: String? = null,
    val message: String? = null,
)

private data class SettingsExtras(
    val freeSpaceBytes: Long = 0L,
    val cacheMessage: String? = null,
    val message: String? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val storageDirectoryRepository: StorageDirectoryRepository,
    private val catalogRepository: CatalogRepository,
    @ApplicationContext private val appContext: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {

    private val extras = MutableStateFlow(SettingsExtras())
    private val providers: List<ProviderInfo> = catalogRepository.providers()

    val state: StateFlow<SettingsUiState> = combine(
        settingsRepository.settings,
        storageDirectoryRepository.location,
        extras,
    ) { settings, location, extra ->
        SettingsUiState(
            settings = settings,
            location = location,
            freeSpaceBytes = extra.freeSpaceBytes,
            providers = providers.map { provider ->
                provider.copy(enabled = if (provider.available) provider.id in settings.enabledMetadataProviders else false)
            },
            enabledProviderIds = settings.enabledMetadataProviders,
            cacheMessage = extra.cacheMessage,
            message = extra.message,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState(providers = providers))

    init {
        refreshFreeSpace()
    }

    fun setThemeMode(mode: ThemeMode) = launchSetting { settingsRepository.setThemeMode(mode) }
    fun setDataSaverEnabled(enabled: Boolean) = launchSetting { settingsRepository.setDataSaverEnabled(enabled) }
    fun setDataSaverMaxHeight(height: Int) = launchSetting { settingsRepository.setDataSaverMaxHeight(height) }
    fun setWifiOnlyDownloads(enabled: Boolean) = launchSetting { settingsRepository.setWifiOnlyDownloads(enabled) }
    fun setAutoplayNext(enabled: Boolean) = launchSetting { settingsRepository.setAutoplayNext(enabled) }
    fun setPreferredAudioLanguage(language: String?) = launchSetting { settingsRepository.setPreferredAudioLanguage(language) }
    fun setPreferredSubtitleLanguage(language: String?) = launchSetting { settingsRepository.setPreferredSubtitleLanguage(language) }
    fun setConnectionsPerDownload(count: Int) = launchSetting { settingsRepository.setConnectionsPerDownload(count) }
    fun setSimultaneousDownloads(count: Int) = launchSetting { settingsRepository.setSimultaneousDownloads(count) }
    fun setProviderEnabled(providerId: String, enabled: Boolean) =
        launchSetting { settingsRepository.setMetadataProviderEnabled(providerId, enabled) }

    fun chooseDirectory(uri: String) {
        viewModelScope.launch {
            storageDirectoryRepository.setDirectory(uri)
                .onSuccess { location ->
                    extras.update {
                        it.copy(
                            message = "Download folder ready: ${location.label ?: "selected folder"} / ${location.rootFolderName}. " +
                                "Existing downloads were not moved or deleted.",
                        )
                    }
                }
                .onFailure { error ->
                    extras.update { it.copy(message = error.message ?: "That folder could not be used. Choose another folder.") }
                }
            refreshFreeSpace()
        }
    }

    fun clearDirectory() {
        viewModelScope.launch {
            storageDirectoryRepository.clear()
                .onSuccess {
                    extras.update { it.copy(message = "Download folder selection cleared. Existing downloaded files stay where they are.") }
                }
                .onFailure { error ->
                    extras.update { it.copy(message = error.message ?: "Could not clear the download folder.") }
                }
        }
    }

    fun clearTemporaryFiles() {
        viewModelScope.launch {
            val freed = withContext(io) {
                var freedBytes = 0L
                runCatching {
                    val loader = Coil.imageLoader(appContext)
                    loader.memoryCache?.clear()
                    loader.diskCache?.clear()
                }
                val cacheDir = appContext.cacheDir
                cacheDir.listFiles().orEmpty().forEach { file ->
                    // Keep partial export files so active downloads are not broken.
                    if (file.name != "export_tmp") {
                        freedBytes += sizeOf(file)
                        file.deleteRecursively()
                    }
                }
                freedBytes
            }
            refreshFreeSpace()
            extras.update {
                it.copy(cacheMessage = "Temporary files cleared (${Formatters.bytes(freed)}). Downloads and library data were not touched.")
            }
        }
    }

    fun dismissMessage() {
        extras.update { it.copy(message = null, cacheMessage = null) }
    }

    private fun launchSetting(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private fun refreshFreeSpace() {
        viewModelScope.launch {
            val free = storageDirectoryRepository.freeSpaceBytes()
            extras.update { it.copy(freeSpaceBytes = free) }
        }
    }

    private fun sizeOf(file: File): Long =
        if (file.isDirectory) file.listFiles().orEmpty().sumOf { sizeOf(it) } else file.length()
}
