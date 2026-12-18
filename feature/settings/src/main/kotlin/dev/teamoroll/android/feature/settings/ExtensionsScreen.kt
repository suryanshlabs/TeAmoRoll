package dev.teamoroll.android.feature.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.teamoroll.android.core.designsystem.component.MetaPill
import dev.teamoroll.android.core.designsystem.theme.TeAmoSpacing
import dev.teamoroll.android.domain.extension.ContentCategory

private val BROWSER_CATEGORIES = listOf(
    ContentCategory.MANGA,
    ContentCategory.MANHWA,
    ContentCategory.MANHWA_18,
    ContentCategory.LIGHT_NOVEL,
    ContentCategory.ANIME_WEB,
    ContentCategory.ANIME_SCRAPER,
    ContentCategory.ANIME_API,
)

/**
 * Settings > Extensions. The store is seeded from `repo.json` so "TeAmo Core"
 * is visible on first launch. Installation starts only on a user tap.
 */
@Composable
fun ExtensionsRoute(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var selectedCategory by remember { mutableStateOf(ContentCategory.MANGA) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val bytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "local-extension.apk"
            if (bytes != null && bytes.isNotEmpty()) {
                viewModel.installExtensionFromBytes(bytes, name)
            }
        }
    }
    ExtensionsScreen(
        state = state,
        selectedCategory = selectedCategory,
        onSelectCategory = { selectedCategory = it },
        onBack = onBack,
        onInstall = { pkg -> viewModel.installExtensionPackages(listOf(pkg)) },
        onUninstall = viewModel::uninstallExtension,
        onInstallFromFile = { filePicker.launch(arrayOf("*/*")) },
        onRefreshStore = viewModel::refreshExtensionStore,
        onClearError = viewModel::clearExtensionError,
    )
}

@Composable
fun ExtensionsScreen(
    state: SettingsUiState,
    selectedCategory: ContentCategory,
    onSelectCategory: (ContentCategory) -> Unit,
    onBack: () -> Unit,
    onInstall: (String) -> Unit,
    onUninstall: (String) -> Unit,
    onInstallFromFile: () -> Unit,
    onRefreshStore: () -> Unit,
    onClearError: () -> Unit,
) {
    val categoryUi = state.extensionCategories.firstOrNull { it.category == selectedCategory }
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
                Text("Extensions", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = onRefreshStore) { Text("Refresh store") }
            }
        }
        item(key = "intro") {
            Text(
                text = "Extensions are separate APKs installed at runtime. The app ships no source and no content host. " +
                    "Install starts only when you tap Install. Signing and lib- version checks run before a source is registered.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal),
            )
        }
        state.extensionError?.let { error ->
            item(key = "error") {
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
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onClearError) { Text("OK") }
                    }
                }
            }
        }
        state.message?.let { message ->
            item(key = "message") {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal),
                )
            }
        }

        item(key = "store-header") {
            SectionTitle("Store", "Seeded from repo.json. One tap installs an extension APK and registers its sources.")
        }
        if (state.storeEntries.isEmpty()) {
            item(key = "store-empty") {
                InfoCard(
                    title = "Store is empty",
                    body = "No repo.json entry is stored yet. Tap Refresh store or install an extension APK from a file.",
                )
            }
        }
        items(state.storeEntries, key = { "store-${it.pkg}" }) { entry ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(entry.name, style = MaterialTheme.typography.titleMedium)
                                if (entry.badgeLabel.isNotBlank()) {
                                    Spacer(Modifier.width(6.dp))
                                    MetaPill(entry.badgeLabel)
                                }
                                if (entry.untrusted) {
                                    Spacer(Modifier.width(6.dp))
                                    MetaPill("UNTRUSTED")
                                }
                            }
                            Text(
                                text = "${entry.pkg} · ${entry.version} · category ${entry.category}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        when {
                            entry.installed -> TextButton(onClick = { onUninstall(entry.pkg) }) { Text("Uninstall") }
                            entry.installing -> OutlinedButton(onClick = {}, enabled = false) { Text("Installing…") }
                            else -> OutlinedButton(onClick = { onInstall(entry.pkg) }) { Text("Install") }
                        }
                    }
                }
            }
        }
        item(key = "file-install") {
            Column(modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal)) {
                OutlinedButton(onClick = onInstallFromFile) { Text("Install from file (APK)") }
            }
        }

        item(key = "browser-header") {
            SectionTitle("Extension browser", "Categories come from extension metadata, not a hardcoded source list.")
        }
        item(key = "category-chips") {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = TeAmoSpacing.screenHorizontal),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(BROWSER_CATEGORIES, key = { it.name }) { category ->
                    FilterChip(
                        selected = category == selectedCategory,
                        onClick = { onSelectCategory(category) },
                        label = { Text(category.label) },
                    )
                }
            }
        }
        item(key = "browser-category") {
            if (categoryUi == null || categoryUi.sources.isEmpty()) {
                InfoCard(
                    title = "${selectedCategory.label}: no sources yet",
                    body = "Install an extension that declares the ${selectedCategory.label} category. Sources appear here right after install.",
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "${categoryUi.sources.size} source(s) · ${categoryUi.installedCount} installed",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        categoryUi.sources.forEach { source ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(source.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = source.packageName + if (source.installed) " · installed" else " · not installed",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (source.installed) {
                                    MetaPill("Installed")
                                } else if (source.packageAvailable) {
                                    OutlinedButton(
                                        onClick = { onInstall(source.packageName) },
                                        enabled = !source.installing,
                                    ) {
                                        Text(if (source.installing) "Installing…" else "Install")
                                    }
                                } else {
                                    MetaPill("Not in store")
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "installed-header") {
            SectionTitle("Installed extensions", "Loaded extension APKs and their status.")
        }
        if (state.installedExtensions.isEmpty()) {
            item(key = "installed-empty") {
                InfoCard(
                    title = "No extension installed",
                    body = "Install TeAmo Core from the store above. One tap is enough.",
                )
            }
        }
        items(state.installedExtensions, key = { "installed-${it.packageName}" }) { pkg ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(pkg.packageName, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "${pkg.versionName} · ${pkg.sourceCount} source(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    MetaPill(pkg.status)
                    Spacer(Modifier.width(6.dp))
                    TextButton(onClick = { onUninstall(pkg.packageName) }) { Text("Uninstall") }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String) {
    Column(modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = 4.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(2.dp))
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun InfoCard(title: String, body: String) {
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
