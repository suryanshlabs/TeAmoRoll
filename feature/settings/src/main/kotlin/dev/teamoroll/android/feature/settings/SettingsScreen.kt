package dev.teamoroll.android.feature.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.teamoroll.android.core.common.Formatters
import dev.teamoroll.android.core.designsystem.component.BrandLogo
import dev.teamoroll.android.core.designsystem.component.MetaPill
import dev.teamoroll.android.core.designsystem.theme.TeAmoSpacing
import dev.teamoroll.android.core.model.SeekInterval
import dev.teamoroll.android.core.model.ThemeMode
import dev.teamoroll.android.core.model.UserSettings
import dev.teamoroll.android.domain.storage.CacheCategory
import dev.teamoroll.android.domain.storage.CacheRules

@Composable
fun SettingsRoute(
    onManageSources: () -> Unit,
    onManageLibraries: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenLicenses: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) viewModel.chooseDirectory(uri.toString())
    }
    SettingsScreen(
        state = state,
        onChooseFolder = { folderPicker.launch(null) },
        onClearDirectory = viewModel::clearDirectory,
        onClearCache = viewModel::clearCache,
        onRefreshCache = viewModel::refreshCache,
        onDismissMessage = viewModel::dismissMessage,
        onThemeMode = viewModel::setThemeMode,
        onDataSaverEnabled = viewModel::setDataSaverEnabled,
        onDataSaverMaxHeight = viewModel::setDataSaverMaxHeight,
        onWifiOnlyDownloads = viewModel::setWifiOnlyDownloads,
        onAutoplayNext = viewModel::setAutoplayNext,
        onPreferredAudioLanguage = viewModel::setPreferredAudioLanguage,
        onPreferredSubtitleLanguage = viewModel::setPreferredSubtitleLanguage,
        onConnectionsPerDownload = viewModel::setConnectionsPerDownload,
        onSimultaneousDownloads = viewModel::setSimultaneousDownloads,
        onSeekInterval = viewModel::setSeekInterval,
        onDoubleTapSeekEnabled = viewModel::setDoubleTapSeekEnabled,
        onManageSources = onManageSources,
        onManageLibraries = onManageLibraries,
        onOpenExtensions = onOpenExtensions,
        onOpenLogs = onOpenLogs,
        onOpenLicenses = onOpenLicenses,
    )
}

private val AUDIO_LANGUAGES = listOf(
    "System default" to null,
    "Japanese" to "ja",
    "English" to "en",
    "Hindi" to "hi",
    "Spanish" to "es",
    "French" to "fr",
    "German" to "de",
    "Portuguese" to "pt",
)

private val SUBTITLE_LANGUAGES = listOf(
    "Off" to null,
    "English" to "en",
    "Hindi" to "hi",
    "Japanese" to "ja",
    "Spanish" to "es",
    "French" to "fr",
    "German" to "de",
    "Portuguese" to "pt",
)

