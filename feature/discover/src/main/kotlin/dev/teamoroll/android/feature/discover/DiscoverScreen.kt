package dev.teamoroll.android.feature.discover

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Web
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.teamoroll.android.core.designsystem.component.AnimePosterCard
import dev.teamoroll.android.core.designsystem.component.BrandLogo
import dev.teamoroll.android.core.designsystem.component.EmptyState
import dev.teamoroll.android.core.designsystem.component.ErrorState
import dev.teamoroll.android.core.designsystem.component.LoadingState
import dev.teamoroll.android.core.designsystem.component.PosterImage
import dev.teamoroll.android.core.designsystem.theme.TeAmoSpacing
import dev.teamoroll.android.core.navigation.TeAmoDestinations
import dev.teamoroll.android.core.model.Anime
import dev.teamoroll.android.core.model.HomeContent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverRoute(
    onSearchQuery: (String) -> Unit,
    onCategoryClick: (String) -> Unit,
    onAnimeClick: (Long) -> Unit,
    onSearchAll: (String) -> Unit,
    viewModel: DiscoverViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    DiscoverScreen(
        state = state,
        onSearchQuery = onSearchQuery,
        onCategoryClick = onCategoryClick,
        onAnimeClick = onAnimeClick,
        onSearchAll = onSearchAll,
        onRefresh = viewModel::refresh,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    state: DiscoverUiState,
    onSearchQuery: (String) -> Unit,
    onCategoryClick: (String) -> Unit,
    onAnimeClick: (Long) -> Unit,
    onSearchAll: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    var searchValue by remember { mutableStateOf("") }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BrandLogo(size = 36.dp)
                        Spacer(Modifier.width(TeAmoSpacing.sm))
                        Text(
                            "Discover",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
                actions = {
                    IconButton(onClick = onRefresh, enabled = state.refreshing) {
                        Icon(
                            Icons.Outlined.Search,
                            contentDescription = "Refresh discover",
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                value = searchValue,
                onValueChange = { newQuery: String -> searchValue = newQuery },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = TeAmoSpacing.sm),
                singleLine = true,
            )

            Text(
                "Browse by",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = TeAmoSpacing.sm),
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = TeAmoSpacing.screenHorizontal),
                horizontalArrangement = Arrangement.spacedBy(TeAmoSpacing.sm),
                modifier = Modifier.padding(bottom = TeAmoSpacing.sm),
            ) {
                items(DiscoverCategories.entries) { category ->
                    FilterChip(
                        selected = false,
                        onClick = { onCategoryClick(category.route) },
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    category.icon,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 6.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Text(category.label)
                            }
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            borderColor = MaterialTheme.colorScheme.outline,
                            enabled = true,
                            selected = false,
                        ),
                    )
                }
            }

            when {
                state.loading && state.content == null -> {
                    LoadingState(message = "Loading discover…")
                }
                state.error != null && state.content == null -> {
                    ErrorState(
                        message = state.error,
                        onRetry = onRefresh,
                        retryLabel = "Refresh",
                    )
                }
                state.content != null -> {
                    DiscoverContent(
                        content = state.content!!,
                        onAnimeClick = onAnimeClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun DiscoverContent(
    content: HomeContent,
    onAnimeClick: (Long) -> Unit,
) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        if (content.featured.isNotEmpty()) {
            item(key = "featured-header") {
                SectionHeader(
                    title = "Featured",
                    subtitle = "Top rated picks",
                    modifier = Modifier.padding(top = TeAmoSpacing.lg),
                )
            }
            item(key = "featured-row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = TeAmoSpacing.screenHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(TeAmoSpacing.sm),
                ) {
                    items(content.featured, key = { anime -> "f-${anime.id}" }) { anime ->
                        FeaturedCard(anime = anime, onClick = { onAnimeClick(anime.id) })
                    }
                }
            }
        }

        if (content.trending.isNotEmpty()) {
            item(key = "trending-header") {
                SectionHeader(
                    title = "Trending",
                    subtitle = "What people watch now",
                    modifier = Modifier.padding(top = TeAmoSpacing.lg),
                )
            }
            item(key = "trending-row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = TeAmoSpacing.screenHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(TeAmoSpacing.sm),
                ) {
                    items(content.trending, key = { anime -> "t-${anime.id}" }) { anime ->
                        AnimePosterCard(anime = anime, onClick = { onAnimeClick(anime.id) })
                    }
                }
            }
        }

        if (content.popular.isNotEmpty()) {
            item(key = "popular-header") {
                SectionHeader(
                    title = "Popular",
                    subtitle = "Most popular",
                    modifier = Modifier.padding(top = TeAmoSpacing.lg),
                )
            }
            item(key = "popular-row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = TeAmoSpacing.screenHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(TeAmoSpacing.sm),
                ) {
                    items(content.popular, key = { anime -> "p-${anime.id}" }) { anime ->
                        AnimePosterCard(anime = anime, onClick = { onAnimeClick(anime.id) })
                    }
                }
            }
        }

        if (content.recent.isNotEmpty()) {
            item(key = "recent-header") {
                SectionHeader(
                    title = "Recently Added",
                    subtitle = "Newest releases",
                    modifier = Modifier.padding(top = TeAmoSpacing.lg),
                )
            }
            item(key = "recent-row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = TeAmoSpacing.screenHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(TeAmoSpacing.sm),
                ) {
                    items(content.recent, key = { anime -> "r-${anime.id}" }) { anime ->
                        AnimePosterCard(anime = anime, onClick = { onAnimeClick(anime.id) })
                    }
                }
            }
        }

        if (content.genres.isNotEmpty()) {
                            item(key = "genres-header") {
                SectionHeader(
                    title = "Genres",
                    subtitle = null,
                    modifier = Modifier.padding(top = TeAmoSpacing.lg),
                )
            }
            item(key = "genres-row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = TeAmoSpacing.screenHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(TeAmoSpacing.sm),
                ) {
                    items(content.genres.take(20), key = { genre -> "g-${genre.name}" }) { genre ->
                        FilterChip(
                            selected = false,
                            onClick = { },
                            label = { Text(genre.name) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                            ),
                        )
                    }
                }
            }
        }

        if (content.featured.isEmpty() && content.trending.isEmpty() && content.popular.isEmpty() && content.recent.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    title = "Nothing here yet",
                    message = "Pull refresh to load content.",
                    actionLabel = "Refresh",
                    onAction = { },
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FeaturedCard(anime: Anime, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(240.dp)
            .clickable(onClick = onClick),
    ) {
        PosterImage(
            url = anime.bannerUrl ?: anime.posterUrl,
            contentDescription = anime.displayTitle,
            modifier = Modifier.fillMaxWidth().height(135.dp),
            cornerRadius = 16.dp,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0xE60B0D12),
                        ),
                        startY = 60f,
                    ),
                ),
        )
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
                anime.format?.let { dev.teamoroll.android.core.designsystem.component.formatLabel(it) },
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

