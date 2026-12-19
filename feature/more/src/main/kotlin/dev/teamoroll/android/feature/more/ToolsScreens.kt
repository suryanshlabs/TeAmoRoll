package dev.teamoroll.android.feature.more

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.PowerManager
import android.provider.Settings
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.teamoroll.android.core.common.Formatters
import dev.teamoroll.android.core.designsystem.theme.TeAmoSpacing
import java.io.File
import java.text.DateFormat
import java.util.Date

@Composable
private fun ToolTopBar(title: String, onBack: () -> Unit, action: (@Composable () -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
        }
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

@Composable
private fun CardBlock(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
    ) {
        Column(modifier = Modifier.padding(14.dp)) { content() }
    }
}

@Composable
private fun InfoLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

// ---------------------------------------------------------------------------
// Modules
// ---------------------------------------------------------------------------

@Composable
fun ModulesRoute(onBack: () -> Unit, viewModel: ToolsViewModel = hiltViewModel()) {
    val cards by viewModel.modules.collectAsStateWithLifecycle()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = TeAmoSpacing.xxl),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "top") { ToolTopBar("Modules", onBack) }
        item(key = "intro") {
            Text(
                "Provider and integration overview. Each module shows its real status. A switch saves immediately.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal),
            )
        }
        items(cards, key = { it.id }) { card ->
            CardBlock {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(card.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            card.status,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (card.enabled) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = card.enabled,
                        onCheckedChange = { viewModel.setModuleEnabled(card.id, it) },
                    )
                }
                Spacer(Modifier.height(4.dp))
                InfoLine(card.detail)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Source repositories
// ---------------------------------------------------------------------------

@Composable
fun SourceRepositoriesRoute(onBack: () -> Unit, viewModel: ToolsViewModel = hiltViewModel()) {
    val repos by viewModel.repositories.collectAsStateWithLifecycle()
    val message by viewModel.sourceRepoMessage.collectAsStateWithLifecycle()
    val entries by viewModel.storeEntries.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var nameInput by remember { mutableStateOf("") }
    var urlInput by remember { mutableStateOf("") }
    var editingId by remember { mutableStateOf<String?>(null) }
    var keysInput by remember { mutableStateOf("") }
    var keysFor by remember { mutableStateOf<String?>(null) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            val label = uri.lastPathSegment?.substringAfterLast('/') ?: "custom-repo.json"
            if (!text.isNullOrBlank()) viewModel.importRepoJson(text, label)
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = TeAmoSpacing.xxl),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "top") {
            ToolTopBar("Source repositories", onBack) {
                TextButton(onClick = viewModel::refreshAllRepositories) { Text("Refresh all") }
            }
        }
        message?.let { text ->
            item(key = "msg") {
                CardBlock {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = viewModel::clearRepoMessage) { Text("OK") }
                    }
                }
            }
        }
        item(key = "add") {
            CardBlock {
                Text("Add repository", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("repo.json URL (https://)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        viewModel.addRepository(nameInput, urlInput)
                        nameInput = ""
                        urlInput = ""
                    }, enabled = urlInput.trim().startsWith("https://")) { Text("Add URL") }
                    OutlinedButton(onClick = { filePicker.launch(arrayOf("*/*")) }) { Text("Add custom repo.json") }
                }
            }
        }
        items(repos, key = { it.id }) { repo ->
            CardBlock {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(repo.name, style = MaterialTheme.typography.titleMedium)
                        InfoLine(repo.url)
                        InfoLine(
                            "${repo.entryCount} package(s) · ${repo.installedCount} installed · " +
                                "updated " + if (repo.lastUpdated > 0L) {
                                    DateFormat.getDateTimeInstance().format(Date(repo.lastUpdated))
                                } else "never",
                        )
                        InfoLine(
                            "Trusted signing keys: " +
                                if (repo.signingKeyHashes.isEmpty()) "any (no pinned key)" else repo.signingKeyHashes.joinToString(", "),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { viewModel.refreshRepository(repo.id) }) { Text("Refresh") }
                    OutlinedButton(onClick = {
                        editingId = if (editingId == repo.id) null else repo.id
                        nameInput = repo.name
                        urlInput = repo.url
                    }) { Text("Edit") }
                    OutlinedButton(onClick = {
                        keysFor = if (keysFor == repo.id) null else repo.id
                        keysInput = repo.signingKeyHashes.joinToString(", ")
                    }) { Text("Keys") }
                    OutlinedButton(onClick = { viewModel.moveRepository(repo.id, true) }) { Text("Up") }
                    OutlinedButton(onClick = { viewModel.moveRepository(repo.id, false) }) { Text("Down") }
                    if (!repo.isCore) {
                        OutlinedButton(onClick = { viewModel.removeRepository(repo.id) }) { Text("Remove") }
                    }
                }
                if (editingId == repo.id) {
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    Button(onClick = {
                        viewModel.updateRepository(repo.id, nameInput, urlInput)
                        editingId = null
                    }) { Text("Save changes") }
                }
                if (keysFor == repo.id) {
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = keysInput,
                        onValueChange = { keysInput = it },
                        label = { Text("Trusted signing key SHA-256 hashes (comma separated)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    Button(onClick = {
                        viewModel.setSigningKeys(repo.id, keysInput)
                        keysFor = null
                    }) { Text("Save signing keys") }
                }
            }
        }
        item(key = "entries-head") {
            Text(
                "Store entries (${entries.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = 6.dp),
            )
        }
        items(entries, key = { "entry-${it.pkg}-${it.repositoryId}" }) { entry ->
            CardBlock {
                Text(entry.name, style = MaterialTheme.typography.titleSmall)
                InfoLine("${entry.pkg} · ${entry.version} · category ${entry.category}")
                InfoLine(
                    if (entry.sha256.isBlank()) "No checksum in this entry: store install will reject it." else
                        "SHA-256 ${entry.sha256.take(16)}… · size ${entry.sizeBytes} bytes",
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// DNS & privacy
// ---------------------------------------------------------------------------

@Composable
fun DnsPrivacyRoute(onBack: () -> Unit, viewModel: ToolsViewModel = hiltViewModel()) {
    val state by viewModel.privacy.collectAsStateWithLifecycle()
    var customUrl by remember(state.dohCustomUrl) { mutableStateOf(state.dohCustomUrl) }
    var newFilter by remember { mutableStateOf("") }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = TeAmoSpacing.xxl),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "top") { ToolTopBar("DNS & privacy", onBack) }
        item(key = "doh") {
            CardBlock {
                Text("DNS over HTTPS provider", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("cloudflare" to "Cloudflare", "adguard" to "AdGuard", "custom" to "Custom").forEach { (id, label) ->
                        FilterChip(
                            selected = state.dohProvider == id,
                            onClick = { viewModel.setDohProvider(id) },
                            label = { Text(label) },
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                InfoLine("Endpoint: ${state.dohEndpoint}")
                if (state.dohProvider == "custom") {
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = customUrl,
                        onValueChange = { customUrl = it },
                        label = { Text("Custom DoH endpoint (https://)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(onClick = { viewModel.setDohCustomUrl(customUrl) }) { Text("Save endpoint") }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = viewModel::checkDns, enabled = !state.busy) { Text("Check DNS") }
                    Spacer(Modifier.width(10.dp))
                    InfoLine(state.dnsStatus)
                }
            }
        }
        item(key = "adblock") {
            CardBlock {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Ad blocking", style = MaterialTheme.typography.titleSmall)
                        InfoLine("Blocks known ad hosts in the WebView network layer (${state.blockedHostCount} host(s) loaded).")
                    }
                    Switch(checked = state.adBlockEnabled, onCheckedChange = viewModel::setAdBlockEnabled)
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Cosmetic filters", style = MaterialTheme.typography.titleSmall)
                        InfoLine("Hides ad containers and dismisses ad-block notices (${state.cosmeticSelectorCount} rule(s) loaded).")
                    }
                    Switch(checked = state.cosmeticEnabled, onCheckedChange = viewModel::setCosmeticEnabled)
                }
            }
        }
        item(key = "filters") {
            CardBlock {
                Text("Filter list subscriptions", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = newFilter,
                    onValueChange = { newFilter = it },
                    label = { Text("Filter list URL (hosts or cosmetic format)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        viewModel.addFilterUrl(newFilter)
                        newFilter = ""
                    }, enabled = newFilter.trim().startsWith("https://")) { Text("Add list") }
                    OutlinedButton(onClick = viewModel::updateFilterLists, enabled = !state.busy) { Text("Update lists") }
                }
                if (state.filterStatus.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    InfoLine(state.filterStatus)
                }
                state.filterUrls.forEach { url ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(url, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = { viewModel.removeFilterUrl(url) }) { Text("Remove") }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Permissions
// ---------------------------------------------------------------------------

private data class PermissionRowUi(
    val title: String,
    val status: String,
    val detail: String,
    val canGrant: Boolean,
    val grant: () -> Unit,
)

@Composable
private fun permissionStatus(granted: Boolean, asked: Boolean): String = when {
    granted -> "Granted"
    asked -> "Denied"
    else -> "Not asked"
}

@Composable
fun PermissionsRoute(onBack: () -> Unit, viewModel: ToolsViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val folderConfigured by viewModel.downloadFolderConfigured.collectAsStateWithLifecycle()
    val folderLabel by viewModel.selectedFolderLabel.collectAsStateWithLifecycle()
    var refresh by remember { mutableIntStateOf(0) }
    var askedNotifications by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        askedNotifications = true
        refresh++
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            viewModel.setDownloadFolder(uri.toString())
            refresh++
        }
    }
    val rows = buildList {
        val notificationGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        add(
            PermissionRowUi(
                title = "Notifications",
                status = permissionStatus(notificationGranted, askedNotifications),
                detail = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    "Download progress and completion notifications (Android 13+)."
                } else {
                    "Not required on this Android version."
                },
                canGrant = !notificationGranted,
                grant = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
            ),
        )
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryIgnored = power?.isIgnoringBatteryOptimizations(context.packageName) == true
        add(
            PermissionRowUi(
                title = "Battery optimization ignore",
                status = if (batteryIgnored) "Granted" else "Not asked",
                detail = "Lets long downloads continue when the screen is off.",
                canGrant = !batteryIgnored,
                grant = {
                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
                    runCatching { context.startActivity(intent) }.onFailure {
                        runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                    }
                },
            ),
        )
        val canInstall = context.packageManager.canRequestPackageInstalls()
        add(
            PermissionRowUi(
                title = "Unknown sources",
                status = if (canInstall) "Granted" else "Not asked",
                detail = "Lets Settings > Extensions > Install from file open the APK installer.",
                canGrant = !canInstall,
                grant = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")),
                        )
                    }
                },
            ),
        )
        add(
            PermissionRowUi(
                title = "Stored-read (download folder)",
                status = if (folderConfigured) "Granted" else "Not asked",
                detail = if (folderConfigured) "Folder access granted: ${folderLabel.ifBlank { "selected folder" }}" else
                    "Uses the Storage Access Framework. No broad storage permission is requested.",
                canGrant = !folderConfigured,
                grant = { folderPicker.launch(null) },
            ),
        )
        val storageMounted = Environment.getExternalStorageState() == Environment.MEDIA_MOUNTED
        add(
            PermissionRowUi(
                title = "Storage",
                status = if (storageMounted) "Granted" else "Denied",
                detail = "Shared storage state for exported downloads.",
                canGrant = !storageMounted,
                grant = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
                        )
                    }
                },
            ),
        )
        val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val networkOk = connectivity?.activeNetwork != null
        add(
            PermissionRowUi(
                title = "Network",
                status = if (networkOk == true) "Granted" else "Denied",
                detail = "Needed for metadata, extension store downloads and playback.",
                canGrant = networkOk != true,
                grant = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
                },
            ),
        )
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = TeAmoSpacing.xxl),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "top") { ToolTopBar("Permissions", onBack) }
        item(key = "intro") {
            Text(
                "Real system status. A Grant button opens the Android screen for that permission. Nothing here is a fake switch.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal),
            )
        }
        items(rows, key = { it.title }) { row ->
            CardBlock {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(row.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            row.status,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (row.status == "Granted") MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (row.canGrant) {
                        OutlinedButton(onClick = row.grant) { Text("Grant") }
                    }
                }
                Spacer(Modifier.height(4.dp))
                InfoLine(row.detail)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Data & storage and About
// ---------------------------------------------------------------------------

private fun directorySize(dir: File): Long {
    if (!dir.exists()) return 0L
    return runCatching {
        dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }.getOrDefault(0L)
}

@Composable
fun DataStorageRoute(onBack: () -> Unit, viewModel: ToolsViewModel = hiltViewModel()) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val folderConfigured by viewModel.downloadFolderConfigured.collectAsStateWithLifecycle()
    val folderLabel by viewModel.selectedFolderLabel.collectAsStateWithLifecycle()
    val filesBytes = remember(refresh) { directorySize(context.filesDir) }
    val cacheBytes = remember(refresh) { directorySize(context.cacheDir) }
    val externalDownloads = remember(refresh) {
        directorySize(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.cacheDir)
    }
    val freeBytes = remember(refresh) { context.filesDir.usableSpace }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = TeAmoSpacing.xxl),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "top") {
            ToolTopBar("Data & storage", onBack) {
                TextButton(onClick = { refresh++ }) { Text("Refresh") }
            }
        }
        item(key = "usage") {
            CardBlock {
                Text("App storage", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                InfoLine("App files: ${Formatters.bytes(filesBytes)}")
                InfoLine("Cache: ${Formatters.bytes(cacheBytes)}")
                InfoLine("Browser downloads: ${Formatters.bytes(externalDownloads)}")
                InfoLine("Free space: ${Formatters.bytes(freeBytes)}")
            }
        }
        item(key = "downloads") {
            CardBlock {
                Text("Download folder", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                InfoLine(
                    if (folderConfigured) "Selected: ${folderLabel.ifBlank { "folder" }}"
                    else "Not set. Exported downloads use the suggested Movies/TeAmoRoll folder.",
                )
                InfoLine("Clear cache and metadata using Settings > Storage.")
            }
        }
    }
}

@Composable
fun AboutRoute(onBack: () -> Unit, onOpenLicenses: () -> Unit) {
    val context = LocalContext.current
    val version = remember {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "${info.versionName} (${if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode})"
        }.getOrDefault("unknown")
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = TeAmoSpacing.xxl),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "top") { ToolTopBar("About", onBack) }
        item(key = "app") {
            CardBlock {
                Text("TeAmoRoll", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                InfoLine("Version $version")
                InfoLine("Package ${context.packageName}")
                InfoLine("Local-first: no accounts, no ads, no analytics, no backend.")
                InfoLine("Zero content host: sources arrive at runtime through extension APKs.")
            }
        }
        item(key = "licenses") {
            CardBlock {
                Text("Licences and attribution", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                OutlinedButton(onClick = onOpenLicenses) { Text("Open source licences") }
            }
        }
    }
}