private val QUALITY_HEIGHTS = listOf(
    "480p" to 480,
    "720p" to 720,
    "1080p" to 1080,
)

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onChooseFolder: () -> Unit,
    onClearDirectory: () -> Unit,
    onClearCache: (CacheCategory) -> Unit,
    onRefreshCache: () -> Unit,
    onDismissMessage: () -> Unit,
    onThemeMode: (ThemeMode) -> Unit,
    onDataSaverEnabled: (Boolean) -> Unit,
    onDataSaverMaxHeight: (Int) -> Unit,
    onWifiOnlyDownloads: (Boolean) -> Unit,
    onAutoplayNext: (Boolean) -> Unit,
    onPreferredAudioLanguage: (String?) -> Unit,
    onPreferredSubtitleLanguage: (String?) -> Unit,
    onConnectionsPerDownload: (Int) -> Unit,
    onSimultaneousDownloads: (Int) -> Unit,
    onSeekInterval: (SeekInterval) -> Unit,
    onDoubleTapSeekEnabled: (Boolean) -> Unit,
    onManageSources: () -> Unit,
    onManageLibraries: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenLicenses: () -> Unit,
) {
    val settings = state.settings
    var confirmCacheClear by remember { mutableStateOf<CacheCategory?>(null) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = TeAmoSpacing.xxl),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item(key = "title") {
            Column(modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = 10.dp)) {
                Text("Settings", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "Playback, downloads, storage and metadata preferences.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        (state.message ?: state.cacheMessage)?.let { text ->
            item(key = "message") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = onDismissMessage) { Text("OK") }
                    }
                }
            }
        }

        item(key = "appearance") {
            SettingsSection(title = "Appearance") {
                SettingsLabelRow(
                    title = "Theme",
                    subtitle = "Dark is the default cinematic theme.",
                    valueText = settings.themeMode.label,
                    options = ThemeMode.entries.map { it.label to it },
                    onSelect = onThemeMode,
                )
            }
        }

        item(key = "playback") {
            SettingsSection(title = "Playback") {
                SwitchRow(
                    title = "Data Saver",
                    subtitle = "Default: off. When on, video is capped at the selected height, images load at a smaller size, and Wi-Fi only downloads are offered.",
                    checked = settings.dataSaverEnabled,
                    onCheckedChange = onDataSaverEnabled,
                )
                SettingsLabelRow(
                    title = "Data Saver video limit",
                    subtitle = "Used only while Data Saver is on. Your explicit quality choice in the player is never overridden.",
                    valueText = "${settings.dataSaverMaxHeight}p",
                    enabled = settings.dataSaverEnabled,
                    options = QUALITY_HEIGHTS.map { it.first to it.second },
                    onSelect = onDataSaverMaxHeight,
                )
                SwitchRow(
                    title = "Autoplay next episode",
                    subtitle = "Play the next episode when the current one ends.",
                    checked = settings.autoplayNext,
                    onCheckedChange = onAutoplayNext,
                )
                SettingsLabelRow(
                    title = "Seek interval",
                    subtitle = "Skip buttons and double-tap seeks move by this many seconds.",
                    valueText = settings.seekInterval.label,
                    options = SeekInterval.entries.map { it.label to it },
                    onSelect = onSeekInterval,
                )
                SwitchRow(
                    title = "Double-tap seeking",
                    subtitle = "Left video area seeks backward, right video area seeks forward.",
                    checked = settings.doubleTapSeekEnabled,
                    onCheckedChange = onDoubleTapSeekEnabled,
                )
                SettingsLabelRow(
                    title = "Preferred audio language",
                    subtitle = "Applied only when the media has a matching audio track.",
                    valueText = AUDIO_LANGUAGES.firstOrNull { it.second == settings.preferredAudioLanguage }?.first
                        ?: settings.preferredAudioLanguage ?: "System default",
                    options = AUDIO_LANGUAGES,
                    onSelect = onPreferredAudioLanguage,
                )
                SettingsLabelRow(
                    title = "Preferred subtitles",
                    subtitle = "Applied only when the media has a matching subtitle track.",
                    valueText = SUBTITLE_LANGUAGES.firstOrNull { it.second == settings.preferredSubtitleLanguage }?.first
                        ?: settings.preferredSubtitleLanguage ?: "Off",
                    options = SUBTITLE_LANGUAGES,
                    onSelect = onPreferredSubtitleLanguage,
                )
            }
        }

        item(key = "downloads") {
            SettingsSection(title = "Downloads") {
                SwitchRow(
                    title = "Wi-Fi only downloads",
                    subtitle = "Block new manual downloads on mobile data. Default: on.",
                    checked = settings.wifiOnlyDownloads,
                    onCheckedChange = onWifiOnlyDownloads,
                )
                SettingsLabelRow(
                    title = "Connections per download",
                    subtitle = "Parallel byte-range connections for ONE file. The server and device limit may lower it. Default: 2.",
                    valueText = settings.safeConnectionsPerDownload.toString(),
                    options = UserSettings.CONNECTION_OPTIONS.map { it.toString() to it },
                    onSelect = onConnectionsPerDownload,
                )
                SettingsLabelRow(
                    title = "Simultaneous episode downloads",
                    subtitle = "Separate from connections per download. Limits how many episode jobs run at once. Default: 1.",
                    valueText = settings.safeSimultaneousDownloads.toString(),
                    options = UserSettings.SIMULTANEOUS_OPTIONS.map { it.toString() to it },
                    onSelect = onSimultaneousDownloads,
                )
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text("Download folder", style = MaterialTheme.typography.titleSmall)
                    val folderText = when {
                        settings.exportDirectoryUri == null -> "Not set. Suggested destination: Movies/TeAmoRoll."
                        state.location.accessible -> "${state.location.label ?: "Selected folder"} / ${state.location.rootFolderName}"
                        else -> "Folder access lost. Choose the folder again."
                    }
                    Text(
                        text = folderText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (settings.exportDirectoryUri != null && !state.location.accessible) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onChooseFolder) {
                            Text(if (settings.exportDirectoryUri == null) "Choose folder" else "Change folder")
                        }
                        if (settings.exportDirectoryUri != null) {
                            TextButton(onClick = onClearDirectory) { Text("Unlink") }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Files are saved as ${state.location.rootFolderName}/<Anime>/Season NN/Episode NN.ext. " +
                            "Existing downloads are never moved or deleted when you change the folder.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                InfoRow(
                    title = "Streaming is separate",
                    subtitle = "Playback never downloads a full episode. Only confirmed downloads create files.",
                )
            }
        }

        item(key = "storage") {
            SettingsSection(title = "Storage") {
                InfoRow(
                    title = "Free space",
                    subtitle = "About ${Formatters.bytes(state.freeSpaceBytes)} available for app storage.",
                )
                InfoRow(
                    title = "Cache usage",
                    subtitle = "Total cache: ${Formatters.bytes(CacheRules.totalBytes(state.cacheUsage))}. " +
                        "Downloaded anime files are never deleted by cache cleanup.",
                )
                state.cacheUsage.forEach { usage ->
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(usage.category.label, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${Formatters.bytes(usage.bytes)} · ${usage.category.description}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            OutlinedButton(
                                onClick = { confirmCacheClear = usage.category },
                                enabled = state.cacheBusy == null,
                            ) {
                                Text(if (state.cacheBusy == usage.category) "Clearing…" else "Clear")
                            }
                        }
                    }
                }
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
                    TextButton(onClick = onRefreshCache) { Text("Refresh usage") }
                    Text(
                        text = "Clearing is confirmed first. Library entries, watch progress, history and downloaded files are kept.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item(key = "extensions") {
            SettingsSection(title = "Extensions") {
                val installedExtensions = state.installedExtensions.size
                val storeCount = state.storeEntries.size
                InfoRow(
                    title = "TeAmo Core store",
                    subtitle = "$storeCount package(s) in store · $installedExtensions installed. " +
                        "Install an extension APK with one tap; its sources then load in their categories.",
                )
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                    OutlinedButton(onClick = onOpenExtensions) { Text("Open extensions") }
                }
            }
        }

        item(key = "metadata") {
            SettingsSection(title = "Sources") {
                val activeCatalog = state.catalogSources.count { it.id in state.enabledProviderIds }
                val failed = state.catalogSources.count { state.providerHealth[it.id] != null && it.id in state.enabledProviderIds }
                InfoRow(
                    title = "Anime catalogue sources",
                    subtitle = "$activeCatalog of ${state.catalogSources.size} enabled" +
                        (if (failed > 0) " · $failed with a recent error" else "") +
                        ". Playback providers and additional information sources are listed separately.",
                )
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                    OutlinedButton(onClick = onManageSources) { Text("Manage sources") }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Enable or disable individual catalogue sources, check availability and recent errors, and review playback sources.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                InfoRow(
                    title = "Playback is separate",
                    subtitle = "Metadata sources do not provide video. No licensed anime streaming provider is bundled. " +
                        "Legal public test streams are listed separately as experimental playback sources. " +
                        "Official external links open in the browser; local files and downloads play in the app.",
                )
            }
        }

        item(key = "diagnostics") {
            SettingsSection(title = "Diagnostics & logs") {
                InfoRow(
                    title = "Error & Logs",
                    subtitle = "Review recent errors from network, sources, playback, downloads and storage. " +
                        "Copy a sanitized diagnostic report for troubleshooting. Secrets and private paths are removed.",
                )
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                    OutlinedButton(onClick = onOpenLogs) { Text("Open error & logs") }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Logs stay on this device in app-private storage and are kept across restarts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item(key = "about") {
            SettingsSection(title = "About") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BrandLogo(size = 48.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("TeAmoRoll 2.0.0", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Anime discovery. One personal library. Personal project. No accounts, no ads, no analytics.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                    OutlinedButton(onClick = onOpenLicenses) { Text("Open source licences") }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Attribution for Anime Offline Database (cedya77/anime-offline-database and manami-project), " +
                            "ODbL v1.0 + DbCL v1.0 share-alike terms, and metadata provider notes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    confirmCacheClear?.let { category ->
        AlertDialog(
            onDismissRequest = { confirmCacheClear = null },
            title = { Text(CacheRules.confirmTitle(category)) },
            text = { Text(CacheRules.confirmMessage(category)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmCacheClear = null
                        onClearCache(category)
                    },
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmCacheClear = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = 6.dp),
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
        ) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) { content() }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.padding(horizontal = 4.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun InfoRow(title: String, subtitle: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun <T> SettingsLabelRow(
    title: String,
    subtitle: String,
    valueText: String,
    options: List<Pair<String, T>>,
    onSelect: (T) -> Unit,
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled) { expanded = true }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp),
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (label, value) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    trailingIcon = {
                        if (label == valueText) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelect(value)
                    },
                )
            }
        }
    }
}
