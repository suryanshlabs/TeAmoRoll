package dev.teamoroll.android.feature.downloads

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.teamoroll.android.core.common.Formatters
import dev.teamoroll.android.core.designsystem.component.EmptyState
import dev.teamoroll.android.core.designsystem.component.ErrorState
import dev.teamoroll.android.core.designsystem.component.MetaPill
import dev.teamoroll.android.core.designsystem.component.TeAmoPrimaryButton
import dev.teamoroll.android.core.designsystem.theme.TeAmoSpacing
import dev.teamoroll.android.core.model.DownloadRecord
import dev.teamoroll.android.core.model.DownloadStatus
import dev.teamoroll.android.core.model.DownloadStorageType

@Composable
fun DownloadsRoute(viewModel: DownloadsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) viewModel.setDirectory(uri.toString())
    }
    DownloadsScreen(
        state = state,
        onFilterSelected = viewModel::selectFilter,
        onChooseFolder = { folderPicker.launch(null) },
        onDismissMessage = viewModel::clearMessage,
        onPause = viewModel::pause,
        onResume = viewModel::resume,
        onCancel = viewModel::cancel,
        onRetry = viewModel::retry,
        onDelete = viewModel::delete,
        onDeleteAnime = viewModel::deleteAllForAnime,
    )
}

@Composable
fun DownloadsScreen(
    state: DownloadsUiState,
    onFilterSelected: (DownloadFilter) -> Unit,
    onChooseFolder: () -> Unit,
    onDismissMessage: () -> Unit,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    onRetry: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDeleteAnime: (Long) -> Unit,
) {
    var pendingAnimeDelete by remember { mutableStateOf<DownloadRecord?>(null) }

    val active = state.downloads.filter { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.PAUSED }
    val queued = state.downloads.filter { it.status == DownloadStatus.QUEUED }
    val completed = state.downloads.filter { it.status == DownloadStatus.COMPLETED }
    val failed = state.downloads.filter { it.status == DownloadStatus.FAILED }
    val visible = when (state.filter) {
        DownloadFilter.ACTIVE -> active
        DownloadFilter.QUEUED -> queued
        DownloadFilter.COMPLETED -> completed
        DownloadFilter.FAILED -> failed
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = TeAmoSpacing.xxl),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "title") {
            Column(modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = 10.dp)) {
                Text("Downloads", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "Downloads start only when you confirm them. Streaming never creates a download.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        state.message?.let { text ->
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
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onDismissMessage) { Text("OK") }
                    }
                }
            }
        }

        item(key = "storage") {
            StorageCard(
                state = state,
                onChooseFolder = onChooseFolder,
            )
        }

        item(key = "filters") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = TeAmoSpacing.screenHorizontal),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = state.filter == DownloadFilter.ACTIVE,
                    onClick = { onFilterSelected(DownloadFilter.ACTIVE) },
                    label = { Text("Active (${active.size})") },
                )
                FilterChip(
                    selected = state.filter == DownloadFilter.QUEUED,
                    onClick = { onFilterSelected(DownloadFilter.QUEUED) },
                    label = { Text("Queued (${queued.size})") },
                )
                FilterChip(
                    selected = state.filter == DownloadFilter.COMPLETED,
                    onClick = { onFilterSelected(DownloadFilter.COMPLETED) },
                    label = { Text("Completed (${completed.size})") },
                )
                FilterChip(
                    selected = state.filter == DownloadFilter.FAILED,
                    onClick = { onFilterSelected(DownloadFilter.FAILED) },
                    label = { Text("Failed (${failed.size})") },
                )
            }
        }

        if (state.loading) {
            item(key = "loading") {
                dev.teamoroll.android.core.designsystem.component.LoadingState()
            }
        } else if (visible.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    title = emptyTitle(state.filter),
                    message = emptyMessage(state.filter),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            items(visible, key = { it.id }) { record ->
                DownloadCard(
                    record = record,
                    onPause = { onPause(record.id) },
                    onResume = { onResume(record.id) },
                    onCancel = { onCancel(record.id) },
                    onRetry = { onRetry(record.id) },
                    onDelete = { onDelete(record.id) },
                    onDeleteAnime = { pendingAnimeDelete = record },
                )
            }
        }
    }

    pendingAnimeDelete?.let { record ->
        AlertDialog(
            onDismissRequest = { pendingAnimeDelete = null },
            title = { Text("Delete downloads for ${record.animeTitle}?") },
            text = {
                Text(
                    "This removes the downloaded files for this anime from the list and storage. " +
                        "Anime metadata, library entries and watch progress stay.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteAnime(record.animeId)
                    pendingAnimeDelete = null
                }) { Text("Delete all") }
            },
            dismissButton = {
                TextButton(onClick = { pendingAnimeDelete = null }) { Text("Keep") }
            },
        )
    }
}

private fun emptyTitle(filter: DownloadFilter): String = when (filter) {
    DownloadFilter.ACTIVE -> "No active downloads"
    DownloadFilter.QUEUED -> "Nothing in the queue"
    DownloadFilter.COMPLETED -> "No completed downloads"
    DownloadFilter.FAILED -> "No failed downloads"
}

