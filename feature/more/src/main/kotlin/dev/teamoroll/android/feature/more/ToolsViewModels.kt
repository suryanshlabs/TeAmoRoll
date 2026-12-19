package dev.teamoroll.android.feature.more

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.teamoroll.android.core.network.PrivacyPrefs
import dev.teamoroll.android.domain.extension.ExtensionCatalogRepository
import dev.teamoroll.android.domain.extension.ExtensionInstallProgress
import dev.teamoroll.android.domain.extension.ExtensionRepository
import dev.teamoroll.android.domain.extension.ExtensionStoreEntry
import dev.teamoroll.android.domain.storage.SettingsRepository
import dev.teamoroll.android.domain.storage.StorageDirectoryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject

data class ModuleCardUi(
    val id: String,
    val title: String,
    val detail: String,
    val status: String,
    val enabled: Boolean,
)

data class SourceRepoUi(
    val id: String,
    val name: String,
    val url: String,
    val signingKeyHashes: List<String>,
    val lastUpdated: Long,
    val entryCount: Int,
    val installedCount: Int,
    val isCore: Boolean,
)

data class PrivacyUiState(
    val dohProvider: String = "cloudflare",
    val dohCustomUrl: String = "",
    val dohEndpoint: String = "",
    val adBlockEnabled: Boolean = true,
    val cosmeticEnabled: Boolean = true,
    val filterUrls: List<String> = emptyList(),
    val blockedHostCount: Int = 0,
    val cosmeticSelectorCount: Int = 0,
    val dnsStatus: String = "Not checked",
    val filterStatus: String = "",
    val busy: Boolean = false,
)

