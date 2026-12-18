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
import dev.teamoroll.android.domain.extension.ContentCategory
import dev.teamoroll.android.domain.extension.ExtensionCatalogRepository
import dev.teamoroll.android.domain.extension.ExtensionPackage
import dev.teamoroll.android.domain.extension.ExtensionRepository
import dev.teamoroll.android.domain.extension.InstallPlanner
import dev.teamoroll.android.domain.extension.SourceCategoryResolver
import dev.teamoroll.android.domain.extension.SourceEntry
import dev.teamoroll.android.domain.playback.AuthorizedPlaybackProviderRegistry
import dev.teamoroll.android.domain.playback.ExperimentalPlaybackCatalog
import dev.teamoroll.android.domain.storage.CacheCategory
import dev.teamoroll.android.domain.storage.CacheCategoryUsage
import dev.teamoroll.android.domain.storage.CacheRepository
import dev.teamoroll.android.domain.storage.CacheRules
import dev.teamoroll.android.domain.storage.SettingsRepository
import dev.teamoroll.android.domain.storage.StorageDirectoryRepository
import kotlinx.coroutines.flow.Flow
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

data class ExtensionSourceUi(
    val id: String,
    val name: String,
    val packageName: String,
    val repositoryId: String?,
    val installed: Boolean,
    val packageAvailable: Boolean,
    val installing: Boolean,
)

data class ExtensionStoreUi(
    val pkg: String,
    val name: String,
    val version: String,
    val category: String,
    val badgeLabel: String,
    val installed: Boolean,
    val installing: Boolean,
    val untrusted: Boolean,
)

data class InstalledExtensionUi(
    val packageName: String,
    val versionName: String,
    val status: String,
    val sourceCount: Int,
)

data class ExtensionCategoryUi(
    val category: ContentCategory,
    val label: String,
    val sources: List<ExtensionSourceUi>,
    val uniquePackageCount: Int,
    val packageNamesToInstall: List<String>,
    val rejectedCount: Int,
) {
    val installedCount: Int get() = sources.count { it.installed }
    val toInstallCount: Int get() = packageNamesToInstall.size
}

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
    val extensionCategories: List<ExtensionCategoryUi> = emptyList(),
    val storeEntries: List<ExtensionStoreUi> = emptyList(),
    val installedExtensions: List<InstalledExtensionUi> = emptyList(),
    val installingExtensionPackages: Set<String> = emptySet(),
    val extensionError: String? = null,
    /** The extension runtime is connected: APKs load through the class loader. */
    val extensionLoaderConnected: Boolean = true,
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
    val installingExtensionPackages: Set<String> = emptySet(),
    val extensionError: String? = null,
)

private data class ExtensionDataState(
    val repositories: List<ExtensionRepository> = emptyList(),
    val packages: List<ExtensionPackage> = emptyList(),
    val sourceEntries: List<SourceEntry> = emptyList(),
    val storeEntries: List<dev.teamoroll.android.domain.extension.ExtensionStoreEntry> = emptyList(),
)

