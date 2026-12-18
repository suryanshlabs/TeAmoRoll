package dev.teamoroll.android.feature.web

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.teamoroll.android.core.designsystem.component.EmptyState
import dev.teamoroll.android.core.designsystem.component.ErrorState
import dev.teamoroll.android.core.designsystem.theme.TeAmoSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebDirectoryRoute(
    onBack: () -> Unit,
    onOpenBrowser: (String) -> Unit,
    onOpenExternal: (String) -> Unit,
) {
    val state = remember {
        WebUiState()
    }
    WebDirectoryScreen(
        state = state,
        onBack = onBack,
        onOpenBrowser = onOpenBrowser,
        onOpenExternal = onOpenExternal,
        onToggleBookmark = { },
        onRefresh = { },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WebDirectoryScreen(
    state: WebUiState,
    onBack: () -> Unit,
    onOpenBrowser: (String) -> Unit,
    onOpenExternal: (String) -> Unit,
    onToggleBookmark: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Websites", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                ),
                actions = {
                    IconButton(onClick = onRefresh, enabled = state.refreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(8.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                },
            )
        },
    ) { padding ->
        when {
            state.loading && state.sites.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            state.error != null && state.sites.isEmpty() -> {
                ErrorState(
                    message = state.error,
                    onRetry = onRefresh,
                    retryLabel = "Retry",
                    modifier = Modifier.padding(padding),
                )
            }
            state.sites.isEmpty() -> {
                EmptyState(
                    title = "No websites yet",
                    message = "Add a website to get started.",
                    actionLabel = "Add website",
                    onAction = { },
                    modifier = Modifier.padding(padding),
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(bottom = TeAmoSpacing.xxl),
                    verticalArrangement = Arrangement.spacedBy(TeAmoSpacing.sm),
                ) {
                    item(key = "header") {
                        Text(
                            "Directory",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = TeAmoSpacing.sm),
                        )
                    }
                    items(state.sites, key = { it.id }) { site ->
                        WebSiteCard(
                            site = site,
                            onOpenBrowser = { onOpenBrowser(site.url) },
                            onOpenExternal = { onOpenExternal(site.url) },
                            onToggleBookmark = { onToggleBookmark(site.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WebSiteCard(
    site: WebSite,
    onOpenBrowser: () -> Unit,
    onOpenExternal: () -> Unit,
    onToggleBookmark: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenBrowser)
            .padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = TeAmoSpacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Outlined.Link,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(TeAmoSpacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    site.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    site.url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (site.isBookmarked) {
                IconButton(onClick = onToggleBookmark) {
                    Icon(
                        Icons.Outlined.Favorite,
                        contentDescription = "Bookmark",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            } else {
                IconButton(onClick = onToggleBookmark) {
                    Icon(
                        Icons.Outlined.FavoriteBorder,
                        contentDescription = "Bookmark",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onOpenExternal) {
                Icon(
                    Icons.Outlined.OpenInBrowser,
                    contentDescription = "Open externally",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (site.description.isNotBlank()) {
            Spacer(Modifier.height(TeAmoSpacing.xs))
            Text(
                site.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (site.isUserAdded) {
            Spacer(Modifier.height(TeAmoSpacing.xs))
            Text(
                "Added by you",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
            )
        }
    }
}
