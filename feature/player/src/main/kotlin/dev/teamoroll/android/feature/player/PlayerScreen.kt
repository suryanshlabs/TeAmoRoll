package dev.teamoroll.android.feature.player

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Hd
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SpatialAudio
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import dev.teamoroll.android.core.common.Formatters
import dev.teamoroll.android.core.designsystem.component.EmptyState
import dev.teamoroll.android.core.designsystem.component.ErrorState
import dev.teamoroll.android.core.designsystem.component.LoadingState
import dev.teamoroll.android.core.designsystem.component.MetaPill
import dev.teamoroll.android.domain.playback.ExternalLinkValidator
import dev.teamoroll.android.core.model.DownloadStorageType
import dev.teamoroll.android.core.model.FileNames
import dev.teamoroll.android.core.model.PlaybackSource
import dev.teamoroll.android.core.model.PlaybackSourceKind
import dev.teamoroll.android.core.model.SeekInterval
import kotlinx.coroutines.delay

@Composable
fun PlayerRoute(
    onBack: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) viewModel.onStop()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler {
        viewModel.saveProgressNow()
        viewModel.pauseForExit()
        onBack()
    }

    PlayerScreen(
        state = state,
        onBack = {
            viewModel.saveProgressNow()
            viewModel.pauseForExit()
            onBack()
        },
        engine = viewModel.playerEngine,
        onTogglePlay = viewModel::togglePlayPause,
        onReplay = viewModel::replay,
        onSeek = viewModel::seekTo,
        onSeekBy = viewModel::seekBy,
        onNext = viewModel::playNext,
        onPrevious = viewModel::playPrevious,
        onSpeedChange = viewModel::setSpeed,
        onSelectQuality = viewModel::selectQuality,
        onSelectAudio = viewModel::selectAudio,
        onSelectText = viewModel::selectText,
        onOpenEpisodes = viewModel::openEpisodes,
        onCloseEpisodes = viewModel::closeEpisodes,
        onSelectEpisode = viewModel::selectEpisode,
        onOpenDownloads = viewModel::openDownloadSheet,
        onCloseDownloads = viewModel::closeDownloadSheet,
        onConfirmDownload = viewModel::confirmDownload,
        onRetry = viewModel::retry,
        onDismissMessage = viewModel::dismissMessage,
        onCopyStreamUrl = viewModel::copyStreamUrl,
        onOpenExternal = { url ->
            val valid = ExternalLinkValidator.normalizeHttps(url) ?: return@PlayerScreen
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(valid)))
            } catch (_: ActivityNotFoundException) {
                // No app can open the link.
            }
        },
    )
}

private enum class PlayerMenu { SPEED, AUDIO, SUBTITLES, QUALITY }

