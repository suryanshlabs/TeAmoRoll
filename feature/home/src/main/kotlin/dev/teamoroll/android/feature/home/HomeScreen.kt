package dev.teamoroll.android.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.teamoroll.android.core.designsystem.component.AnimePosterCard
import dev.teamoroll.android.core.designsystem.component.BrandLogo
import dev.teamoroll.android.core.designsystem.component.AttributionText
import dev.teamoroll.android.core.designsystem.component.EmptyState
import dev.teamoroll.android.core.designsystem.component.ErrorState
import dev.teamoroll.android.core.designsystem.component.LoadingState
import dev.teamoroll.android.core.designsystem.component.PosterImage
import dev.teamoroll.android.core.designsystem.component.ScoreBadge
import dev.teamoroll.android.core.designsystem.component.SectionHeader
import dev.teamoroll.android.core.designsystem.theme.TeAmoSpacing
import dev.teamoroll.android.core.model.Anime
import dev.teamoroll.android.core.model.ContinueWatching
import dev.teamoroll.android.core.model.Genre

@Composable
fun HomeRoute(
    onAnimeClick: (Long) -> Unit,
    onContinueClick: (Long, Int) -> Unit,
    onGenreClick: (String) -> Unit,
    onSearchAll: (String) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HomeScreen(
        state = state,
        onAnimeClick = onAnimeClick,
        onContinueClick = onContinueClick,
        onGenreClick = onGenreClick,
        onSearchAll = onSearchAll,
        onRefresh = viewModel::refresh,
    )
}

@Composable
fun HomeScreen(
    state: HomeUiState,
    onAnimeClick: (Long) -> Unit,
    onContinueClick: (Long, Int) -> Unit,
    onGenreClick: (String) -> Unit,
    onSearchAll: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item(key = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = TeAmoSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BrandLogo(size = 44.dp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "TeAmoRoll",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = "Anime discovery. One personal library.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onRefresh, enabled = !state.refreshing) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh home",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (state.refreshing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 2.dp))
            }
        }

        val content = state.content
        if (content == null) {
            if (state.loading) {
                item(key = "loading") { LoadingState(message = "Loading anime…") }
            } else if (state.error != null) {
                item(key = "error") { ErrorState(message = state.error, onRetry = onRefresh) }
            }
            return@LazyColumn
        }

        if (content.fromCache) {
            item(key = "offline") {
                Text(
                    text = "Showing saved metadata. Connect to the internet to refresh.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = 8.dp),
                )
            }
        }

        if (state.continueWatching.isNotEmpty()) {
            item(key = "continue-header") {
                SectionHeader(
                    title = "Continue Watching",
                    modifier = Modifier.padding(top = TeAmoSpacing.lg),
                )
            }
            item(key = "continue-row") {
                LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = TeAmoSpacing.screenHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(state.continueWatching, key = { it.anime.id }) { item ->
                        ContinueWatchingCard(
                            item = item,
                            onClick = { onContinueClick(item.anime.id, item.episodeNumber) },
                        )
                    }
                }
            }
        }

        if (content.featured.isNotEmpty()) {
            item(key = "featured-header") {
                SectionHeader(
                    title = "Featured",
                    subtitle = "Top rated in your libraries",
                    modifier = Modifier.padding(top = TeAmoSpacing.lg),
                )
            }
            item(key = "featured-row") {
                LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = TeAmoSpacing.screenHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(content.featured, key = { "f-${it.id}" }) { anime ->
                        FeaturedCard(anime = anime, onClick = { onAnimeClick(anime.id) })
                    }
                }
            }
        }

        animeRow(
            keyPrefix = "trending",
            title = "Trending",
            subtitle = "What people watch now",
            items = content.trending,
            onAnimeClick = onAnimeClick,
        )
        animeRow(
            keyPrefix = "popular",
            title = "Popular",
            subtitle = "Most popular anime",
            items = content.popular,
            onAnimeClick = onAnimeClick,
        )
        animeRow(
            keyPrefix = "recent",
            title = "Recently Added",
            subtitle = "Newest releases",
            items = content.recent,
            onAnimeClick = onAnimeClick,
        )

        if (content.genres.isNotEmpty()) {
            item(key = "genres-header") {
                SectionHeader(
                    title = "Genres",
                    actionLabel = "Browse all",
                    onAction = { onSearchAll("") },
                    modifier = Modifier.padding(top = TeAmoSpacing.lg),
                )
            }
            item(key = "genres-row") {
                LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = TeAmoSpacing.screenHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(content.genres.take(20), key = { "g-${it.name}" }) { genre ->
                        GenrePill(genre = genre, onClick = { onGenreClick(genre.name) })
                    }
                }
            }
        }

        if (content.featured.isEmpty() && content.trending.isEmpty() && content.popular.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    title = "No anime yet",
                    message = "Pull refresh to load the catalogue from the metadata service.",
                    actionLabel = "Refresh",
                    onAction = onRefresh,
                )
            }
        }

        item(key = "attribution") {
            Spacer(Modifier.height(TeAmoSpacing.lg))
            AttributionText(content.metadataSource)
            Spacer(Modifier.height(TeAmoSpacing.xl))
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.animeRow(
    keyPrefix: String,
    title: String,
    subtitle: String,
    items: List<Anime>,
    onAnimeClick: (Long) -> Unit,
) {
    if (items.isEmpty()) return
    item(key = "$keyPrefix-header") {
        SectionHeader(
            title = title,
            subtitle = subtitle,
            modifier = Modifier.padding(top = TeAmoSpacing.lg),
        )
    }
    item(key = "$keyPrefix-row") {
        LazyRow(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = TeAmoSpacing.screenHorizontal),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items, key = { "$keyPrefix-${it.id}" }) { anime ->
                AnimePosterCard(anime = anime, onClick = { onAnimeClick(anime.id) })
            }
        }
    }
}

@Composable
private fun FeaturedCard(anime: Anime, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(270.dp)
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
    ) {
        PosterImage(
            url = anime.bannerUrl ?: anime.posterUrl,
            contentDescription = anime.displayTitle,
            modifier = Modifier.fillMaxSize(),
            cornerRadius = 18.dp,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color(0xE60B0D12)),
                        startY = 60f,
                    ),
                ),
        )
        ScoreBadge(anime.averageScore, Modifier.align(Alignment.TopEnd).padding(8.dp))
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp),
        ) {
            Text(
                text = anime.displayTitle,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                anime.seasonYear?.toString(),
                anime.format?.replace('_', ' '),
                anime.genres.firstOrNull(),
            ).joinToString(" • ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.8f),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ContinueWatchingCard(item: ContinueWatching, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.width(228.dp),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PosterImage(
                    url = item.anime.posterUrl,
                    contentDescription = item.anime.displayTitle,
                    modifier = Modifier.width(54.dp).height(78.dp),
                    cornerRadius = 10.dp,
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.anime.displayTitle,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Episode ${item.episodeNumber}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { item.fraction.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)),
            )
        }
    }
}

@Composable
private fun GenrePill(genre: Genre, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Text(
            text = genre.name,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}