private fun emptyMessage(filter: DownloadFilter): String = when (filter) {
    DownloadFilter.ACTIVE -> "Open an episode and choose Save a copy or Download when an authorised source offers it."
    DownloadFilter.QUEUED -> "Queued downloads wait for a free slot or for Wi-Fi."
    DownloadFilter.COMPLETED -> "Completed folder files appear in your TeAmoRoll folder. Managed offline packages stay inside app storage."
    DownloadFilter.FAILED -> "Failed downloads show the reason here. Use Retry after fixing the cause."
}

@Composable
private fun StorageCard(state: DownloadsUiState, onChooseFolder: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.FolderOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Download folder", style = MaterialTheme.typography.titleSmall)
                    val folderText = when {
                        state.location.treeUri == null -> "Not set"
                        state.location.accessible -> "${state.location.label ?: "Selected folder"} / ${state.location.rootFolderName}"
                        else -> "Access lost - choose again"
                    }
                    Text(
                        text = folderText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.location.treeUri != null && !state.location.accessible) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                OutlinedButton(onClick = onChooseFolder) {
                    Text(if (state.location.treeUri == null) "Choose" else "Change")
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Storage,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Free space: ${Formatters.bytes(state.freeSpaceBytes)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Folder files: ${state.location.rootFolderName}/<Anime>/Season NN/Episode NN.ext. " +
                    "Managed offline packages stay inside app storage and are not normal MP4 files.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "After uninstall, folder files stay on the device. Managed offline packages, downloads list and app data are removed.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DownloadCard(
    record: DownloadRecord,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    onDeleteAnime: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.animeTitle,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val episodeText = if (record.isMovie) {
                        "Movie" + (record.episodeTitle?.let { " • $it" } ?: "")
                    } else {
                        "Episode ${record.episodeNumber}" + (record.episodeTitle?.let { " • $it" } ?: "")
                    }
                    Text(
                        text = episodeText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                MetaPill(if (record.storageType == DownloadStorageType.MANAGED_OFFLINE) "Managed package" else "Folder file")
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MetaPill(statusLabel(record.status))
                record.qualityLabel?.let { MetaPill(it) }
                MetaPill(record.sourceProvider)
            }

            val inProgress = record.status == DownloadStatus.DOWNLOADING || record.status == DownloadStatus.PAUSED
            if (inProgress || record.status == DownloadStatus.QUEUED) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { if (inProgress) record.fraction.coerceIn(0f, 1f) else 0f },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(5.dp)),
                )
                Spacer(Modifier.height(4.dp))
                val total = record.totalBytes
                val sizeText = if (total != null && total > 0L) {
                    "${Formatters.bytes(record.bytesDownloaded)} of ${Formatters.bytes(total)}"
                } else {
                    Formatters.bytes(record.bytesDownloaded)
                }
                Text(
                    text = sizeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val telemetry = record.telemetry
                if (telemetry.requestedConnections > 0 || telemetry.effectiveConnections > 0) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "Connection details",
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Text(
                                text = "Requested: ${telemetry.requestedConnections} • Effective: ${telemetry.effectiveConnections} • Active: ${telemetry.activeConnections}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "Speed: ${Formatters.bytes(telemetry.speedBytesPerSec)}/s",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            telemetry.note?.takeIf { it.isNotBlank() }?.let { note ->
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = note,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary,
                                )
                            }
                        }
                    }
                }
            }

            record.error?.let { error ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            record.locationLabel?.let { location ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Location: $location",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (record.storageType == DownloadStorageType.MANAGED_OFFLINE && record.status == DownloadStatus.COMPLETED) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "App-managed offline media package. It is not an MP4 file and is removed on uninstall.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                when (record.status) {
                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                        TextButton(onClick = onPause) { Text("Pause") }
                        TextButton(onClick = onCancel) { Text("Cancel") }
                    }
                    DownloadStatus.PAUSED -> {
                        TextButton(onClick = onResume) { Text("Resume") }
                        TextButton(onClick = onCancel) { Text("Cancel") }
                    }
                    DownloadStatus.FAILED -> {
                        TextButton(onClick = onRetry) { Text("Retry") }
                        TextButton(onClick = onDelete) { Text("Delete") }
                    }
                    DownloadStatus.COMPLETED -> {
                        TextButton(onClick = onDelete) { Text("Delete") }
                    }
                    DownloadStatus.CANCELED -> Unit
                }
                if (record.animeId > 0L) {
                    TextButton(onClick = onDeleteAnime) { Text("Delete all for anime") }
                }
            }
        }
    }
}

private fun statusLabel(status: DownloadStatus): String = when (status) {
    DownloadStatus.QUEUED -> "Queued"
    DownloadStatus.DOWNLOADING -> "Downloading"
    DownloadStatus.PAUSED -> "Paused"
    DownloadStatus.COMPLETED -> "Completed"
    DownloadStatus.FAILED -> "Failed"
    DownloadStatus.CANCELED -> "Canceled"
}