@HiltViewModel
class ToolsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val extensionCatalog: ExtensionCatalogRepository,
    private val settingsRepository: SettingsRepository,
    private val storageDirectoryRepository: StorageDirectoryRepository,
) : ViewModel() {

    private val modulePrefs = context.getSharedPreferences("teamoroll_modules", Context.MODE_PRIVATE)
    private val client = OkHttpClient()
    private val moduleState = MutableStateFlow(loadModuleToggles())
    private val repoMessage = MutableStateFlow<String?>(null)
    private val repoBusy = MutableStateFlow<String?>(null)
    private val privacyState = MutableStateFlow(loadPrivacy())
    private val progressState = extensionCatalog.installProgress
        .stateIn(viewModelScope, SharingStarted.Eagerly, ExtensionInstallProgress())

    private val extensionData = combine(
        extensionCatalog.repositories,
        extensionCatalog.storeEntries,
        extensionCatalog.installedPackages,
        extensionCatalog.sourceEntries,
    ) { repos, store, installed, sources -> Quad(repos, store, installed, sources) }

    val modules: StateFlow<List<ModuleCardUi>> = combine(
        moduleState,
        extensionData,
        settingsRepository.settings,
        progressState,
    ) { toggles, data, settings, progress ->
        val installedCount = data.third.size
        val sourceCount = data.fourth.size
        val metadataOn = listOf("tenrai", "kitsu").count { it in settings.enabledMetadataProviders }
        val busy = progress.phase.isNotEmpty()
        listOf(
            ModuleCardUi(
                id = "metadata",
                title = "Metadata providers",
                detail = "Tenrai and Kitsu catalogue metadata (Manage sources has per-source switches).",
                status = "$metadataOn of 2 enabled",
                enabled = metadataOn > 0,
            ),
            ModuleCardUi(
                id = "extension_runtime",
                title = "Extension runtime",
                detail = "Child-first APK class loader, Seeded store, $installedCount installed package(s), $sourceCount source(s).",
                status = if (busy) progress.phase + " " + progress.packageName else if (installedCount > 0) "Loaded" else "Ready (no extension installed)",
                enabled = toggles["extension_runtime"] ?: true,
            ),
            ModuleCardUi(
                id = "playback",
                title = "Playback engines",
                detail = "Media3 / ExoPlayer for HLS, DASH and local files; WebView EME stack for web playback.",
                status = "Media3 engine connected",
                enabled = toggles["playback"] ?: true,
            ),
            ModuleCardUi(
                id = "downloader",
                title = "Downloader",
                detail = "Explicit manual offline downloads with foreground service notifications.",
                status = "Foreground service available",
                enabled = toggles["downloader"] ?: true,
            ),
            ModuleCardUi(
                id = "tracker",
                title = "Tracker",
                detail = "AniList / MyAnimeList / Kitsu read-only scrobbling. No account data leaves the device unless you add one in a future build.",
                status = "No account connected",
                enabled = toggles["tracker"] ?: false,
            ),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val repositories: StateFlow<List<SourceRepoUi>> = combine(
        extensionData,
        repoBusy,
    ) { data, busy ->
        data.first.map { repo: ExtensionRepository ->
            val entries = data.second.filter { it.repositoryId == repo.id }
            SourceRepoUi(
                id = repo.id,
                name = repo.name.ifBlank { repo.id },
                url = repo.url,
                signingKeyHashes = repo.signingKeyHashes.toList(),
                lastUpdated = repo.lastUpdated,
                entryCount = entries.size,
                installedCount = entries.count { entry -> data.third.any { it.packageName == entry.pkg } },
                isCore = repo.id == "teamoroll-core",
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val storeEntries: StateFlow<List<ExtensionStoreEntry>> = extensionCatalog.storeEntries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sourceRepoMessage: StateFlow<String?> = repoMessage
    val installProgress: StateFlow<ExtensionInstallProgress> = progressState
    val privacy: StateFlow<PrivacyUiState> = privacyState

    init {
        PrivacyPrefs.init(context)
    }

    fun setModuleEnabled(id: String, enabled: Boolean) {
        if (id == "metadata") {
            viewModelScope.launch {
                settingsRepository.setMetadataProviderEnabled("tenrai", enabled)
                settingsRepository.setMetadataProviderEnabled("kitsu", enabled)
            }
            return
        }
        modulePrefs.edit().putBoolean(id, enabled).apply()
        moduleState.value = loadModuleToggles()
    }

    private fun loadModuleToggles(): Map<String, Boolean> = mapOf(
        "extension_runtime" to modulePrefs.getBoolean("extension_runtime", true),
        "playback" to modulePrefs.getBoolean("playback", true),
        "downloader" to modulePrefs.getBoolean("downloader", true),
        "tracker" to modulePrefs.getBoolean("tracker", false),
    )

    // ---- Source repositories ----

    fun addRepository(name: String, url: String) = repoAction("Add repository") {
        extensionCatalog.addRepository(name, url)
    }

    fun removeRepository(id: String) = repoAction("Remove repository") {
        extensionCatalog.removeRepository(id)
    }

    fun moveRepository(id: String, up: Boolean) = repoAction("Reorder") {
        extensionCatalog.moveRepository(id, up)
    }

    fun updateRepository(id: String, name: String, url: String) = repoAction("Update repository") {
        extensionCatalog.updateRepository(id, name, url)
    }

    fun refreshRepository(id: String) = repoAction("Refresh repository") {
        extensionCatalog.refreshRepository(id)
    }

    fun refreshAllRepositories() {
        viewModelScope.launch {
            repoBusy.value = "all"
            var total = 0
            var failures = 0
            repositories.value.forEach { repo ->
                val result = extensionCatalog.refreshRepository(repo.id)
                if (result.isSuccess) total += result.getOrDefault(0) else failures++
            }
            repoBusy.value = null
            repoMessage.value = "Refreshed ${repositories.value.size - failures} repository(ies): $total entry(ies)." +
                if (failures > 0) " $failures failed. Check Error & Logs." else ""
        }
    }

    fun setSigningKeys(id: String, raw: String) = repoAction("Update signing keys") {
        val hashes = raw.split(',', '\n', ' ').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        extensionCatalog.setRepositorySigningKeys(id, hashes)
    }

    fun importRepoJson(json: String, name: String) = repoAction("Import repo.json") {
        extensionCatalog.importRepoJson(json, name)
    }

    private fun repoAction(label: String, block: suspend () -> Result<*>) {
        viewModelScope.launch {
            repoBusy.value = label
            val result = block()
            repoBusy.value = null
            repoMessage.value = result.fold(
                onSuccess = { "$label: done." },
                onFailure = { "$label failed: ${it.message ?: "unknown error"}" },
            )
        }
    }

    fun clearRepoMessage() {
        repoMessage.value = null
    }

    // ---- DNS & privacy ----

    private fun loadPrivacy(): PrivacyUiState = PrivacyUiState(
        dohProvider = PrivacyPrefs.dohProvider,
        dohCustomUrl = PrivacyPrefs.dohCustomUrl,
        dohEndpoint = PrivacyPrefs.dohEndpoint,
        adBlockEnabled = PrivacyPrefs.adBlockEnabled,
        cosmeticEnabled = PrivacyPrefs.cosmeticEnabled,
        filterUrls = PrivacyPrefs.filterUrls.toList(),
        blockedHostCount = PrivacyPrefs.blockedHosts.size,
        cosmeticSelectorCount = PrivacyPrefs.cosmeticSelectors.size,
        dnsStatus = privacyStateOrNull()?.dnsStatus ?: "Not checked",
        filterStatus = privacyStateOrNull()?.filterStatus.orEmpty(),
        busy = privacyStateOrNull()?.busy ?: false,
    )

    private fun privacyStateOrNull(): PrivacyUiState? = runCatching { privacyState.value }.getOrNull()

    private fun updatePrivacy(transform: () -> Unit) {
        PrivacyPrefs.init(context)
        transform()
        privacyState.value = loadPrivacy()
    }

    fun setDohProvider(provider: String) = updatePrivacy { PrivacyPrefs.dohProvider = provider }
    fun setDohCustomUrl(url: String) = updatePrivacy { PrivacyPrefs.dohCustomUrl = url.trim() }
    fun setAdBlockEnabled(enabled: Boolean) = updatePrivacy { PrivacyPrefs.adBlockEnabled = enabled }
    fun setCosmeticEnabled(enabled: Boolean) = updatePrivacy { PrivacyPrefs.cosmeticEnabled = enabled }

    fun addFilterUrl(url: String) {
        val clean = url.trim()
        if (!clean.startsWith("https://")) return
        updatePrivacy { PrivacyPrefs.filterUrls = PrivacyPrefs.filterUrls + clean }
    }

    fun removeFilterUrl(url: String) = updatePrivacy { PrivacyPrefs.filterUrls = PrivacyPrefs.filterUrls - url }

    fun checkDns() {
        viewModelScope.launch {
            privacyState.value = privacyState.value.copy(busy = true, dnsStatus = "Checking ${PrivacyPrefs.dohEndpoint} …")
            val endpoint = PrivacyPrefs.dohEndpoint
            val status = withContext(Dispatchers.IO) {
                runCatching {
                    val url = endpoint + (if (endpoint.contains("?")) "&" else "?") + "name=example.com&type=A"
                    val request = Request.Builder().url(url).header("Accept", "application/dns-json").build()
                    client.newCall(request).execute().use { response ->
                        "HTTP ${response.code}: " + (if (response.isSuccessful) "DoH answered" else response.message)
                    }
                }.getOrElse { "DNS check failed: ${it.message ?: "network error"}" }
            }
            privacyState.value = loadPrivacy().copy(dnsStatus = status)
        }
    }

    fun updateFilterLists() {
        viewModelScope.launch {
            val urls = PrivacyPrefs.filterUrls
            if (urls.isEmpty()) {
                privacyState.value = loadPrivacy().copy(filterStatus = "No filter list URL added.")
                return@launch
            }
            privacyState.value = loadPrivacy().copy(busy = true, filterStatus = "Downloading ${urls.size} list(s) …")
            val result = withContext(Dispatchers.IO) {
                val hosts = LinkedHashSet<String>()
                val selectors = LinkedHashSet<String>()
                var failed = 0
                urls.forEach { url ->
                    runCatching {
                        val request = Request.Builder().url(url).build()
                        client.newCall(request).execute().use { response ->
                            if (!response.isSuccessful) error("HTTP ${response.code}")
                            response.body?.string().orEmpty().lineSequence().forEach { rawLine ->
                                val line = rawLine.trim()
                                if (line.isEmpty() || line.startsWith("!") || line.startsWith("#")) return@forEach
                                val cosmetic = line.substringAfter("##", "")
                                if (line.contains("##")) {
                                    if (cosmetic.isNotBlank()) selectors.add(cosmetic.trim())
                                } else {
                                    val host = line.substringAfter("0.0.0.0").substringAfter("127.0.0.1").trim()
                                        .substringBefore('#').trim().substringBefore(' ').trim()
                                    if (host.isNotBlank() && host.contains('.') && !host.contains('/')) hosts.add(host.lowercase())
                                }
                            }
                        }
                    }.onFailure { failed++ }
                }
                Triple(hosts, selectors, failed)
            }
            PrivacyPrefs.init(context)
            PrivacyPrefs.blockedHosts = PrivacyPrefs.blockedHosts + result.first
            PrivacyPrefs.cosmeticSelectors = PrivacyPrefs.cosmeticSelectors + result.second
            privacyState.value = loadPrivacy().copy(
                busy = false,
                filterStatus = "Updated: ${result.first.size} host(s), ${result.second.size} cosmetic rule(s)" +
                    if (result.third > 0) ", ${result.third} list(s) failed" else "",
            )
        }
    }

    // ---- Permissions ----

    val downloadFolderConfigured: StateFlow<Boolean> = settingsRepository.settings
        .combine(storageDirectoryRepository.location) { settings, location ->
            settings.exportDirectoryUri != null && location.accessible
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val selectedFolderLabel: StateFlow<String> = storageDirectoryRepository.location
        .combine(settingsRepository.settings) { location, settings ->
            location.label ?: settings.exportDirectoryLabel ?: ""
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    fun setDownloadFolder(uri: String) {
        viewModelScope.launch {
            storageDirectoryRepository.setDirectory(uri)
        }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