private data class BaseSettingsState(
    val settings: UserSettings,
    val location: StorageLocation,
    val extras: SettingsExtras,
    val providerHealth: Map<String, String>,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val storageDirectoryRepository: StorageDirectoryRepository,
    private val catalogRepository: CatalogRepository,
    private val cacheRepository: CacheRepository,
    private val playbackRegistry: AuthorizedPlaybackProviderRegistry,
    private val extensionCatalogRepository: ExtensionCatalogRepository,
) : ViewModel() {

    private val installPlanner = InstallPlanner()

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

    private val extensionData: Flow<ExtensionDataState> = combine(
        extensionCatalogRepository.repositories,
        extensionCatalogRepository.installedPackages,
        extensionCatalogRepository.sourceEntries,
        extensionCatalogRepository.storeEntries,
    ) { repositories, packages, sources, store ->
        ExtensionDataState(repositories = repositories, packages = packages, sourceEntries = sources, storeEntries = store)
    }

    private val baseState: Flow<BaseSettingsState> = combine(
        settingsRepository.settings,
        storageDirectoryRepository.location,
        extras,
        catalogRepository.observeProviderHealth(),
    ) { settings, location, extra, health ->
        BaseSettingsState(settings = settings, location = location, extras = extra, providerHealth = health)
    }

    val state: StateFlow<SettingsUiState> = combine(
        baseState,
        combine(cacheUsage, playbackHealth) { usage, health -> usage to health },
        extensionData,
    ) { base, usageAndPlaybackHealth, extensionState ->
        val (usage, playbackErrors) = usageAndPlaybackHealth
        val settings = base.settings
        val extra = base.extras
        val enabledExperimental = settings.enabledExperimentalPlaybackProviders
        SettingsUiState(
            settings = settings,
            location = base.location,
            freeSpaceBytes = extra.freeSpaceBytes,
            providers = providers.map { provider ->
                provider.copy(enabled = if (provider.available) provider.id in settings.enabledMetadataProviders else false)
            },
            enabledProviderIds = settings.enabledMetadataProviders,
            providerHealth = base.providerHealth,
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
            extensionCategories = buildExtensionCategories(extensionState, extra.installingExtensionPackages),
            storeEntries = buildStoreEntries(extensionState, extra.installingExtensionPackages),
            installedExtensions = extensionState.packages.map { pkg ->
                InstalledExtensionUi(
                    packageName = pkg.packageName,
                    versionName = pkg.versionName,
                    status = pkg.status.name,
                    sourceCount = extensionState.sourceEntries.count { it.extensionPackageId == pkg.packageName },
                )
            },
            installingExtensionPackages = extra.installingExtensionPackages,
            extensionError = extra.extensionError,
            extensionLoaderConnected = true,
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

    /**
     * Installs one or more already discovered extension packages. Shared packages
     * are installed only once. A failure releases the busy state so the user can retry.
     */
    fun installExtensionPackages(packageNames: List<String>) {
        val requested = packageNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (requested.isEmpty()) return
        val busy = extras.value.installingExtensionPackages
        val targets = requested.filter { it !in busy }
        if (targets.isEmpty()) return
        extras.update {
            it.copy(
                installingExtensionPackages = it.installingExtensionPackages + targets,
                extensionError = null,
                message = null,
            )
        }
        viewModelScope.launch {
            var failedPackage: String? = null
            var failureMessage: String? = null
            for (packageName in targets) {
                val result = extensionCatalogRepository.installPackage(packageName)
                if (result.isFailure) {
                    failedPackage = packageName
                    failureMessage = result.exceptionOrNull()?.message ?: "Unknown error."
                    break
                }
            }
            extras.update { state ->
                state.copy(
                    installingExtensionPackages = state.installingExtensionPackages - targets.toSet(),
                    extensionError = failedPackage?.let { pkg ->
                        "Could not install $pkg: ${failureMessage ?: "unknown error"}"
                    },
                    message = if (failedPackage == null) {
                        "Extension installed. Its sources are now available in their categories."
                    } else {
                        state.message
                    },
                )
            }
        }
    }

    fun installExtensionFromBytes(bytes: ByteArray, fileName: String) {
        if (extras.value.installingExtensionPackages.isNotEmpty()) return
        extras.update { it.copy(installingExtensionPackages = it.installingExtensionPackages + fileName, extensionError = null) }
        viewModelScope.launch {
            val result = extensionCatalogRepository.installFromApk(bytes, fileName)
            extras.update { state ->
                state.copy(
                    installingExtensionPackages = state.installingExtensionPackages - fileName,
                    extensionError = result.exceptionOrNull()?.let { "Could not install from file: ${it.message ?: "invalid APK"}" },
                    message = result.getOrNull()?.let { pkg -> "Installed $pkg from file." } ?: state.message,
                )
            }
        }
    }

    fun uninstallExtension(packageName: String) {
        viewModelScope.launch {
            val result = extensionCatalogRepository.uninstallPackage(packageName)
            extras.update { state ->
                state.copy(
                    extensionError = result.exceptionOrNull()?.let { "Could not uninstall $packageName: ${it.message}" },
                    message = if (result.isSuccess) "Uninstalled $packageName." else state.message,
                )
            }
        }
    }

    fun refreshExtensionStore() {
        viewModelScope.launch {
            val result = extensionCatalogRepository.refreshStore(STORE_REPO_URL)
            extras.update { state ->
                state.copy(
                    extensionError = result.exceptionOrNull()?.let { "Could not refresh store: ${it.message}" },
                    message = result.getOrNull()?.let { "Store refreshed: $it package(s)." } ?: state.message,
                )
            }
        }
    }

    fun clearExtensionError() {
        extras.update { it.copy(extensionError = null) }
    }

    private fun buildStoreEntries(
        data: ExtensionDataState,
        installing: Set<String>,
    ): List<ExtensionStoreUi> {
        val installed = data.packages.associateBy { it.packageName }
        return data.storeEntries.map { entry ->
            val pkg = installed[entry.pkg]
            ExtensionStoreUi(
                pkg = entry.pkg,
                name = entry.name,
                version = entry.version,
                category = entry.category,
                badgeLabel = entry.badgeLabel,
                installed = pkg != null,
                installing = entry.pkg in installing,
                untrusted = pkg?.status == dev.teamoroll.android.domain.extension.ExtensionStatus.UNTRUSTED,
            )
        }
    }

    private fun buildExtensionCategories(
        data: ExtensionDataState,
        installing: Set<String>,
    ): List<ExtensionCategoryUi> {
        val installedNames = data.packages.map { it.packageName }.toSet()
        val verifiedSignerHashes = data.repositories.flatMap { it.signingKeyHashes }.toSet()
        return ContentCategory.entries.map { category ->
            val preview = installPlanner.previewForCategory(
                category = category,
                packages = data.packages,
                sourceEntries = data.sourceEntries,
                installed = installedNames,
                trustedSignerHashes = verifiedSignerHashes,
            )
            val packagesByName = preview.uniquePackages.associateBy { it.packageName }
            val sources = data.sourceEntries
                .filter { entry ->
                    category in SourceCategoryResolver.categoriesOf(entry.id, entry.categories)
                }
                .map { entry ->
                    val pkg = packagesByName[entry.extensionPackageId]
                    ExtensionSourceUi(
                        id = entry.id,
                        name = entry.name,
                        packageName = entry.extensionPackageId,
                        repositoryId = pkg?.repositoryId,
                        installed = entry.extensionPackageId in installedNames,
                        packageAvailable = pkg != null,
                        installing = entry.extensionPackageId in installing,
                    )
                }
            ExtensionCategoryUi(
                category = category,
                label = categoryLabel(category),
                sources = sources,
                uniquePackageCount = preview.uniquePackageCount,
                packageNamesToInstall = preview.toInstall.map { it.packageName }.filter { it !in installing },
                rejectedCount = preview.rejectedPackages.size,
            )
        }
    }

    private fun categoryLabel(category: ContentCategory): String = category.label

    companion object {
        const val STORE_REPO_URL =
            "https://github.com/suryanshlabs/TeAmoRoll/releases/latest/download/repo.json"
    }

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
