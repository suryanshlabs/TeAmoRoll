package dev.teamoroll.android.feature.settings

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.teamoroll.android.core.designsystem.component.MetaPill
import dev.teamoroll.android.core.designsystem.theme.TeAmoSpacing
import dev.teamoroll.android.domain.catalog.ProviderInfo

/**
 * Settings > Manage Sources.
 *
 * Three separate sections, matching the v2.0 specification:
 * A. Anime catalogue / metadata sources (enable/disable, status, errors)
 * B. Playback sources (authorised providers only; never mixed with metadata)
 * C. Additional information sources (retired / informational rows)
 */
@Composable
fun ManageSourcesRoute(
    onBack: () -> Unit,
    onTestPlayback: (title: String, url: String) -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ManageSourcesScreen(
        state = state,
        onBack = onBack,
        onProviderEnabled = viewModel::setProviderEnabled,
        onExperimentalPlaybackEnabled = viewModel::setExperimentalPlaybackEnabled,
        onTestPlayback = onTestPlayback,
        onInstallExtensionPackages = viewModel::installExtensionPackages,
        onClearExtensionError = viewModel::clearExtensionError,
    )
}

@Composable
fun ManageSourcesScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onProviderEnabled: (String, Boolean) -> Unit,
    onExperimentalPlaybackEnabled: (String, Boolean) -> Unit = { _, _ -> },
    onTestPlayback: (title: String, url: String) -> Unit = { _, _ -> },
    onInstallExtensionPackages: (List<String>) -> Unit = {},
    onClearExtensionError: () -> Unit = {},
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = TeAmoSpacing.xxl),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "topbar") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "Manage sources",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item(key = "intro") {
            Text(
                text = "Catalogue sources, playback providers and information sources are separate. " +
                    "Experimental playback sources are listed in their own section and are off by default. " +
                    "Turning a source off stops all requests to it. Changes are saved and survive app restarts.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal),
            )
        }

        // A. Anime catalogue / metadata sources
        item(key = "catalog-header") {
            SourceSectionHeader(
                index = "A",
                title = "Anime catalogue sources",
                subtitle = "Metadata and search sources. Enabled sources are queried together by All Libraries search.",
            )
        }
        items(state.catalogSources, key = { "catalog-${it.id}" }) { provider ->
            CatalogSourceCard(
                provider = provider,
                enabled = provider.id in state.enabledProviderIds,
                error = state.providerHealth[provider.id],
                onEnabledChange = { checked -> onProviderEnabled(provider.id, checked) },
            )
        }
        if (state.catalogSources.isEmpty()) {
            item(key = "catalog-empty") {
                SourceInfoCard(
                    title = "No catalogue source is installed",
                    body = "Install a compatible metadata source before searching.",
                )
            }
        }
        item(key = "catalog-note") {
            Text(
                text = "At least one catalogue source must stay enabled to search. Duplicate anime from different sources are merged into one card.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal),
            )
        }

        // B. Playback sources
        item(key = "playback-header") {
            SourceSectionHeader(
                index = "B",
                title = "Playback sources",
                subtitle = "Licensed, authorised in-app providers only. A metadata source never supplies playback links.",
            )
        }
        items(state.playbackSources, key = { "playback-${it.id}" }) { provider ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(provider.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        MetaPill("Authorised")
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("Integration: ${provider.integrationMethod}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Playback methods: ${provider.playbackMethods.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "Region: ${provider.regionRestrictions} · Offline downloads: ${if (provider.offlineDownloadAllowed) "allowed" else "not allowed"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "Audio / subtitles: ${provider.audioSubtitleSupport}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (provider.developerDocumentation.isNotBlank()) {
                        Text(
                            "Docs: ${provider.developerDocumentation}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                }
            }
        }
        if (state.playbackSources.isEmpty()) {
            item(key = "playback-empty") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("No authorised in-app provider installed", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            MetaPill("Not available")
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "TeAmoRoll ships no licensed anime streaming integration. It never scrapes websites or bypasses DRM. " +
                                "Legal public test streams are available only in the experimental section below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item(key = "local-playback") {
                SourceInfoCard(
                    title = "Available on-device playback",
                    body = "Local video files you link, exported downloads in your TeAmoRoll folder, and completed managed offline packages play inside TeAmoRoll.",
                )
            }
        }

        // Experimental playback sources are separate from production playback providers.
        item(key = "experimental-header") {
            SourceSectionHeader(
                index = "B2",
                title = "Experimental playback sources",
                subtitle = "For playback testing only. These sources are off by default, are not anime providers and never appear in anime search or catalogue results.",
            )
        }
        if (state.experimentalPlaybackProviders.isNotEmpty()) {
            items(state.experimentalPlaybackProviders, key = { "experimental-provider-${it.id}" }) { provider ->
                val enabled = provider.id in state.settings.enabledExperimentalPlaybackProviders
                val error = state.playbackProviderErrors[provider.id]
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(provider.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = when {
                                        error != null && enabled -> "Experimental · Enabled · Last request failed"
                                        enabled -> "Experimental · Enabled"
                                        else -> "Experimental · Disabled · no requests"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (enabled) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = enabled,
                                onCheckedChange = { checked -> onExperimentalPlaybackEnabled(provider.id, checked) },
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("Integration: ${provider.integrationMethod}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Region: ${provider.regionRestrictions} · Offline downloads: ${if (provider.offlineDownloadAllowed) "allowed" else "not allowed"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (error != null) {
                            Spacer(Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "Last error: $error",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        items(state.experimentalTestSources, key = { "experimental-test-${it.id}" }) { source ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(source.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (source.enabled) "Experimental · Enabled" else "Experimental · Disabled · no requests",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (source.enabled) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = source.enabled,
                            onCheckedChange = { checked -> onExperimentalPlaybackEnabled(source.id, checked) },
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MetaPill("Experimental")
                        Spacer(Modifier.width(6.dp))
                        MetaPill(source.formatLabel)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = source.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (source.enabled) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = { onTestPlayback(source.title, source.url) }) {
                            Text("Test playback in player")
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Playback errors are recorded in Error & Logs. This stream is separate from the anime catalogue and Library.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        item(key = "experimental-note") {
            Text(
                text = "Public HLS/DASH test streams check playback, seeking, buffering and error handling. They are not anime content. " +
                    "Unofficial anime scrapers and unlicensed stream sources are never added.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal),
            )
        }

        // C. Additional information sources
        item(key = "info-header") {
            SourceSectionHeader(
                index = "C",
                title = "Additional information sources",
                subtitle = "Informational rows that are unavailable and cannot be enabled. They make no network requests.",
            )
        }
        items(state.informationSources, key = { "info-${it.id}" }) { provider ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(provider.displayName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        MetaPill("Unavailable")
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(provider.attribution, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    provider.note?.let { note ->
                        Spacer(Modifier.height(4.dp))
                        Text(note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item(key = "info-official-links") {
            SourceInfoCard(
                title = "Official provider links",
                body = "Metadata may list official streaming links for a title. Where present, they appear in Details > Where to Watch and open in your browser. " +
                    "They are not in-app playback providers.",
            )
        }

        // D. Extension sources (Mihon-compatible extension layer)
        item(key = "extension-header") {
            SourceSectionHeader(
                index = "D",
                title = "Extension sources (loader not connected)",
                subtitle = "Mihon-compatible extension package metadata. The real extension loader is not connected in this build, " +
                    "so no Mihon extension can be installed, loaded or registered as a working source. Only real discovered sources appear here.",
            )
        }
        val hasExtensionSources = state.extensionCategories.any { it.sources.isNotEmpty() }
        if (!hasExtensionSources && state.extensionError == null) {
            item(key = "extension-empty") {
                SourceInfoCard(
                    title = "No extension sources are active",
                    body = "Extension metadata can be stored locally, but the extension loader is not connected. " +
                        "Package discovery, installation and source registration are unavailable. " +
                        "Existing anime catalogue sources above are not affected.",
                )
            }
        }
        if (state.extensionError != null) {
            item(key = "extension-error") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = state.extensionError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onClearExtensionError) { Text("OK") }
                    }
                }
            }
        }
        if (hasExtensionSources) {
            items(state.extensionCategories.filter { it.sources.isNotEmpty() }, key = { "extension-category-${it.category.name}" }) { category ->
                ExtensionCategoryCard(
                    category = category,
                    installing = state.installingExtensionPackages,
                    loaderConnected = state.extensionLoaderConnected,
                    onInstall = onInstallExtensionPackages,
                )
            }
        }
        item(key = "extension-note") {
            Text(
                text = "Extension categories: Manga, Manhwa, Manhua, Webtoon, Comics and Light Novel. " +
                    "Install actions are disabled while the real extension loader is not connected. " +
                    "No Mihon source is registered or usable until a real compatible extension is loaded by the runtime.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal),
            )
        }
    }
}

@Composable
private fun SourceSectionHeader(index: String, title: String, subtitle: String) {
    Column(modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = 6.dp)) {
        Text(
            text = "$index. $title",
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CatalogSourceCard(
    provider: ProviderInfo,
    enabled: Boolean,
    error: String?,
    onEnabledChange: (Boolean) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(provider.displayName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = when {
                            error != null && enabled -> "Enabled · Last request failed"
                            enabled -> "Enabled"
                            else -> "Disabled · no requests"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = enabled, onCheckedChange = onEnabledChange)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = provider.attribution,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            provider.note?.let { note ->
                Spacer(Modifier.height(4.dp))
                Text(
                    text = note,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (error != null) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Last error: $error",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
            provider.termsUrl?.let { url ->
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Terms: $url",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
        }
    }
}

@Composable
private fun ExtensionCategoryCard(
    category: ExtensionCategoryUi,
    installing: Set<String>,
    loaderConnected: Boolean,
    onInstall: (List<String>) -> Unit,
) {
    var expanded by remember(category.category) { mutableStateOf(false) }
    var showPreview by remember(category.category) { mutableStateOf(false) }
    val busy = category.packageNamesToInstall.any { it in installing }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(category.label, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${category.sources.size} discovered · ${category.installedCount} installed",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (category.sources.isNotEmpty()) {
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(if (expanded) "Hide sources" else "Show sources")
                    }
                }
            }
            if (category.rejectedCount > 0) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${category.rejectedCount} package variant(s) were rejected because of a conflicting or untrusted identity.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (category.sources.isEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "No discovered sources in this category. Only real extension sources appear here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showPreview = true },
                    enabled = loaderConnected && category.toInstallCount > 0 && !busy,
                ) {
                    Text(
                        when {
                            !loaderConnected -> "Install unavailable (loader not connected)"
                            category.toInstallCount > 0 -> "Install all (${category.toInstallCount} unique packages)"
                            busy -> "Installing…"
                            else -> "All available sources installed"
                        },
                    )
                }
                if (expanded) {
                    Spacer(Modifier.height(6.dp))
                    category.sources.forEach { source ->
                        ExtensionSourceRow(
                            source = source,
                            loaderConnected = loaderConnected,
                            onInstall = onInstall,
                        )
                    }
                }
            }
        }
    }

    if (showPreview) {
        AlertDialog(
            onDismissRequest = { showPreview = false },
            title = { Text("Install all ${category.label} sources") },
            text = {
                Text(
                    "This installs ${category.toInstallCount} unique package(s) after deduplication " +
                        "(${category.uniquePackageCount} unique available for this category). " +
                        "A package shared between categories is downloaded and installed only once.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPreview = false
                        onInstall(category.packageNamesToInstall)
                    },
                ) {
                    Text("Install")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPreview = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun ExtensionSourceRow(
    source: ExtensionSourceUi,
    loaderConnected: Boolean,
    onInstall: (List<String>) -> Unit,
) {
    var showDetails by remember(source.id, source.packageName) { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(source.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = when {
                        source.installed && !loaderConnected -> "Package stored · loader not connected"
                        source.installed -> "Installed"
                        !source.packageAvailable -> "Package not available"
                        source.installing -> "Installing…"
                        !loaderConnected -> "Package found · not installed"
                        else -> "Available to install"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (!source.packageAvailable && !source.installed) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            when {
                source.installed -> MetaPill(if (loaderConnected) "Installed" else "Not active")
                !source.packageAvailable -> MetaPill("Package not found")
                !loaderConnected -> MetaPill("Install unavailable")
                else -> OutlinedButton(
                    onClick = { onInstall(listOf(source.packageName)) },
                    enabled = !source.installing,
                ) {
                    Text(if (source.installing) "Installing…" else "Install")
                }
            }
        }
        TextButton(onClick = { showDetails = !showDetails }) {
            Text(if (showDetails) "Hide details" else "Details")
        }
        if (showDetails) {
            Text("Package: ${source.packageName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Repository: ${source.repositoryId ?: "unknown"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Source ID: ${source.id}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SourceInfoCard(title: String, body: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
