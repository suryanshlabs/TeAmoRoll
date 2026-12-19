package dev.teamoroll.android.feature.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.BrightnessHigh
import androidx.compose.material.icons.outlined.BrightnessLow
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.VerticalAlignTop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.runtime.DisposableEffect
import coil.compose.AsyncImage
import coil.request.ImageRequest
import dev.teamoroll.android.core.designsystem.theme.TeAmoSpacing

/** Reading modes for the chapter reader. */
enum class ReadingMode {
    /** One page at a time, left-to-right. */
    PagedLTR,
    /** One page at a time, right-to-left (scrolls opposite). */
    PagedRTL,
    /** Continuous vertical scroll (webtoon style). */
    VerticalContinuous,
}

/** Background options for the reader. */
enum class ReaderBackground {
    BLACK,
    WHITE,
    GREY,
}

/** Full-featured chapter reader with paged and vertical modes, tap zones, zoom, and settings. */
@Composable
fun ChapterReaderScreen(
    title: String,
    pages: List<String>,
    onBack: () -> Unit,
    onOpenWeb: (String) -> Unit,
) {
    val context = LocalContext.current
    var mode by rememberSaveable { mutableStateOf<ReadingMode>(ReadingMode.PagedLTR) }
    var background by rememberSaveable { mutableStateOf<ReaderBackground>(ReaderBackground.BLACK) }
    var keepScreenOn by rememberSaveable { mutableStateOf(true) }
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    var panOffset by rememberSaveable { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var currentPageIndex by rememberSaveable { mutableIntStateOf(0) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Keep screen on if requested.
    DisposableEffect(keepScreenOn, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val activity = context as? android.app.Activity
                if (activity != null) {
                    activity.window.addFlags(
                        if (keepScreenOn) {
                            android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                        } else {
                            0
                        }
                    )
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            val activity = context as? android.app.Activity
            activity?.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(backgroundColor(background))) {
        // Top bar.
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row {
                IconButton(onClick = { showSettings = true }) {
                    Icon(Icons.Outlined.LightMode, contentDescription = "Reader settings")
                }
                TextButton(onClick = { currentPageIndex = (currentPageIndex - 1).coerceAtLeast(0) }) {
                    Text("◀")
                }
                TextButton(onClick = {
                    currentPageIndex = (currentPageIndex + 1).coerceAtMost(pages.size - 1)
                }) {
                    Text("▶")
                }
            }
        }

        // Page indicator.
        Text(
            text = if (pages.isEmpty()) "No pages" else "${currentPageIndex + 1} / ${pages.size}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = 2.dp),
            textAlign = TextAlign.Center,
        )

        // Reader content.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = TeAmoSpacing.screenHorizontal)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { offset ->
                            val width = size.width
                            val zone = when {
                                offset.x < width * 0.3f -> TapDirection.Left
                                offset.x > width * 0.7f -> TapDirection.Right
                                else -> TapDirection.Center
                            }
                            when (zone) {
                                TapDirection.Left -> {
                                    if (mode == ReadingMode.PagedRTL) {
                                        currentPageIndex = (currentPageIndex + 1).coerceAtMost(pages.size - 1)
                                    } else {
                                        currentPageIndex = (currentPageIndex - 1).coerceAtLeast(0)
                                    }
                                }
                                TapDirection.Right -> {
                                    if (mode == ReadingMode.PagedRTL) {
                                        currentPageIndex = (currentPageIndex - 1).coerceAtLeast(0)
                                    } else {
                                        currentPageIndex = (currentPageIndex + 1).coerceAtMost(pages.size - 1)
                                    }
                                }
                                TapDirection.Center -> {
                                    zoom = if (zoom > 1.1f) 1f else 2.5f
                                }
                            }
                        },
                    )
                }
                .then(
                    if (zoom > 1f) {
                        Modifier
                            .graphicsLayer {
                                scaleX = zoom
                                scaleY = zoom
                                translationX = panOffset.x
                                translationY = panOffset.y
                            }
                            .pointerInput(Unit) {
                                detectTransformGestures { _, pan, zoomDelta, _ ->
                                    val newZoom = (zoom * zoomDelta).coerceIn(1f, 4f)
                                    val delta = (newZoom - zoom) * 0.5f
                                    zoom = newZoom
                                    panOffset = androidx.compose.ui.geometry.Offset(
                                        panOffset.x + pan.x * (1f + delta),
                                        panOffset.y + pan.y * (1f + delta),
                                    )
                                }
                            }
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center,
        ) {
            when {
                pages.isEmpty() -> {
                    Box(modifier = Modifier.align(Alignment.Center)) {
                        Text("No pages to display", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                mode == ReadingMode.VerticalContinuous -> {
                    // Vertical continuous: all pages in a tall column, scroll freely.
                    val listState = rememberLazyListState()
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        items(pages, key = { it }) { page ->
                            renderPage(page, background)
                        }
                    }
                }
                else -> {
                    // Paged mode: show one page, fill the width.
                    renderPage(
                        pages.getOrElse(currentPageIndex) { return@Box },
                        background,
                    )
                }
            }
        }

        // Bottom bar: mode selector.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = TeAmoSpacing.screenHorizontal, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row {
                TextButton(onClick = { mode = ReadingMode.PagedLTR }) {
                    Icon(Icons.Outlined.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Paged LTR")
                }
                TextButton(onClick = { mode = ReadingMode.PagedRTL }) {
                    Icon(Icons.Outlined.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Paged RTL")
                }
                TextButton(onClick = { mode = ReadingMode.VerticalContinuous }) {
                    Icon(Icons.Outlined.VerticalAlignTop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Vertical")
                }
            }
            Text(
                "Tap left/right to turn page · tap center to zoom",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    // Settings dropdown menu.
    if (showSettings) {
        DropdownMenu(
            expanded = true,
            onDismissRequest = { showSettings = false },
        ) {
            DropdownMenuItem(
                text = { Text("Keep screen on") },
                onClick = {
                    keepScreenOn = !keepScreenOn
                    showSettings = false
                },
                leadingIcon = {
                    Icon(
                        if (keepScreenOn) Icons.Outlined.Verified else Icons.Outlined.Person,
                        contentDescription = null,
                    )
                },
            )
            DropdownMenuItem(
                text = { Text("Background: ${background.name.lowercase().replaceFirstChar { it.uppercase() }}") },
                onClick = {
                    background = background.let {
                        when (it) {
                            ReaderBackground.BLACK -> ReaderBackground.WHITE
                            ReaderBackground.WHITE -> ReaderBackground.GREY
                            ReaderBackground.GREY -> ReaderBackground.BLACK
                        }
                    }
                    showSettings = false
                },
                leadingIcon = {
                    Icon(
                        Icons.Outlined.LightMode,
                        contentDescription = null,
                    )
                },
            )
        }
    }
}

private fun backgroundColor(bg: ReaderBackground): Color = when (bg) {
    ReaderBackground.BLACK -> Color.Black
    ReaderBackground.WHITE -> Color.White
    ReaderBackground.GREY -> Color(0xFF1A1A1A)
}

@Composable
private fun renderPage(
    page: String,
    background: ReaderBackground,
) {
    val isImage = page.substringBefore('?').lowercase().let {
        it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".png") ||
            it.endsWith(".webp") || it.endsWith(".gif")
    }
    if (isImage) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(page)
                .crossfade(true)
                .build(),
            contentDescription = "Page",
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .fillMaxWidth()
                .background(backgroundColor(background)),
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TeAmoSpacing.screenHorizontal)
                .background(backgroundColor(background)),
        ) {
            Text(
                "This page is a web reader page.",
                style = MaterialTheme.typography.bodySmall,
            )
            TextButton(
                onClick = { /* caller handles via onOpenWeb */ },
            ) {
                Text("Open in browser reader")
            }
        }
    }
}

private enum class TapDirection {
    Left, Right, Center,
}
