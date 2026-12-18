package dev.teamoroll.android.feature.discover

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
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import dev.teamoroll.android.core.designsystem.component.MetaPill
import dev.teamoroll.android.core.designsystem.theme.TeAmoSpacing

/** Category page: the sources of one content category, loaded from installed extensions. */
@Composable
fun CategorySourcesRoute(
    onBack: () -> Unit,
    onOpenSource: (sourceId: String, categoryId: String) -> Unit,
    onOpenExtensions: () -> Unit,
    viewModel: CategorySourcesViewModel = hiltViewModel(),
) {
    val sources by viewModel.sources.collectAsStateWithLifecycle()
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(viewModel.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = onOpenExtensions) { Text("Extensions") }
        }
        if (sources.isEmpty()) {
            Column(modifier = Modifier.padding(TeAmoSpacing.screenHorizontal)) {
                Text(
                    text = "No source in ${viewModel.title} yet.",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Install an extension that provides ${viewModel.title}. Settings → Extensions → TeAmo Core → Install. " +
                        "Sources appear here immediately after install.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = onOpenExtensions) { Text("Open extensions") }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = TeAmoSpacing.xxl),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(sources, key = { it.id }) { source ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = TeAmoSpacing.screenHorizontal)
                            .clickable { onOpenSource(source.id, viewModel.routeCategoryId) },
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(source.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Language: ${source.lang.ifBlank { "–" }} · version ${source.versionId} · ${source.extensionPackageId}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            MetaPill("Installed")
                        }
                    }
                }
            }
        }
    }
}

/** Browse one source: popular/search list, details, chapters/episodes, pages/stream. */
@Composable
fun SourceBrowseRoute(
    onBack: () -> Unit,
    onPlay: (url: String, title: String) -> Unit,
    onOpenWeb: (url: String) -> Unit,
    viewModel: SourceBrowseViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    if (state.readerOpen) {
        ChapterReaderScreen(
            title = "${state.detailsTitle ?: state.sourceName} · ${state.pages.size} page(s)",
            pages = state.pages,
            onBack = viewModel::closeReader,
            onOpenWeb = onOpenWeb,
        )
        return
    }
    SourceBrowseScreen(
        state = state,
        onBack = onBack,
        onSearch = viewModel::search,
        onItemClick = viewModel::openItem,
        onChapterClick = { chapter -> viewModel.openChapter(chapter, onPlay, onOpenWeb) },
        onChapterWeb = { chapter -> viewModel.openChapterInWeb(chapter, onOpenWeb) },
        onOpenWebMessage = { url -> viewModel.clearMessage().also { onOpenWeb(url) } },
        onReloadPopular = viewModel::loadPopular,
    )
}

@Composable
private fun SourceBrowseScreen(
    state: SourceBrowseUiState,
    onBack: () -> Unit,
    onSearch: (String) -> Unit,
    onItemClick: (SourceListItem) -> Unit,
    onChapterClick: (SourceChapter) -> Unit,
    onChapterWeb: (SourceChapter) -> Unit,
    onOpenWebMessage: (String) -> Unit,
    onReloadPopular: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = state.sourceName.ifBlank { "Source" },
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onReloadPopular) { Text("Popular") }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.screenHorizontal),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text("Search this source") },
                shape = RoundedCornerShape(20.dp),
            )
            IconButton(onClick = { onSearch(query) }) {
                Icon(Icons.Rounded.Search, contentDescription = "Search")
            }
        }
        Spacer(Modifier.height(6.dp))
        if (state.loading) {
            Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        state.error?.let { error ->
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = 4.dp),
            )
        }
        state.message?.let { url ->
            Column(modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal)) {
                OutlinedButton(onClick = { onOpenWebMessage(url) }) { Text("Open episode page in WebView") }
            }
        }
        val detailsTitle = state.detailsTitle
        if (detailsTitle != null) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = TeAmoSpacing.xxl),
            ) {
                item(key = "details") {
                    Column(modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!state.detailsCover.isNullOrBlank()) {
                                AsyncImage(
                                    model = state.detailsCover,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.width(72.dp).height(100.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(detailsTitle, style = MaterialTheme.typography.titleMedium)
                                state.detailsDescription?.takeIf { it.isNotBlank() }?.let { description ->
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 5,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Chapters / episodes (${state.chapters.size})",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
                items(state.chapters, key = { it.id }) { chapter ->
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onChapterClick(chapter) }
                                .padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(chapter.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            if (chapter.url.isNotBlank()) {
                                TextButton(onClick = { onChapterWeb(chapter) }) { Text("Web") }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = TeAmoSpacing.xxl),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(state.items, key = { it.id }) { item ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = TeAmoSpacing.screenHorizontal)
                            .clickable { onItemClick(item) },
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (item.cover.isNotBlank()) {
                                AsyncImage(
                                    model = item.cover,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.width(56.dp).height(78.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                            }
                            Text(item.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChapterReaderScreen(
    title: String,
    pages: List<String>,
    onBack: () -> Unit,
    onOpenWeb: (String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = TeAmoSpacing.xxl),
        ) {
            items(pages, key = { it }) { page ->
                val isImage = page.substringBefore('?').lowercase().let {
                    it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".png") ||
                        it.endsWith(".webp") || it.endsWith(".gif")
                }
                if (isImage) {
                    AsyncImage(
                        model = page,
                        contentDescription = "Page",
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Column(modifier = Modifier.padding(TeAmoSpacing.screenHorizontal)) {
                        Text("This page is a web reader page.", style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = { onOpenWeb(page) }) { Text("Open in browser reader") }
                    }
                }
            }
        }
    }
}
