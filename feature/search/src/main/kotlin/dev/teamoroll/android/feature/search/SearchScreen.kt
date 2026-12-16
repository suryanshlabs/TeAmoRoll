package dev.teamoroll.android.feature.search

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.teamoroll.android.core.designsystem.component.AnimeGridCard
import dev.teamoroll.android.core.designsystem.component.EmptyState
import dev.teamoroll.android.core.designsystem.component.ErrorState
import dev.teamoroll.android.core.designsystem.component.LoadingState
import dev.teamoroll.android.core.designsystem.component.TeAmoPrimaryButton
import dev.teamoroll.android.core.designsystem.theme.TeAmoSpacing
import dev.teamoroll.android.domain.catalog.CatalogFormat
import dev.teamoroll.android.domain.catalog.CatalogSort
import java.util.Calendar

@Composable
fun SearchRoute(
    onAnimeClick: (Long) -> Unit,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SearchScreen(
        state = state,
        onQueryChange = viewModel::onQueryChange,
        onSubmit = viewModel::submitSearch,
        onSuggestionClick = viewModel::applySuggestion,
        onToggleGenre = viewModel::toggleGenre,
        onFormatChange = viewModel::setFormat,
        onYearChange = viewModel::setYear,
        onSortChange = viewModel::setSort,
        onSourceChange = viewModel::setSource,
        onClearFilters = viewModel::clearFilters,
        onRetry = viewModel::retry,
        onLoadMore = viewModel::loadNextPage,
        onAnimeClick = onAnimeClick,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    state: SearchUiState,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onSuggestionClick: (String) -> Unit,
    onToggleGenre: (String) -> Unit,
    onFormatChange: (CatalogFormat) -> Unit,
    onYearChange: (Int?) -> Unit,
    onSortChange: (CatalogSort) -> Unit,
    onSourceChange: (String?) -> Unit,
    onClearFilters: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onAnimeClick: (Long) -> Unit,
) {
    var showGenreSheet by remember { mutableStateOf(false) }
    var formatExpanded by remember { mutableStateOf(false) }
    var yearExpanded by remember { mutableStateOf(false) }
    var sortExpanded by remember { mutableStateOf(false) }
    var sourceExpanded by remember { mutableStateOf(false) }
    val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val years = remember(currentYear) { ((currentYear + 1) downTo 1970).toList() }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = state.query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = TeAmoSpacing.sm),
            placeholder = { Text("Search anime") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
        )

        if (state.suggestions.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = TeAmoSpacing.screenHorizontal),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.suggestions.size, key = { "s-${state.suggestions[it]}" }) { index ->
                    val suggestion = state.suggestions[index]
                    SuggestionChip(
                        onClick = { onSuggestionClick(suggestion) },
                        label = { Text(suggestion) },
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = TeAmoSpacing.screenHorizontal),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box {
                FilterChip(
                    selected = state.selectedSourceId != null,
                    onClick = { sourceExpanded = true },
                    label = { Text(state.selectedSourceLabel) },
                )
                DropdownMenu(expanded = sourceExpanded, onDismissRequest = { sourceExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("All Libraries") },
                        onClick = {
                            sourceExpanded = false
                            onSourceChange(null)
                        },
                    )
                    state.providers.forEach { provider ->
                        DropdownMenuItem(
                            text = { Text(provider.displayName) },
                            onClick = {
                                sourceExpanded = false
                                onSourceChange(provider.id)
                            },
                        )
                    }
                }
            }

            FilterChip(
                selected = state.selectedGenres.isNotEmpty(),
                onClick = { showGenreSheet = true },
                label = {
                    Text(
                        if (state.selectedGenres.isEmpty()) "Genres"
                        else "Genres (${state.selectedGenres.size})",
                    )
                },
            )

            Box {
                FilterChip(
                    selected = state.format != CatalogFormat.ANY,
                    onClick = { formatExpanded = true },
                    label = { Text(state.format.label) },
                )
                DropdownMenu(expanded = formatExpanded, onDismissRequest = { formatExpanded = false }) {
                    CatalogFormat.entries.forEach { format ->
                        DropdownMenuItem(
                            text = { Text(format.label) },
                            onClick = {
                                formatExpanded = false
                                onFormatChange(format)
                            },
                        )
                    }
                }
            }

            Box {
                FilterChip(
                    selected = state.year != null,
                    onClick = { yearExpanded = true },
                    label = { Text(state.year?.toString() ?: "Any year") },
                )
                DropdownMenu(expanded = yearExpanded, onDismissRequest = { yearExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("Any year") },
                        onClick = {
                            yearExpanded = false
                            onYearChange(null)
                        },
                    )
                    years.forEach { year ->
                        DropdownMenuItem(
                            text = { Text(year.toString()) },
                            onClick = {
                                yearExpanded = false
                                onYearChange(year)
                            },
                        )
                    }
                }
            }

            Box {
                FilterChip(
                    selected = state.sort != CatalogSort.RELEVANCE,
                    onClick = { sortExpanded = true },
                    label = { Text(state.sort.label) },
                )
                DropdownMenu(expanded = sortExpanded, onDismissRequest = { sortExpanded = false }) {
                    CatalogSort.entries.forEach { sort ->
                        DropdownMenuItem(
                            text = { Text(sort.label) },
                            onClick = {
                                sortExpanded = false
                                onSortChange(sort)
                            },
                        )
                    }
                }
            }

            if (state.hasActiveFilters) {
                TextButton(onClick = onClearFilters) { Text("Clear") }
            }
        }

        if (state.providerErrors.isNotEmpty() && state.results.isNotEmpty()) {
            val names = state.providerErrors.keys.joinToString(", ") { id ->
                state.providers.firstOrNull { it.id == id }?.displayName ?: id
            }
            Text(
                text = "Some libraries did not respond: $names. Showing results from the others.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = 4.dp),
            )
        }

        when {
            state.loading && state.results.isEmpty() -> LoadingState(message = "Searching…", modifier = Modifier.fillMaxSize())
            state.error != null && state.results.isEmpty() -> ErrorState(
                message = state.error,
                onRetry = onRetry,
                modifier = Modifier.fillMaxSize(),
            )
            state.results.isEmpty() && state.hasSearched -> EmptyState(
                title = "No results",
                message = "Try a different title, or remove some filters.",
                modifier = Modifier.fillMaxSize(),
                actionLabel = if (state.hasActiveFilters) "Clear filters" else null,
                onAction = if (state.hasActiveFilters) onClearFilters else null,
            )
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize().padding(top = 4.dp),
                contentPadding = PaddingValues(
                    start = TeAmoSpacing.screenHorizontal,
                    end = TeAmoSpacing.screenHorizontal,
                    top = 8.dp,
                    bottom = TeAmoSpacing.xxl,
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(state.results, key = { it.id }) { anime ->
                    AnimeGridCard(anime = anime, onClick = { onAnimeClick(anime.id) })
                }
                if (state.loadingMore) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        LoadingState(message = "Loading more…")
                    }
                } else if (state.hasNextPage) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                            TeAmoPrimaryButton(text = "Load more", onClick = onLoadMore)
                        }
                    }
                } else if (state.results.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = "End of results",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(8.dp),
                        )
                    }
                }
            }
        }
    }

    if (showGenreSheet) {
        ModalBottomSheet(onDismissRequest = { showGenreSheet = false }) {
            GenrePicker(
                genres = state.genres,
                selected = state.selectedGenres,
                onToggle = onToggleGenre,
                onDone = { showGenreSheet = false },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenrePicker(
    genres: List<String>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    onDone: () -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = TeAmoSpacing.sm)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(
                text = "Genres",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDone) { Text("Done") }
        }
        Spacer(Modifier.height(8.dp))
        if (genres.isEmpty()) {
            Text(
                text = "Genres are not available right now.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                genres.forEach { genre ->
                    FilterChip(
                        selected = genre in selected,
                        onClick = { onToggle(genre) },
                        label = { Text(genre) },
                    )
                }
            }
        }
        Spacer(Modifier.height(TeAmoSpacing.xxl))
    }
}
