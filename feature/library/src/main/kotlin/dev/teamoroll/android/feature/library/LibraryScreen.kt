package dev.teamoroll.android.feature.library

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.teamoroll.android.core.common.Formatters
import dev.teamoroll.android.core.designsystem.component.EmptyState
import dev.teamoroll.android.core.designsystem.component.LoadingState
import dev.teamoroll.android.core.designsystem.component.MetaPill
import dev.teamoroll.android.core.designsystem.component.PosterImage
import dev.teamoroll.android.core.designsystem.theme.TeAmoSpacing
import dev.teamoroll.android.core.model.HistoryEntry
import dev.teamoroll.android.core.model.LibraryEntry

@Composable
fun LibraryRoute(
    onAnimeClick: (Long) -> Unit,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LibraryScreen(
        state = state,
        onTabSelected = viewModel::selectTab,
        onAnimeClick = onAnimeClick,
        onToggleFavorite = viewModel::toggleFavorite,
        onRemoveFromWatchlist = viewModel::removeFromWatchlist,
        onDeleteHistory = viewModel::deleteHistory,
        onClearHistory = viewModel::clearHistory,
    )
}

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    onTabSelected: (LibraryTab) -> Unit,
    onAnimeClick: (Long) -> Unit,
    onToggleFavorite: (LibraryEntry) -> Unit,
    onRemoveFromWatchlist: (LibraryEntry) -> Unit,
    onDeleteHistory: (Long) -> Unit,
    onClearHistory: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "Library",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = 10.dp),
        )
        ScrollableTabRow(
            selectedTabIndex = state.tab.ordinal,
            edgePadding = 8.dp,
        ) {
            LibraryTab.entries.forEach { tab ->
                Tab(
                    selected = state.tab == tab,
                    onClick = { onTabSelected(tab) },
                    text = { Text(tab.label, maxLines = 1) },
                )
            }
        }

        when {
            state.loading -> LoadingState(modifier = Modifier.fillMaxSize())
            state.tab == LibraryTab.HISTORY -> HistoryList(
                history = state.history,
                onAnimeClick = onAnimeClick,
                onDeleteHistory = onDeleteHistory,
                onClearHistory = onClearHistory,
            )
            state.entries.isEmpty() -> EmptyState(
                title = "Nothing here yet",
                message = emptyMessageFor(state.tab),
                icon = Icons.Outlined.Inbox,
                modifier = Modifier.fillMaxSize(),
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(
                    horizontal = TeAmoSpacing.screenHorizontal,
                    vertical = TeAmoSpacing.md,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(state.entries, key = { it.anime.id }) { entry ->
                    LibraryEntryCard(
                        entry = entry,
                        onClick = { onAnimeClick(entry.anime.id) },
                        onToggleFavorite = { onToggleFavorite(entry) },
                        onRemove = { onRemoveFromWatchlist(entry) },
                    )
                }
                item { Spacer(Modifier.height(TeAmoSpacing.xl)) }
            }
        }
    }
}

private fun emptyMessageFor(tab: LibraryTab): String = when (tab) {
    LibraryTab.WATCHING -> "Anime you are watching will appear here. Add a title from its details page."
    LibraryTab.COMPLETED -> "Finished anime will appear here."
    LibraryTab.PLAN_TO_WATCH -> "Add titles from the details page to plan what to watch next."
    LibraryTab.ON_HOLD -> "Anime you paused for later will appear here."
    LibraryTab.DROPPED -> "Anime you dropped will appear here."
    LibraryTab.FAVORITES -> "Tap the star on any title to add it to Favorites."
    LibraryTab.HISTORY -> "Episodes you play will appear here."
}

@Composable
private fun LibraryEntryCard(
    entry: LibraryEntry,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PosterImage(
                url = entry.anime.posterUrl,
                contentDescription = entry.anime.displayTitle,
                modifier = Modifier.width(60.dp).height(86.dp),
                cornerRadius = 10.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.anime.displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MetaPill(entry.status.label)
                    entry.anime.format?.let { MetaPill(it.replace('_', ' ')) }
                    entry.anime.seasonYear?.let { MetaPill(it.toString()) }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Updated ${Formatters.date(entry.updatedAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (entry.favorite) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                    contentDescription = if (entry.favorite) "Remove from favorites" else "Add to favorites",
                    tint = if (entry.favorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "Remove from list",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun HistoryList(
    history: List<HistoryEntry>,
    onAnimeClick: (Long) -> Unit,
    onDeleteHistory: (Long) -> Unit,
    onClearHistory: () -> Unit,
) {
    if (history.isEmpty()) {
        EmptyState(
            title = "No playback history",
            message = "Episodes you play will appear here. History is stored on this device only.",
            modifier = Modifier.fillMaxSize(),
        )
        return
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onClearHistory) { Text("Clear history") }
        }
        LazyColumn(
            contentPadding = PaddingValues(horizontal = TeAmoSpacing.screenHorizontal, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(history, key = { it.id }) { item ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().clickable { onAnimeClick(item.animeId) },
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PosterImage(
                            url = item.posterUrl,
                            contentDescription = item.animeTitle,
                            modifier = Modifier.width(48.dp).height(70.dp),
                            cornerRadius = 8.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.animeTitle,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Episode ${item.episodeNumber}" +
                                    (item.episodeTitle?.let { " • $it" } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${Formatters.dateTime(item.watchedAt)} • ${playbackModeLabel(item.playbackMode)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onDeleteHistory(item.id) }) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = "Delete history entry",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(TeAmoSpacing.xl)) }
        }
    }
}

private fun playbackModeLabel(mode: String): String = when (mode) {
    "IN_APP" -> "In-app"
    "LOCAL" -> "Local file"
    "OFFLINE" -> "Offline download"
    "EXTERNAL" -> "External provider"
    else -> mode
}
