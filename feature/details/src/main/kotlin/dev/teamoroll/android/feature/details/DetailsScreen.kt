package dev.teamoroll.android.feature.details

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.teamoroll.android.core.designsystem.component.AttributionText
import dev.teamoroll.android.core.designsystem.component.ErrorState
import dev.teamoroll.android.core.designsystem.component.LoadingState
import dev.teamoroll.android.core.designsystem.component.MetaPill
import dev.teamoroll.android.core.designsystem.component.PosterImage
import dev.teamoroll.android.core.designsystem.component.SectionHeader
import dev.teamoroll.android.core.designsystem.component.TeAmoPrimaryButton
import dev.teamoroll.android.core.designsystem.component.formatLabel
import dev.teamoroll.android.core.designsystem.component.statusLabel
import dev.teamoroll.android.core.designsystem.theme.TeAmoSpacing
import dev.teamoroll.android.core.model.AnimeDetail
import dev.teamoroll.android.core.model.AnimeRelation
import dev.teamoroll.android.core.model.Episode
import dev.teamoroll.android.core.model.EpisodeWatchState
import dev.teamoroll.android.core.model.LibraryStatus
import dev.teamoroll.android.core.model.PlaybackSelection
import dev.teamoroll.android.core.model.PlaybackSource
import dev.teamoroll.android.core.model.ExternalLink
import dev.teamoroll.android.domain.playback.ExternalLinkValidator
import dev.teamoroll.android.domain.playback.WatchOption
import dev.teamoroll.android.domain.playback.WatchSourceKind

@Composable
fun DetailsRoute(
    onBack: () -> Unit,
    onPlay: (Long, Int) -> Unit,
    onAnimeClick: (Long) -> Unit,
    viewModel: DetailsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pendingEpisode by remember { mutableStateOf<Int?>(null) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val episode = pendingEpisode
        pendingEpisode = null
        if (uri != null && episode != null) viewModel.attachLocalFile(episode, uri.toString())
    }

    DetailsScreen(
        state = state,
        onBack = onBack,
        onRetry = viewModel::refresh,
        onPlay = { episode -> state.detail?.anime?.let { onPlay(it.id, episode) } },
        onAnimeClick = onAnimeClick,
        onToggleFavorite = viewModel::toggleFavorite,
        onSetStatus = viewModel::setStatus,
        onRemoveFromLibrary = viewModel::removeFromLibrary,
        onLinkLocalFile = { episode ->
            pendingEpisode = episode
            filePicker.launch(arrayOf("video/*"))
        },
        onRemoveLocalSource = viewModel::removeLocalSource,
        onOpenExternal = { url -> openExternal(context, url) },
        onDismissMessage = viewModel::clearMessage,
    )
}