private enum class DiscoverCategories(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    WATCH(TeAmoDestinations.CATEGORY_WATCH, "Anime (Scraper)", Icons.Outlined.Phone),
    READ(TeAmoDestinations.CATEGORY_READ, "Read", Icons.Outlined.MenuBook),
    MANGA(TeAmoDestinations.CATEGORY_MANGA, "Manga", Icons.Outlined.MenuBook),
    MANHWA(TeAmoDestinations.CATEGORY_MANHWA, "Manhwa", Icons.Outlined.MenuBook),
    MANHWA_18(TeAmoDestinations.CATEGORY_MANHWA_18, "Manhwa 18+", Icons.Outlined.MenuBook),
    MANHUA(TeAmoDestinations.CATEGORY_MANHUA, "Manhua", Icons.Outlined.MenuBook),
    WEBTOON(TeAmoDestinations.CATEGORY_WEBTOON, "Webtoon", Icons.Outlined.PhotoCamera),
    COMICS(TeAmoDestinations.CATEGORY_COMICS, "Comics", Icons.Outlined.MenuBook),
    LIGHT_NOVEL(TeAmoDestinations.CATEGORY_LIGHT_NOVEL, "Light Novel", Icons.Outlined.MenuBook),
    WEB(TeAmoDestinations.CATEGORY_WEB, "Anime (Web)", Icons.Outlined.Web),
    ANIME_SCRAPER(TeAmoDestinations.CATEGORY_ANIME_SCRAPER, "Anime (Scraper)", Icons.Outlined.Phone),
    ANIME_API(TeAmoDestinations.CATEGORY_ANIME_API, "Anime (API)", Icons.Outlined.Phone),
    LIVE_TV(TeAmoDestinations.CATEGORY_LIVE_TV, "Anime (API)", Icons.Outlined.Phone),
    ;

    companion object {
        val entries: List<DiscoverCategories> = values().toList()
    }
}