private val SPEED_OPTIONS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    state: PlayerUiState,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onReplay: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onSelectQuality: (dev.teamoroll.android.core.media.VideoQualityOption?) -> Unit,
    onSelectAudio: (dev.teamoroll.android.core.media.AudioTrackOption) -> Unit,
    onSelectText: (dev.teamoroll.android.core.media.TextTrackOption?) -> Unit,
    onOpenEpisodes: () -> Unit,
    onCloseEpisodes: () -> Unit,
    onSelectEpisode: (Int) -> Unit,
    onOpenDownloads: () -> Unit,
    onCloseDownloads: () -> Unit,
    onConfirmDownload: (PlaybackSource) -> Unit,
    onRetry: () -> Unit,
    onDismissMessage: () -> Unit,
    onCopyStreamUrl: () -> Unit,
    onOpenExternal: (String) -> Unit,
    engine: dev.teamoroll.android.core.media.PlaybackEngine? = null,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = remember(context) { context.findActivity() }
    var fullscreen by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var sliderPosition by remember { mutableStateOf<Float?>(null) }
    var openMenu by remember { mutableStateOf<PlayerMenu?>(null) }
    var pendingDownload by remember { mutableStateOf<PlaybackSource?>(null) }
    var seekFeedback by remember { mutableStateOf<String?>(null) }

    fun applyFullscreen(enabled: Boolean) {
        fullscreen = enabled
        val window = activity?.window ?: return
        val controller = WindowCompat.getInsetsController(window, view)
        if (enabled) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val window = activity?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.show(WindowInsetsCompat.Type.systemBars())
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    LaunchedEffect(controlsVisible, state.isPlaying, state.isBuffering) {
        if (controlsVisible && state.isPlaying && !state.isBuffering) {
            delay(3_500)
            controlsVisible = false
        }
    }

    LaunchedEffect(seekFeedback) {
        if (seekFeedback != null) {
            delay(700)
            seekFeedback = null
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        when {
            state.loading -> {
                LoadingState(message = "Preparing playback…", modifier = Modifier.align(Alignment.Center))
            }
            state.error != null && !state.playable -> {
                ErrorState(
                    message = state.error,
                    onRetry = onRetry,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            !state.playable -> {
                UnavailableContent(
                    state = state,
                    onBack = onBack,
                    onRetry = onRetry,
                    onOpenExternal = onOpenExternal,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(state.doubleTapSeekEnabled, state.seekIntervalMs) {
                            val boxWidth = size.width
                            fun seekAt(position: Offset) {
                                val isLeft = position.x < boxWidth / 2f
                                val step = state.seekIntervalMs
                                val direction = if (isLeft) "-" else "+"
                                onSeekBy(if (isLeft) -step else step)
                                seekFeedback = "$direction${SeekInterval.labelForMillis(step)}"
                            }
                            val doubleTapTimeout = viewConfiguration.doubleTapTimeoutMillis
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                                // Single tap toggles controls immediately: no double-tap delay.
                                val controlsBeforeTap = controlsVisible
                                controlsVisible = !controlsVisible
                                if (!state.doubleTapSeekEnabled) return@awaitEachGesture
                                // Wait for a possible second tap. A late tap is a new single tap.
                                val secondDown = awaitFirstDown(requireUnconsumed = false)
                                val elapsed = secondDown.uptimeMillis - up.uptimeMillis
                                if (elapsed in 0..doubleTapTimeout) {
                                    val secondUp = waitForUpOrCancellation()
                                    if (secondUp != null) {
                                        // Double tap only seeks; restore the control state from before the first tap.
                                        controlsVisible = controlsBeforeTap
                                        seekAt(secondUp.position)
                                    }
                                } else {
                                    // Late second tap: undo the first toggle and treat it as one new single tap.
                                    controlsVisible = controlsBeforeTap
                                    val lateUp = waitForUpOrCancellation()
                                    if (lateUp != null) controlsVisible = !controlsBeforeTap
                                }
                            }
                        },
                ) {
                    PlayerSurface(engine = engine)
                }

                seekFeedback?.let { text ->
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .background(Color.Black.copy(alpha = 0.6f))
                            .padding(8.dp),
                    )
                }

                if (state.isBuffering) {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        color = Color.White,
                    )
                }

                if (state.error != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xE61A202C),
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = state.error,
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Spacer(Modifier.height(10.dp))
                            TextButton(onClick = onRetry) { Text("Retry") }
                        }
                    }
                }

                if (controlsVisible) {
                    // Gradient scrims for readable controls.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .align(Alignment.TopCenter)
                            .background(Brush.verticalGradient(listOf(Color(0xB3000000), Color.Transparent))),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .align(Alignment.BottomCenter)
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))),
                    )

                    PlayerTopBar(
                        state = state,
                        fullscreen = fullscreen,
                        onBack = onBack,
                        onCopyStreamUrl = onCopyStreamUrl,
                        modifier = Modifier.align(Alignment.TopCenter),
                    )

                    if (!state.isBuffering && state.error == null) {
                        Box(modifier = Modifier.align(Alignment.Center)) {
                            IconButton(
                                onClick = {
                                    controlsVisible = true
                                    if (state.hasEnded) onReplay() else onTogglePlay()
                                },
                                modifier = Modifier
                                    .size(68.dp)
                                    .background(Color(0x66000000), RoundedCornerShape(50)),
                            ) {
                                Icon(
                                    imageVector = when {
                                        state.hasEnded -> Icons.Rounded.Replay
                                        state.isPlaying -> Icons.Rounded.Pause
                                        else -> Icons.Rounded.PlayArrow
                                    },
                                    contentDescription = when {
                                        state.hasEnded -> "Replay"
                                        state.isPlaying -> "Pause"
                                        else -> "Play"
                                    },
                                    tint = Color.White,
                                    modifier = Modifier.size(40.dp),
                                )
                            }
                        }
                    }

                    PlayerBottomControls(
                        state = state,
                        fullscreen = fullscreen,
                        sliderPosition = sliderPosition,
                        onSliderPositionChange = { sliderPosition = it },
                        onSliderCommit = { value ->
                            sliderPosition = null
                            onSeek((value * state.durationMs).toLong())
                        },
                        onTogglePlay = {
                            controlsVisible = true
                            if (state.hasEnded) onReplay() else onTogglePlay()
                        },
                        onSeekBy = { delta ->
                            controlsVisible = true
                            onSeekBy(delta)
                        },
                        onPrevious = onPrevious,
                        onNext = onNext,
                        onMenu = { menu ->
                            controlsVisible = true
                            openMenu = menu
                        },
                        onOpenEpisodes = onOpenEpisodes,
                        onOpenDownloads = onOpenDownloads,
                        onToggleFullscreen = { applyFullscreen(!fullscreen) },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }

                state.message?.let { text ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xE61A202C),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 16.dp, vertical = 150.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = text,
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            TextButton(onClick = onDismissMessage) { Text("OK", color = Color.White) }
                        }
                    }
                }
            }
        }
    }

    // Track and speed menus
    when (openMenu) {
        PlayerMenu.SPEED -> AlertDialog(
            onDismissRequest = { openMenu = null },
            title = { Text("Playback speed") },
            text = {
                Column {
                    SPEED_OPTIONS.forEach { speed ->
                        TextButton(
                            onClick = {
                                onSpeedChange(speed)
                                openMenu = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = speedLabel(speed) + if (state.speed == speed) "  ✓" else "",
                                color = if (state.speed == speed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { openMenu = null }) { Text("Close") } },
        )
        PlayerMenu.AUDIO -> AlertDialog(
            onDismissRequest = { openMenu = null },
            title = { Text("Audio track") },
            text = {
                Column {
                    if (state.audioTracks.isEmpty()) {
                        Text("No audio tracks are reported by this media.")
                    }
                    state.audioTracks.forEach { option ->
                        TextButton(
                            onClick = {
                                onSelectAudio(option)
                                openMenu = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = option.label + if (state.selectedAudioId == option.id) "  ✓" else "",
                                color = if (state.selectedAudioId == option.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { openMenu = null }) { Text("Close") } },
        )
        PlayerMenu.SUBTITLES -> AlertDialog(
            onDismissRequest = { openMenu = null },
            title = { Text("Subtitles") },
            text = {
                Column {
                    TextButton(
                        onClick = {
                            onSelectText(null)
                            openMenu = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Off" + if (state.selectedTextId == null) "  ✓" else "",
                            color = if (state.selectedTextId == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (state.textTracks.isEmpty()) {
                        Text("No subtitle tracks are reported by this media.")
                    }
                    state.textTracks.forEach { option ->
                        TextButton(
                            onClick = {
                                onSelectText(option)
                                openMenu = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = option.label + if (state.selectedTextId == option.id) "  ✓" else "",
                                color = if (state.selectedTextId == option.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { openMenu = null }) { Text("Close") } },
        )
        PlayerMenu.QUALITY -> AlertDialog(
            onDismissRequest = { openMenu = null },
            title = { Text("Video quality") },
            text = {
                Column {
                    if (state.qualities.size > 1) {
                        TextButton(
                            onClick = {
                                onSelectQuality(null)
                                openMenu = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Auto" + if (state.selectedQualityId == null) "  ✓" else "",
                                color = if (state.selectedQualityId == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    val shown = linkedMapOf<String, Unit>()
                    state.qualities.forEach { quality ->
                        val key = quality.height?.toString() ?: quality.label
                        if (!shown.containsKey(key)) {
                            shown[key] = Unit
                            TextButton(
                                onClick = {
                                    onSelectQuality(quality)
                                    openMenu = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = quality.label + if (state.selectedQualityId == quality.id) "  ✓" else "",
                                    color = if (state.selectedQualityId == quality.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                    if (state.qualities.isEmpty()) {
                        Text("This source does not report separate video qualities.")
                    }
                    if (state.dataSaverActive) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Data Saver is on and caps automatic quality at ${state.dataSaverMaxHeight}p. " +
                                "A manual choice here is used as selected.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { openMenu = null }) { Text("Close") } },
        )
        null -> Unit
    }

    // Episode drawer
    if (state.showEpisodes) {
        ModalBottomSheet(onDismissRequest = onCloseEpisodes) {
            EpisodeDrawer(
                state = state,
                onSelectEpisode = onSelectEpisode,
                onPrevious = onPrevious,
                onNext = onNext,
                onClose = onCloseEpisodes,
            )
        }
    }

    // Download sheet
    if (state.showDownloadSheet) {
        ModalBottomSheet(onDismissRequest = onCloseDownloads) {
            DownloadSheetContent(
                state = state,
                onClose = onCloseDownloads,
                onPick = { source -> pendingDownload = source },
            )
        }
    }

    pendingDownload?.let { source ->
        val isLocal = source.kind == PlaybackSourceKind.LOCAL_FILE
        AlertDialog(
            onDismissRequest = { pendingDownload = null },
            title = { Text("Download this episode?") },
            text = {
                Text(
                    when {
                        isLocal -> "Save a copy of \"${source.title}\" into your TeAmoRoll folder? " +
                            "The original file stays where it is."
                        FileNames.isSegmentedMime(source.mimeType) ->
                            "Download as an app-managed offline package? It is stored inside app storage " +
                                "and will not be a normal MP4 file."
                        else -> "Save this episode into your TeAmoRoll folder as a normal video file?"
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onConfirmDownload(source)
                    pendingDownload = null
                }) { Text("Download") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDownload = null }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun PlayerSurface(engine: dev.teamoroll.android.core.media.PlaybackEngine?) {
    if (engine == null) return
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                player = engine.player
            }
        },
        update = { view -> view.player = engine.player },
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun PlayerTopBar(
    state: PlayerUiState,
    fullscreen: Boolean,
    onBack: () -> Unit,
    onCopyStreamUrl: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = state.animeTitle,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = buildString {
                if (!state.standalone) {
                    append("Episode ${state.currentEpisode}")
                    append(" • ")
                }
                append(state.sourceTitle)
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onCopyStreamUrl) {
            Icon(Icons.Outlined.Link, contentDescription = "Copy stream URL", tint = Color.White)
        }
        if (!fullscreen) {
            IconButton(onClick = onBack) {
                Icon(Icons.Outlined.PlaylistPlay, contentDescription = "Close", tint = Color.Transparent)
            }
        }
    }
}

@Composable
private fun PlayerBottomControls(
    state: PlayerUiState,
    fullscreen: Boolean,
    sliderPosition: Float?,
    onSliderPositionChange: (Float) -> Unit,
    onSliderCommit: (Float) -> Unit,
    onTogglePlay: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onMenu: (PlayerMenu) -> Unit,
    onOpenEpisodes: () -> Unit,
    onOpenDownloads: () -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
        val duration = state.durationMs.coerceAtLeast(0L)
        val progress = sliderPosition ?: if (duration > 0L) {
            (state.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = Formatters.duration(if (sliderPosition != null) (sliderPosition * duration).toLong() else state.positionMs),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
            )
            Slider(
                value = progress,
                onValueChange = { if (duration > 0L) onSliderPositionChange(it) },
                onValueChangeFinished = { sliderPosition?.let(onSliderCommit) },
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                enabled = duration > 0L,
            )
            Text(
                text = Formatters.duration(duration),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            IconButton(onClick = onTogglePlay) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (state.isPlaying) "Pause" else "Play",
                    tint = Color.White,
                )
            }
            IconButton(onClick = onPrevious, enabled = state.hasPrevious) {
                Icon(
                    Icons.Outlined.SkipPrevious,
                    contentDescription = "Previous episode",
                    tint = if (state.hasPrevious) Color.White else Color.White.copy(alpha = 0.3f),
                )
            }
            val stepLabel = SeekInterval.labelForMillis(state.seekIntervalMs)
            IconButton(onClick = { onSeekBy(-state.seekIntervalMs) }) {
                Icon(Icons.Rounded.Replay10, contentDescription = "Back $stepLabel", tint = Color.White)
            }
            IconButton(onClick = { onSeekBy(state.seekIntervalMs) }) {
                Icon(Icons.Rounded.Forward10, contentDescription = "Forward $stepLabel", tint = Color.White)
            }
            IconButton(onClick = onNext, enabled = state.hasNext) {
                Icon(
                    Icons.Outlined.SkipNext,
                    contentDescription = "Next episode",
                    tint = if (state.hasNext) Color.White else Color.White.copy(alpha = 0.3f),
                )
            }
            PlayerTextControl(icon = Icons.Outlined.Speed, label = speedLabel(state.speed)) { onMenu(PlayerMenu.SPEED) }
            PlayerTextControl(icon = Icons.Outlined.SpatialAudio, label = "Audio") { onMenu(PlayerMenu.AUDIO) }
            PlayerTextControl(icon = Icons.Outlined.ClosedCaption, label = "Subtitles") { onMenu(PlayerMenu.SUBTITLES) }
            PlayerTextControl(icon = Icons.Outlined.Hd, label = "Quality") { onMenu(PlayerMenu.QUALITY) }
            IconButton(onClick = onOpenEpisodes) {
                Icon(Icons.Outlined.PlaylistPlay, contentDescription = "Episodes", tint = Color.White)
            }
            IconButton(onClick = onOpenDownloads) {
                Icon(Icons.Outlined.FileDownload, contentDescription = "Download episode", tint = Color.White)
            }
            IconButton(onClick = onToggleFullscreen) {
                Icon(
                    imageVector = if (fullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                    contentDescription = if (fullscreen) "Exit fullscreen" else "Fullscreen",
                    tint = Color.White,
                )
            }
        }
    }
}

@Composable
private fun PlayerTextControl(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1)
    }
}

@Composable
private fun EpisodeDrawer(
    state: PlayerUiState,
    onSelectEpisode: (Int) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.78f)
            .padding(horizontal = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Episodes", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = state.animeTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = onClose) { Text("Close") }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Text(
                    text = "Season 01 • Current title",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            TextButton(onClick = onPrevious, enabled = state.hasPrevious) { Text("Previous") }
            TextButton(onClick = onNext, enabled = state.hasNext) { Text("Next episode") }
        }
        Text(
            text = "Each season is a separate catalogue entry. Open related titles from the details page to switch seasons.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 6.dp),
        )
        if (state.episodes.isEmpty()) {
            EmptyState(
                title = "No episode list",
                message = "The metadata source does not provide episodes for this title.",
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                items(state.episodes, key = { it.number }) { episode ->
                    val current = episode.number == state.currentEpisode
                    val watched = state.watchStates[episode.number]
                    Surface(
                        color = if (current) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        onClick = { onSelectEpisode(episode.number) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = episode.number.toString(),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(34.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Episode ${episode.number}" +
                                        if (current) " • Now playing" else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                                episode.title?.let { title ->
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            when (watched) {
                                dev.teamoroll.android.core.model.EpisodeWatchState.WATCHED ->
                                    MetaPill("Watched")
                                dev.teamoroll.android.core.model.EpisodeWatchState.IN_PROGRESS ->
                                    MetaPill("In progress")
                                else -> Unit
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun DownloadSheetContent(
    state: PlayerUiState,
    onClose: () -> Unit,
    onPick: (PlaybackSource) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Download Episode ${state.currentEpisode}",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onClose) { Text("Close") }
        }
        Text(
            text = "Only authorised sources are listed. Nothing downloads until you confirm. " +
                "Streaming never creates a download.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        if (state.downloadableSources.isEmpty()) {
            Text(
                text = "No downloadable source is available for this episode.",
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            state.downloadableSources.forEach { source ->
                val isLocal = source.kind == PlaybackSourceKind.LOCAL_FILE
                val storage = when {
                    isLocal -> DownloadStorageType.EXPORTED_FILE
                    FileNames.isSegmentedMime(source.mimeType) -> DownloadStorageType.MANAGED_OFFLINE
                    else -> DownloadStorageType.EXPORTED_FILE
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = source.qualityLabel ?: source.providerName,
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "${storage.label} • ${if (isLocal) "Save a copy of the local file" else source.providerName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = storage.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = { onPick(source) }) { Text("Download") }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun UnavailableContent(
    state: PlayerUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onOpenExternal: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Outlined.Bedtime,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.size(44.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = state.animeTitle,
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
        )
        if (!state.standalone) {
            Text(
                text = "Episode ${state.currentEpisode}",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.75f),
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = state.unavailableMessage
                ?: "This episode is not available for in-app playback right now.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.85f),
        )
        Spacer(Modifier.height(14.dp))
        if (state.externalLinks.isNotEmpty()) {
            Text(
                text = "Official providers",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.externalLinks.forEach { link ->
                    TextButton(onClick = { onOpenExternal(link.url) }) {
                        Icon(Icons.Outlined.OpenInNew, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(link.site, color = Color.White)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onBack) { Text("Back", color = Color.White) }
            TextButton(onClick = onRetry) { Text("Check again", color = Color.White) }
        }
    }
}


private fun speedLabel(speed: Float): String =
    if (speed == speed.toInt().toFloat()) "${speed.toInt()}x" else "${speed}x"

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
