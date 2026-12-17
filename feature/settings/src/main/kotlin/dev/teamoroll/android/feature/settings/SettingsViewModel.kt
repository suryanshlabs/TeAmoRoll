package dev.teamoroll.android.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.teamoroll.android.core.common.Formatters
import dev.teamoroll.android.core.model.SeekInterval
import dev.teamoroll.android.core.model.StorageLocation
import dev.teamoroll.android.core.model.ThemeMode
import dev.teamoroll.android.core.model.UserSettings
import dev.teamoroll.android.domain.catalog.CatalogRepository
import dev.teamoroll.android.domain.catalog.ProviderInfo
import dev.teamoroll.android.domain.playback.AuthorizedPlaybackProviderRegistry
import dev.teamoroll.android.domain.playback.ExperimentalPlaybackCatalog
import dev.teamoroll.android.domain.storage.CacheCategory
import dev.teamoroll.android.domain.storage.CacheCategoryUsage
import dev.teamoroll.android.domain.storage.CacheRepository
import dev.teamoroll.android.domain.storage.CacheRules
import dev.teamoroll.android.domain.storage.SettingsRepository
import dev.teamoroll.android.domain.storage.StorageDirectoryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One Playback Sources row in Settings > Manage Sources (authorised providers only). */
data class PlaybackSourceUi(
    val id: String,
    val name: String,
    val integrationMethod: String,
    val playbackMethods: List<String>,
    val regionRestrictions: String,
    val offlineDownloadAllowed: Boolean,
    val audioSubtitleSupport: String,
    val developerDocumentation: String,
    val officialWebsite: String,
)

data class ExperimentalTestSourceUi(
    val id: String,
    val name: String,
    val description: String,
    val title: String,
    val url: String,
    val mimeType: String,
    val formatLabel: String,
    val enabled: Boolean,
)

data class SettingsUiState(
    val settings: UserSettings = UserSettings(),
    val location: StorageLocation = StorageLocation(),
    val freeSpaceBytes: Long = 0L,
    /** All known metadata rows, including retired information-only rows. */
    val providers: List<ProviderInfo> = emptyList(),
    val enabledProviderIds: Set<String> = emptySet(),
    val providerHealth: Map<String, String> = emptyMap(),
    val playbackSources: List<PlaybackSourceUi> = emptyList(),
    val experimentalPlaybackProviders: List<PlaybackSourceUi> = emptyList(),
    val experimentalTestSources: List<ExperimentalTestSourceUi> = emptyList(),
    val playbackProviderErrors: Map<String, String> = emptyMap(),
    val cacheUsage: List<CacheCategoryUsage> = emptyList(),
    val cacheBusy: CacheCategory? = null,
    val cacheMessage: String? = null,
    val message: String? = null,
) {
    val catalogSources: List<ProviderInfo>
        get() = providers.filter { it.available }

    val informationSources: List<ProviderInfo>
        get() = providers.filter { !it.available }
}