private fun openExternal(context: Context, url: String) {
    val valid = ExternalLinkValidator.normalizeHttps(url) ?: return
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(valid)))
    } catch (_: ActivityNotFoundException) {
        // No browser or app can open the link. Nothing else to do.
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailsScreen(
    state: DetailsUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPlay: (Int) -> Unit,
    onAnimeClick: (Long) -> Unit,
    onToggleFavorite: () -> Unit,
    onSetStatus: (LibraryStatus) -> Unit,
    onRemoveFromLibrary: () -> Unit,
    onLinkLocalFile: (Int) -> Unit,
    onRemoveLocalSource: (String) -> Unit,
    onOpenExternal: (String) -> Unit,
    onDismissMessage: () -> Unit,
) {
    var showStatusDialog by remember { mutableStateOf(false) }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item(key = "topbar") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = state.detail?.anime?.displayTitle ?: "Anime details",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (state.refreshing) {
                    Text(
                        text = "Refreshing…",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 12.dp),
                    )
                }
            }
        }

        state.message?.let { message ->
            item(key = "message") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = 4.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(message, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = onDismissMessage) { Text("OK") }
                    }
                }
            }
        }

        val detail = state.detail
        if (detail == null) {
            if (state.loading) {
                item(key = "loading") { LoadingState(modifier = Modifier.fillMaxWidth().padding(top = 80.dp)) }
            } else {
                item(key = "error") {
                    ErrorState(message = state.error ?: "This anime could not be loaded.", onRetry = onRetry)
                }
            }
            return@LazyColumn
        }

        item(key = "header") { DetailsHeader(detail = detail) }

        item(key = "actions") {
            DetailsActions(
                state = state,
                detail = detail,
                onPlay = onPlay,
                onToggleFavorite = onToggleFavorite,
                onOpenStatus = { showStatusDialog = true },
                onLinkLocalFile = onLinkLocalFile,
                onOpenExternal = onOpenExternal,
            )
        }

        if (detail.anime.synopsis.isNotBlank()) {
            item(key = "synopsis") {
                Column(modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal).padding(top = TeAmoSpacing.lg)) {
                    Text("Synopsis", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = detail.anime.synopsis,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (detail.anime.genres.isNotEmpty()) {
            item(key = "genres") {
                Column(modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal).padding(top = TeAmoSpacing.lg)) {
                    Text("Genres", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        detail.anime.genres.forEach { MetaPill(it) }
                    }
                }
            }
        }

        item(key = "watch-header") {
            SectionHeader(
                title = "Where to Watch",
                subtitle = "Only verified and authorised options are shown. TeAmoRoll never invents providers or playback links.",
                modifier = Modifier.padding(top = TeAmoSpacing.lg),
            )
        }
        val watch = state.whereToWatch
        if (watch == null || watch.options.isEmpty()) {
            item(key = "watch-empty") {
                Text(
                    text = watch?.unavailableMessage
                        ?: "No verified watch option is listed for this title. Link a local video file below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal),
                )
            }
        } else {
            items(watch.options, key = { "watch-${it.kind}-${it.name}-${it.url.orEmpty()}" }) { option ->
                WhereToWatchRow(option = option, onOpenExternal = onOpenExternal)
            }
        }

        item(key = "local-header") {
            SectionHeader(
                title = "Local video files",
                subtitle = "Link a video from this device to an episode. The original file is never copied or moved.",
                modifier = Modifier.padding(top = TeAmoSpacing.lg),
            )
        }
        if (state.linkedSources.isEmpty()) {
            item(key = "local-empty") {
                Text(
                    text = "No local files linked yet. Tap the paperclip on an episode below to link one.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal),
                )
            }
        } else {
            items(state.linkedSources, key = { "local-${it.id}" }) { source ->
                LinkedSourceRow(source = source, onRemove = { onRemoveLocalSource(source.id) })
            }
        }

        if (detail.episodes.isNotEmpty()) {
            item(key = "episodes-header") {
                SectionHeader(
                    title = "Episodes (${detail.episodes.size})",
                    subtitle = "Tap an episode to play. Use the paperclip to link a local file.",
                    modifier = Modifier.padding(top = TeAmoSpacing.lg),
                )
            }
            items(detail.episodes, key = { "ep-${it.number}" }) { episode ->
                EpisodeRow(
                    episode = episode,
                    state = state.watchStates[episode.number] ?: EpisodeWatchState.UNWATCHED,
                    isCurrent = state.progress?.episodeNumber == episode.number,
                    progressFraction = if (state.progress?.episodeNumber == episode.number) {
                        state.progress?.fraction ?: 0f
                    } else {
                        0f
                    },
                    onClick = { onPlay(episode.number) },
                    onLinkLocal = { onLinkLocalFile(episode.number) },
                )
            }
        } else {
            item(key = "episodes-empty") {
                Text(
                    text = "The metadata source does not list episodes for this title. You can still link a local file to Episode 1 from the action above.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = 8.dp),
                )
            }
        }

        if (detail.relations.isNotEmpty()) {
            item(key = "relations-header") {
                SectionHeader(
                    title = "Related titles",
                    subtitle = "Seasons, sequels, movies and alternative versions",
                    modifier = Modifier.padding(top = TeAmoSpacing.lg),
                )
            }
            items(detail.relations, key = { "rel-${it.relationType}-${it.relatedProviderEntryId}" }) { relation ->
                RelationRow(relation = relation, onClick = { relation.relatedAnimeId?.let(onAnimeClick) })
            }
        }

        if (detail.sources.isNotEmpty()) {
            item(key = "sources-header") {
                SectionHeader(
                    title = "Metadata sources",
                    subtitle = "Available catalogue records for this title",
                    modifier = Modifier.padding(top = TeAmoSpacing.lg),
                )
            }
            items(detail.sources, key = { "source-${it.providerId}-${it.providerEntryId}" }) { source ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = 6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = source.providerName,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        MetaPill("ID ${source.providerEntryId}")
                    }
                    if (source.attribution.isNotBlank()) {
                        Text(
                            text = source.attribution,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        item(key = "attribution") {
            Spacer(Modifier.height(TeAmoSpacing.md))
            AttributionText(detail.metadataSource)
            Spacer(Modifier.height(TeAmoSpacing.xxl))
        }
    }

    if (showStatusDialog) {
        AlertDialog(
            onDismissRequest = { showStatusDialog = false },
            title = { Text("Library status") },
            text = {
                Column {
                    LibraryStatus.entries.forEach { status ->
                        TextButton(
                            onClick = {
                                showStatusDialog = false
                                onSetStatus(status)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(status.label)
                        }
                    }
                    if (state.entry != null) {
                        TextButton(
                            onClick = {
                                showStatusDialog = false
                                onRemoveFromLibrary()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Remove from library", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStatusDialog = false }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun DetailsHeader(detail: AnimeDetail) {
    val anime = detail.anime
    Column {
        Box(modifier = Modifier.fillMaxWidth().height(170.dp)) {
            PosterImage(
                url = anime.bannerUrl ?: anime.posterUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = 0.dp,
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            colors = listOf(
                                androidx.compose.ui.graphics.Color.Transparent,
                                MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
                            ),
                        ),
                    ),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TeAmoSpacing.screenHorizontal)
                .padding(top = 0.dp),
        ) {
            PosterImage(
                url = anime.posterUrl,
                contentDescription = anime.displayTitle,
                modifier = Modifier.width(112.dp).height(166.dp),
                cornerRadius = 14.dp,
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = anime.displayTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
                if (anime.title.romaji.isNotBlank() && anime.title.romaji != anime.displayTitle) {
                    Text(
                        text = anime.title.romaji,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                anime.title.native?.takeIf { it.isNotBlank() }?.let { nativeTitle ->
                    Text(
                        text = nativeTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    anime.averageScore?.let { MetaPill("Score ${it / 10.0}") }
                    anime.seasonYear?.let { MetaPill(it.toString()) }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    anime.format?.let { MetaPill(formatLabel(it)) }
                    anime.status?.let { MetaPill(statusLabel(it)) }
                }
                anime.episodeCount?.let { count ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (anime.isMovie) "Movie" else "$count episodes",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (detail.episodes.isEmpty() && anime.episodeCount == null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Episode count not provided by the metadata source.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (anime.studios.isNotEmpty()) {
            Text(
                text = "Studio: ${anime.studios.joinToString(", ")}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = 8.dp),
            )
        }
        if (anime.alternativeTitles.isNotEmpty()) {
            Text(
                text = "Also known as: ${anime.alternativeTitles.take(4).joinToString(" • ")}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal),
            )
        }
    }
}

@Composable
private fun DetailsActions(
    state: DetailsUiState,
    detail: AnimeDetail,
    onPlay: (Int) -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenStatus: () -> Unit,
    onLinkLocalFile: (Int) -> Unit,
    onOpenExternal: (String) -> Unit,
) {
    val plan = state.plan
    val primary = plan?.primary
    val entry = state.entry
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal).padding(top = TeAmoSpacing.lg)) {
        val episode = state.targetEpisode
        when (primary) {
            is PlaybackSelection.InApp, is PlaybackSelection.Local -> {
                val resume = state.progress?.episodeNumber == episode && (state.progress?.fraction ?: 0f) > 0f
                val label = when {
                    resume -> "Resume Episode $episode"
                    detail.anime.isMovie -> "Play Movie"
                    else -> "Play Episode $episode"
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TeAmoPrimaryButton(
                        text = label,
                        onClick = { onPlay(episode) },
                        icon = Icons.Rounded.PlayArrow,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = onOpenStatus) {
                        Text(entry?.status?.label ?: "Add to list")
                    }
                }
                Text(
                    text = if (primary is PlaybackSelection.Local) {
                        "Plays from your device or completed download. No network stream is used."
                    } else {
                        "Plays with the authorised in-app source."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            is PlaybackSelection.External -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TeAmoPrimaryButton(
                        text = "Watch on ${primary.providerName}",
                        onClick = { onOpenExternal(primary.url) },
                        icon = Icons.Outlined.OpenInNew,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = onOpenStatus) {
                        Text(entry?.status?.label ?: "Add to list")
                    }
                }
                Text(
                    text = "No authorised in-app source is linked for this episode. Playback opens the official provider outside TeAmoRoll.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            else -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = onOpenStatus, modifier = Modifier.weight(1f)) {
                        Text(entry?.status?.label ?: "Add to list")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = plan?.message
                            ?: "Playback is not available yet. Link a local video file below, or check the official providers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (entry?.favorite == true) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                    contentDescription = null,
                    tint = if (entry?.favorite == true) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(if (entry?.favorite == true) "Favorite" else "Add to favorites")
            }
            if (state.linkedSources.none { it.episodeNumber == state.targetEpisode }) {
                TextButton(onClick = { onLinkLocalFile(state.targetEpisode) }) {
                    Icon(Icons.Outlined.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Link local file")
                }
            }
        }
    }
}

@Composable
private fun LinkedSourceRow(source: PlaybackSource, onRemove: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Episode ${source.episodeNumber} • ${source.title}",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Local file • original kept in place",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Outlined.Delete, contentDescription = "Remove local file link")
            }
        }
    }
}

@Composable
private fun EpisodeRow(
    episode: Episode,
    state: EpisodeWatchState,
    isCurrent: Boolean,
    progressFraction: Float,
    onClick: () -> Unit,
    onLinkLocal: () -> Unit,
) {
    Surface(
        color = if (isCurrent) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(38.dp)
                    .height(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = episode.number.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Episode ${episode.number}" + (episode.title?.let { " • $it" } ?: ""),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (isCurrent && progressFraction > 0f) {
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { progressFraction.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(3.dp)),
                    )
                }
            }
            when (state) {
                EpisodeWatchState.WATCHED -> Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = "Watched",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp),
                )
                EpisodeWatchState.IN_PROGRESS -> Icon(
                    imageVector = Icons.Outlined.PlayCircleOutline,
                    contentDescription = "In progress",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                EpisodeWatchState.UNWATCHED -> Unit
            }
            IconButton(onClick = onLinkLocal) {
                Icon(
                    imageVector = Icons.Outlined.AttachFile,
                    contentDescription = "Link local file for Episode ${episode.number}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RelationRow(relation: AnimeRelation, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = relation.relatedAnimeId != null, onClick = onClick)
            .padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MetaPill(relationLabel(relation.relationType))
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = relation.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                relation.format?.let { formatLabel(it) },
                relation.year?.toString(),
            ).joinToString(" • ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun WhereToWatchRow(option: WatchOption, onOpenExternal: (String) -> Unit) {
    val pill = when (option.kind) {
        WatchSourceKind.AUTHORIZED_IN_APP -> "Authorised"
        WatchSourceKind.LOCAL_OR_DOWNLOAD -> "On device"
        WatchSourceKind.OFFICIAL_EXTERNAL -> "Official link"
    }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = 5.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MetaPill(pill)
            Spacer(Modifier.width(8.dp))
            Text(
                text = option.name,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val linkUrl = option.url
            when {
                option.kind == WatchSourceKind.LOCAL_OR_DOWNLOAD -> MetaPill("Ready")
                option.kind == WatchSourceKind.AUTHORIZED_IN_APP -> MetaPill("Available")
                linkUrl != null -> OutlinedButton(onClick = { onOpenExternal(linkUrl) }) {
                    Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open", maxLines = 1)
                }
                else -> Unit
            }
        }
        Text(
            text = option.detail,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

private fun relationLabel(raw: String): String = raw.lowercase()
    .replace('_', ' ')
    .replaceFirstChar { it.uppercase() }