private data class SettingsExtras(
    val freeSpaceBytes: Long = 0L,
    val cacheBusy: CacheCategory? = null,
    val cacheMessage: String? = null,
    val message: String? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val storageDirectoryRepository: StorageDirectoryRepository,
    private val catalogRepository: CatalogRepository,
    private val cacheRepository: CacheRepository,
    private val playbackRegistry: AuthorizedPlaybackProviderRegistry,
) : ViewModel() {

    private val playbackHealth = playbackRegistry.health

    private val extras = MutableStateFlow(SettingsExtras())
    private val cacheUsage = MutableStateFlow<List<CacheCategoryUsage>>(emptyList())
    private val providers: List<ProviderInfo> = catalogRepository.providers()
    private val playbackSources: List<PlaybackSourceUi> = playbackRegistry.providers()
        .filter { !it.isExperimental }
        .map { provider -> provider.toUi() }
    private val experimentalPlaybackProviders: List<PlaybackSourceUi> = playbackRegistry.providers()
        .filter { it.isExperimental }
        .map { provider -> provider.toUi() }
    private val testSources: List<ExperimentalTestSourceUi> = ExperimentalPlaybackCatalog.sources.map { source ->
        ExperimentalTestSourceUi(
            id = source.id,
            name = source.name,
            description = source.description,
            title = source.title,
            url = source.url,
            mimeType = source.mimeType,
            formatLabel = source.formatLabel,
            enabled = false,
        )
    }

    private fun dev.teamoroll.android.domain.playback.PlaybackProvider.toUi(): PlaybackSourceUi =
        PlaybackSourceUi(
            id = id,
            name = name,
            integrationMethod = integrationMethod,
            playbackMethods = playbackMethods,
            regionRestrictions = regionRestrictions,
            offlineDownloadAllowed = offlineDownloadAllowed,
            audioSubtitleSupport = audioSubtitleSupport,
            developerDocumentation = developerDocumentation,
            officialWebsite = officialWebsite,
        )

    val state: StateFlow<SettingsUiState> = combine(
        settingsRepository.settings,
        storageDirectoryRepository.location,
        extras,
        catalogRepository.observeProviderHealth(),
        combine(cacheUsage, playbackHealth) { usage, health -> usage to health },
    ) { settings, location, extra, health, usageAndPlaybackHealth ->
        val (usage, playbackErrors) = usageAndPlaybackHealth
        val enabledExperimental = settings.enabledExperimentalPlaybackProviders
        SettingsUiState(
            settings = settings,
            location = location,
            freeSpaceBytes = extra.freeSpaceBytes,
            providers = providers.map { provider ->
                provider.copy(enabled = if (provider.available) provider.id in settings.enabledMetadataProviders else false)
            },
            enabledProviderIds = settings.enabledMetadataProviders,
            providerHealth = health,
            playbackSources = playbackSources,
            experimentalPlaybackProviders = experimentalPlaybackProviders,
            experimentalTestSources = testSources.map { source ->
                source.copy(enabled = source.id in enabledExperimental)
            },
            playbackProviderErrors = playbackErrors,
            cacheUsage = CacheRules.normalizeUsage(usage),
            cacheBusy = extra.cacheBusy,
            cacheMessage = extra.cacheMessage,
            message = extra.message,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        SettingsUiState(
            providers = providers,
            playbackSources = playbackSources,
            experimentalPlaybackProviders = experimentalPlaybackProviders,
            experimentalTestSources = testSources,
        ),
    )

    init {
        refreshFreeSpace()
        refreshCacheUsage()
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
    fun setSeekInterval(interval: SeekInterval) = launchSetting { settingsRepository.setSeekInterval(interval) }
    fun setDoubleTapSeekEnabled(enabled: Boolean) = launchSetting { settingsRepository.setDoubleTapSeekEnabled(enabled) }
    fun setExperimentalPlaybackEnabled(providerId: String, enabled: Boolean) =
        launchSetting { settingsRepository.setExperimentalPlaybackProviderEnabled(providerId, enabled) }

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

    /** Clears one cache category after the UI confirmation dialog. */
    fun clearCache(category: CacheCategory) {
        if (extras.value.cacheBusy != null) return
        extras.update { it.copy(cacheBusy = category, cacheMessage = null) }
        viewModelScope.launch {
            cacheRepository.clear(category)
                .onSuccess { result ->
                    refreshCacheUsage()
                    refreshFreeSpace()
                    val freed = if (result.freedBytes > 0L) " (${Formatters.bytes(result.freedBytes)} freed)" else ""
                    extras.update {
                        it.copy(
                            cacheBusy = null,
                            cacheMessage = "${result.category.label} cleared$freed. ${result.category.keptNote}",
                        )
                    }
                }
                .onFailure { error ->
                    refreshCacheUsage()
                    extras.update {
                        it.copy(
                            cacheBusy = null,
                            cacheMessage = "Could not clear ${category.label.lowercase()}: ${error.message ?: "storage error"}. Try again.",
                        )
                    }
                }
        }
    }

    fun refreshCache() {
        refreshCacheUsage()
        refreshFreeSpace()
    }

    fun dismissMessage() {
        extras.update { it.copy(message = null, cacheMessage = null) }
    }

    private fun launchSetting(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private fun refreshFreeSpace() {
        viewModelScope.launch {
            val free = runCatching { storageDirectoryRepository.freeSpaceBytes() }.getOrDefault(0L)
            extras.update { it.copy(freeSpaceBytes = free) }
        }
    }

    private fun refreshCacheUsage() {
        viewModelScope.launch {
            cacheRepository.usage()
                .onSuccess { list -> cacheUsage.value = CacheRules.normalizeUsage(list) }
                .onFailure { error ->
                    extras.update {
                        it.copy(cacheMessage = "Could not measure cache usage: ${error.message ?: "storage error"}.")
                    }
                }
        }
    }
}
