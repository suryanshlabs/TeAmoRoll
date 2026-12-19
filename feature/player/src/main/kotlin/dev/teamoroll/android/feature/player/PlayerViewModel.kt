package dev.teamoroll.android.feature.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.teamoroll.android.core.common.toUserMessage
import dev.teamoroll.android.core.diagnostics.DiagnosticCategory
import dev.teamoroll.android.core.diagnostics.Diagnostics
import dev.teamoroll.android.core.media.AudioTrackOption
import dev.teamoroll.android.core.media.PlaybackEngine
import dev.teamoroll.android.core.media.TextTrackOption
import dev.teamoroll.android.core.media.VideoQualityOption
import dev.teamoroll.android.core.model.Anime
import dev.teamoroll.android.core.model.DownloadRequestDraft
import dev.teamoroll.android.core.model.DownloadStorageType
import dev.teamoroll.android.core.model.Episode
import dev.teamoroll.android.core.model.EpisodeWatchState
import dev.teamoroll.android.core.model.ExternalLink
import dev.teamoroll.android.core.model.FileNames
import dev.teamoroll.android.core.model.PlaybackPlan
import dev.teamoroll.android.core.model.PlaybackSelection
import dev.teamoroll.android.core.model.PlaybackSource
import dev.teamoroll.android.core.model.PlaybackSourceKind
import dev.teamoroll.android.core.model.UserSettings
import dev.teamoroll.android.core.navigation.TeAmoDestinations
import dev.teamoroll.android.domain.catalog.CatalogRepository
import dev.teamoroll.android.domain.downloads.DownloadRepository
import dev.teamoroll.android.domain.downloads.DownloadRules
import dev.teamoroll.android.domain.library.LibraryRepository
import dev.teamoroll.android.domain.playback.PlaybackSessionManager
import dev.teamoroll.android.domain.playback.PlaybackSourceRepository
import dev.teamoroll.android.domain.playback.toPlaybackMode
import dev.teamoroll.android.domain.storage.SettingsRepository
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class PlayerUiState(
    val loading: Boolean = true,
    val standalone: Boolean = false,
    val animeId: Long = 0L,
    val animeTitle: String = "",
    val animeIsMovie: Boolean = false,
    val currentEpisode: Int = 1,
    val episodes: List<Episode> = emptyList(),
    val episodeCount: Int? = null,
    val watchStates: Map<Int, EpisodeWatchState> = emptyMap(),
    val plan: PlaybackPlan? = null,
    val currentSource: PlaybackSource? = null,
    val sourceTitle: String = "",
    val playable: Boolean = false,
    val unavailableMessage: String? = null,
    val externalLinks: List<ExternalLink> = emptyList(),
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val hasEnded: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1f,
    val qualities: List<VideoQualityOption> = emptyList(),
    val selectedQualityId: String? = null,
    val audioTracks: List<AudioTrackOption> = emptyList(),
    val selectedAudioId: String? = null,
    val textTracks: List<TextTrackOption> = emptyList(),
    val selectedTextId: String? = null,
    val dataSaverActive: Boolean = false,
    val dataSaverMaxHeight: Int = 720,
    val autoplayNext: Boolean = true,
    val seekIntervalMs: Long = 10_000L,
    val doubleTapSeekEnabled: Boolean = true,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val showEpisodes: Boolean = false,
    val showDownloadSheet: Boolean = false,
    val downloadableSources: List<PlaybackSource> = emptyList(),
)

@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val catalogRepository: CatalogRepository,
    private val libraryRepository: LibraryRepository,
    private val sessionManager: PlaybackSessionManager,
    private val settingsRepository: SettingsRepository,
    private val downloadRepository: DownloadRepository,
    private val engine: PlaybackEngine,
    @ApplicationContext private val appContext: Context,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val localUriArg: String? = savedStateHandle[TeAmoDestinations.ARG_URI]
    private val localTitleArg: String? = savedStateHandle[TeAmoDestinations.ARG_TITLE]
    private val animeIdArg: Long = savedStateHandle[TeAmoDestinations.ARG_ANIME_ID] ?: 0L
    private val episodeArg: Int = savedStateHandle[TeAmoDestinations.ARG_EPISODE] ?: 1

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    /** One shared player engine; the screen attaches its PlayerView to this instance. */
    val playerEngine: PlaybackEngine get() = engine

    private var anime: Anime? = null
    private var pendingAudioLanguage: String? = null
    private var pendingSubtitleLanguage: String? = null
    private var preferencesAppliedForLoad = false
    private var tickerJob: Job? = null
    private var saveCounter = 0

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _state.update { current ->
                current.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    hasEnded = when (playbackState) {
                        Player.STATE_ENDED -> true
                        Player.STATE_READY -> false
                        else -> current.hasEnded
                    },
                )
            }
            when (playbackState) {
                Player.STATE_READY -> {
                    refreshTracks()
                    applyPreferencesIfNeeded(force = true)
                }
                Player.STATE_ENDED -> onPlaybackEnded()
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            refreshTracks()
            applyPreferencesIfNeeded(force = false)
        }

        override fun onPlayerError(error: PlaybackException) {
            val snapshot = _state.value
            Diagnostics.error(
                category = DiagnosticCategory.PLAYBACK,
                component = "Media3/Player",
                code = "PLAYER_ERROR_${error.errorCodeName}",
                message = "Playback error ${error.errorCodeName} on ${snapshot.sourceTitle.ifBlank { "unknown source" }} for ${snapshot.animeTitle.ifBlank { "unknown title" }} episode ${snapshot.currentEpisode}",
                throwable = error,
            )
            _state.update {
                it.copy(
                    error = playbackErrorMessage(error),
                    isBuffering = false,
                    isPlaying = false,
                )
            }
        }
    }

    init {
        // Follow user seek/double-tap settings so the player reacts immediately.
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                _state.update {
                    it.copy(
                        seekIntervalMs = settings.seekIntervalMs,
                        doubleTapSeekEnabled = settings.doubleTapSeekEnabled,
                    )
                }
            }
        }
        // Single managed player: the same ExoPlayer instance is reused for every episode.
        engine.player.addListener(playerListener)
        if (localUriArg != null) {
            startStandalone(localUriArg, localTitleArg ?: "Local video")
        } else {
            loadAnimeAndPlay(episodeArg)
        }
        startTicker()
    }

    // ---------------------------------------------------------------------
    // Loading and source resolution
    // ---------------------------------------------------------------------

    private fun startStandalone(uri: String, title: String) {
        val source = PlaybackSource(
            id = "local-standalone",
            animeId = 0L,
            episodeNumber = 1,
            providerId = "local",
            providerName = "Local file",
            kind = PlaybackSourceKind.LOCAL_FILE,
            title = title,
            url = uri,
            qualityLabel = "Original file",
            downloadable = false,
        )
        _state.update {
            it.copy(
                standalone = true,
                animeTitle = title,
                currentEpisode = 1,
                loading = false,
                playable = true,
                sourceTitle = "Local file",
                currentSource = source,
                hasNext = false,
                hasPrevious = false,
            )
        }
        viewModelScope.launch {
            val settings = settingsRepository.settings.first()
            prepareSource(source, startPositionMs = 0L, settings = settings, recordHistory = false)
        }
    }

    private fun loadAnimeAndPlay(episodeNumber: Int) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    loading = true,
                    error = null,
                    playable = false,
                    unavailableMessage = null,
                    currentEpisode = episodeNumber.coerceAtLeast(1),
                )
            }
            val cached = catalogRepository.cachedAnime(animeIdArg)
            val detailResult = catalogRepository.details(animeIdArg)
            val detail = detailResult.getOrNull()
            val resolved = detail?.anime ?: cached
            if (resolved == null) {
                _state.update {
                    it.copy(
                        loading = false,
                        error = detailResult.exceptionOrNull()?.toUserMessage() ?: "This anime could not be loaded.",
                        animeTitle = "Anime",
                    )
                }
                return@launch
            }
            anime = resolved
            var episodes = detail?.episodes.orEmpty()
            if (episodes.isEmpty()) {
                val count = resolved.episodeCount ?: 0
                if (count > 0) {
                    episodes = (1..count.coerceAtMost(3_000)).map { Episode(animeId = resolved.id, number = it) }
                }
            }
            val safeEpisode = episodeNumber.coerceAtLeast(1)
            val totalCount = resolved.episodeCount ?: episodes.size.takeIf { it > 0 }
            _state.update {
                it.copy(
                    loading = true,
                    animeId = resolved.id,
                    animeTitle = resolved.displayTitle,
                    animeIsMovie = resolved.isMovie,
                    currentEpisode = safeEpisode,
                    episodes = episodes,
                    episodeCount = totalCount,
                    hasNext = sessionManager.nextEpisode(episodes, safeEpisode, totalCount) != null,
                    hasPrevious = sessionManager.previousEpisode(episodes, safeEpisode) != null,
                )
            }
            val settings = settingsRepository.settings.first()
            val plan = sessionManager.plan(
                anime = resolved,
                episodeNumber = safeEpisode,
                enabledExperimentalProviderIds = settings.enabledExperimentalPlaybackProviders,
            )
            plan.providerErrors.forEach { (providerId, message) ->
                Diagnostics.error(
                    category = DiagnosticCategory.SOURCES,
                    component = "PlaybackSessionManager",
                    code = "PLAYBACK_PROVIDER_FAILED",
                    message = "Playback provider $providerId failed: $message",
                )
            }
            val watchStates = runCatching {
                libraryRepository.episodeWatchStates(
                    resolved.id,
                    maxOf(episodes.size, resolved.episodeCount ?: 0).coerceAtMost(5_000),
                )
            }.getOrDefault(emptyMap())
            _state.update {
                it.copy(
                    plan = plan,
                    watchStates = watchStates,
                    externalLinks = plan.externalLinks,
                    downloadableSources = plan.downloadableSources,
                )
            }
            val primary = plan.primary
            val source = when (primary) {
                is PlaybackSelection.InApp -> primary.source
                is PlaybackSelection.Local -> primary.source
                else -> null
            }
            if (source == null) {
                _state.update {
                    it.copy(
                        loading = false,
                        playable = false,
                        unavailableMessage = plan.message,
                        externalLinks = plan.externalLinks,
                    )
                }
                return@launch
            }
            val progress = libraryRepository.progressFor(resolved.id, safeEpisode)
            val startAt = sessionManager.resumePositionMs(progress, safeEpisode)
            _state.update { it.copy(loading = false) }
            prepareSource(source, startAt, settings, recordHistory = true)
        }
    }

    private suspend fun prepareSource(
        source: PlaybackSource,
        startPositionMs: Long,
        settings: UserSettings,
        recordHistory: Boolean,
    ) {
        val uri = source.url
        if (uri.isNullOrBlank()) {
            Diagnostics.error(
                category = DiagnosticCategory.PLAYBACK,
                component = "PlayerViewModel",
                code = "PLAYBACK_SOURCE_EMPTY",
                message = "Source ${source.id} from ${source.providerName} has no playable address for ${source.title}.",
            )
            _state.update {
                it.copy(
                    playable = false,
                    loading = false,
                    unavailableMessage = "This source has no playable address.",
                )
            }
            return
        }
        val maxHeight = if (settings.dataSaverEnabled) settings.dataSaverMaxHeight else null
        pendingAudioLanguage = settings.preferredAudioLanguage
        pendingSubtitleLanguage = settings.preferredSubtitleLanguage
        preferencesAppliedForLoad = false
        val snapshot = _state.value
        _state.update {
            it.copy(
                playable = true,
                loading = false,
                currentSource = source,
                sourceTitle = sourceLabel(source),
                selectedQualityId = null,
                dataSaverActive = settings.dataSaverEnabled,
                dataSaverMaxHeight = settings.dataSaverMaxHeight,
                autoplayNext = settings.autoplayNext,
                seekIntervalMs = settings.seekIntervalMs,
                doubleTapSeekEnabled = settings.doubleTapSeekEnabled,
                error = null,
                unavailableMessage = null,
                hasEnded = false,
                isBuffering = true,
                positionMs = startPositionMs.coerceAtLeast(0L),
                durationMs = 0L,
                qualities = emptyList(),
                audioTracks = emptyList(),
                textTracks = emptyList(),
                selectedAudioId = null,
                selectedTextId = null,
            )
        }
        runCatching {
            engine.setSource(
                uri = uri,
                mimeType = source.mimeType,
                mediaId = "${source.kind.name}:${snapshot.animeId}:${snapshot.currentEpisode}:${source.id}",
                startPositionMs = startPositionMs.coerceAtLeast(0L),
                playWhenReady = true,
                maxVideoHeight = maxHeight,
            )
        }.onFailure { error ->
            Diagnostics.error(
                category = DiagnosticCategory.PLAYBACK,
                component = "PlayerViewModel",
                code = "PLAYBACK_PREPARE_FAILED",
                message = "Could not prepare the media source from ${source.providerName}.",
                throwable = error,
            )
            _state.update {
                it.copy(
                    playable = false,
                    loading = false,
                    isBuffering = false,
                    error = "Could not open this source. Tap Retry or choose another source.",
                )
            }
        }
        if (recordHistory && snapshot.animeId > 0L) {
            libraryRepository.recordPlayback(
                animeId = snapshot.animeId,
                episodeNumber = snapshot.currentEpisode,
                episodeTitle = snapshot.episodes.firstOrNull { it.number == snapshot.currentEpisode }?.title,
                mode = source.toPlaybackMode(),
            )
        }
    }

    // ---------------------------------------------------------------------
    // Engine events
    // ---------------------------------------------------------------------

    private fun refreshTracks() {
        if (!engine.hasPlayer()) return
        val qualities = engine.videoQualities()
        val audio = engine.audioTracks()
        val text = engine.textTracks()
        val selectedAudio = engine.selectedAudioOption()?.id
            ?: _state.value.selectedAudioId?.takeIf { id -> audio.any { it.id == id } }
        val selectedText = engine.selectedTextOption()?.id
        _state.update {
            it.copy(
                qualities = qualities,
                audioTracks = audio,
                textTracks = text,
                selectedAudioId = selectedAudio,
                selectedTextId = selectedText,
            )
        }
    }

    private fun applyPreferencesIfNeeded(force: Boolean) {
        if (preferencesAppliedForLoad) return
        if (!force && engine.audioTracks().isEmpty()) return
        engine.applyPreferredTracks(pendingAudioLanguage, pendingSubtitleLanguage)
        preferencesAppliedForLoad = true
        refreshTracks()
    }

    private fun onPlaybackEnded() {
        val snapshot = _state.value
        if (snapshot.animeId > 0L) saveCurrentProgress(completed = true)
        val next = nextEpisodeNumber()
        if (snapshot.autoplayNext && next != null && snapshot.animeId > 0L && !snapshot.standalone) {
            selectEpisode(next)
        } else {
            _state.update { it.copy(isPlaying = false, hasEnded = true) }
        }
    }

    private fun startTicker() {
        tickerJob = viewModelScope.launch {
            while (isActive) {
                delay(500)
                val snapshot = _state.value
                if (!snapshot.playable) continue
                val position = engine.currentPosition()
                val duration = engine.duration()
                _state.update { current ->
                    if (current.playable) current.copy(positionMs = position, durationMs = duration) else current
                }
                saveCounter++
                if (saveCounter >= 10) {
                    saveCounter = 0
                    if (!snapshot.hasEnded && position > 0L) saveCurrentProgress(completed = false)
                }
            }
        }
    }

    private fun nextEpisodeNumber(): Int? {
        val snapshot = _state.value
        val total = snapshot.episodeCount ?: snapshot.episodes.size.takeIf { it > 0 }
        return sessionManager.nextEpisode(snapshot.episodes, snapshot.currentEpisode, total)
    }

    // ---------------------------------------------------------------------
    // UI actions
    // ---------------------------------------------------------------------

    fun togglePlayPause() {
        val snapshot = _state.value
        if (!snapshot.playable) return
        if (snapshot.hasEnded) {
            replay()
            return
        }
        if (engine.isPlaying()) engine.pause() else engine.play()
    }

    fun replay() {
        if (!_state.value.playable) return
        engine.seekTo(0L)
        engine.play()
        _state.update { it.copy(hasEnded = false, error = null) }
    }

    fun seekTo(positionMs: Long) {
        if (!_state.value.playable) return
        engine.seekTo(positionMs.coerceAtLeast(0L))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun seekBy(deltaMs: Long) {
        if (!_state.value.playable) return
        engine.seekBy(deltaMs)
    }

    fun playNext() {
        nextEpisodeNumber()?.let(::selectEpisode)
    }

    fun playPrevious() {
        val snapshot = _state.value
        sessionManager.previousEpisode(snapshot.episodes, snapshot.currentEpisode)?.let(::selectEpisode)
    }

    fun selectEpisode(episodeNumber: Int) {
        val snapshot = _state.value
        if (snapshot.standalone || snapshot.animeId <= 0L) return
        if (episodeNumber == snapshot.currentEpisode && snapshot.playable) {
            closeEpisodes()
            return
        }
        saveCurrentProgress(completed = false)
        _state.update { it.copy(showEpisodes = false, showDownloadSheet = false) }
        // Same player session: loadAnimeAndPlay calls engine.setSource on the existing player.
        loadAnimeAndPlay(episodeNumber)
    }

    fun setSpeed(speed: Float) {
        engine.setSpeed(speed)
        _state.update { it.copy(speed = speed) }
    }

    fun selectQuality(option: VideoQualityOption?) {
        engine.selectVideoQuality(option)
        _state.update { it.copy(selectedQualityId = option?.id) }
    }

    fun selectAudio(option: AudioTrackOption) {
        engine.selectAudio(option)
        _state.update { it.copy(selectedAudioId = option.id) }
        option.language?.let { language ->
            viewModelScope.launch { settingsRepository.setPreferredAudioLanguage(language) }
        }
    }

    fun selectText(option: TextTrackOption?) {
        engine.selectText(option)
        _state.update { it.copy(selectedTextId = option?.id) }
        viewModelScope.launch { settingsRepository.setPreferredSubtitleLanguage(option?.language) }
    }

    fun retry() {
        val snapshot = _state.value
        val source = snapshot.currentSource
        if (!snapshot.playable || source == null) {
            _state.update { it.copy(error = null) }
            when {
                localUriArg != null -> startStandalone(localUriArg, localTitleArg ?: "Local video")
                snapshot.animeId > 0L -> loadAnimeAndPlay(snapshot.currentEpisode)
                animeIdArg > 0L -> loadAnimeAndPlay(episodeArg)
            }
            return
        }
        viewModelScope.launch {
            val settings = settingsRepository.settings.first()
            prepareSource(source, startPositionMs = snapshot.positionMs.coerceAtLeast(0L), settings = settings, recordHistory = false)
        }
    }

    fun openEpisodes() {
        val snapshot = _state.value
        if (snapshot.standalone || snapshot.animeId <= 0L) {
            _state.update { it.copy(message = "This local video is not linked to an anime episode.") }
            return
        }
        _state.update { it.copy(showEpisodes = true) }
        viewModelScope.launch {
            val current = _state.value
            val count = maxOf(current.episodes.size, current.episodeCount ?: 0).coerceAtMost(5_000)
            if (count > 0) {
                val states = runCatching { libraryRepository.episodeWatchStates(current.animeId, count) }
                    .getOrDefault(current.watchStates)
                _state.update { it.copy(watchStates = states) }
            }
        }
    }

    fun closeEpisodes() {
        _state.update { it.copy(showEpisodes = false) }
    }

    fun openDownloadSheet() {
        val snapshot = _state.value
        if (snapshot.standalone) {
            _state.update {
                it.copy(
                    message = "Link this file to an anime episode from its details page to save a copy in a TeAmoRoll folder.",
                )
            }
            return
        }
        val sources = snapshot.plan?.downloadableSources.orEmpty()
        if (sources.isEmpty()) {
            _state.update {
                it.copy(
                    message = "No authorised download source is available for this episode. " +
                        "Link a local file to the episode to save a copy into your TeAmoRoll folder.",
                )
            }
            return
        }
        _state.update { it.copy(downloadableSources = sources, showDownloadSheet = true) }
    }

    fun closeDownloadSheet() {
        _state.update { it.copy(showDownloadSheet = false) }
    }

    /** Called only after the user confirms the download dialog. */
    fun confirmDownload(source: PlaybackSource) {
        val snapshot = _state.value
        val url = source.downloadUrl ?: return
        if (snapshot.animeId <= 0L) return
        viewModelScope.launch {
            val episodeTitle = snapshot.episodes.firstOrNull { it.number == snapshot.currentEpisode }?.title
            val result = if (DownloadRules.isContentUri(url)) {
                downloadRepository.enqueueLocalCopy(
                    animeId = snapshot.animeId,
                    animeTitle = snapshot.animeTitle,
                    episodeNumber = snapshot.currentEpisode,
                    episodeTitle = episodeTitle,
                    seasonNumber = 1,
                    isMovie = snapshot.animeIsMovie,
                    contentUri = url,
                    displayName = source.title,
                    mimeType = source.mimeType,
                    sizeBytes = null,
                )
            } else {
                val storageType = if (FileNames.isSegmentedMime(source.mimeType)) {
                    DownloadStorageType.MANAGED_OFFLINE
                } else {
                    DownloadStorageType.EXPORTED_FILE
                }
                downloadRepository.enqueue(
                    DownloadRequestDraft(
                        animeId = snapshot.animeId,
                        animeTitle = snapshot.animeTitle,
                        episodeNumber = snapshot.currentEpisode,
                        episodeTitle = episodeTitle,
                        seasonNumber = 1,
                        isMovie = snapshot.animeIsMovie,
                        storageType = storageType,
                        providerName = source.providerName,
                        sourceUrl = url,
                        mimeType = source.mimeType,
                        qualityLabel = source.qualityLabel,
                    ),
                )
            }
            result.fold(
                onSuccess = {
                    _state.update {
                        it.copy(
                            showDownloadSheet = false,
                            message = "Download added. Track progress in the Downloads tab.",
                        )
                    }
                },
                onFailure = { error ->
                    _state.update {
                        it.copy(
                            showDownloadSheet = false,
                            message = error.message ?: "The download could not be started.",
                        )
                    }
                },
            )
        }
    }

    fun dismissMessage() {
        _state.update { it.copy(message = null) }
    }

    fun copyStreamUrl() {
        val url = _state.value.currentSource?.url
        if (url.isNullOrBlank()) {
            _state.update { it.copy(message = "No stream URL is available for this source.") }
            return
        }
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("TeAmoRoll stream URL", url))
        _state.update { it.copy(message = "Stream URL copied to the clipboard.") }
    }

    fun saveProgressNow() {
        saveCurrentProgress(completed = false)
    }

    fun pauseForExit() {
        if (_state.value.playable) engine.pause()
    }

    /** Pause and save when the player screen goes to the background. */
    fun onStop() {
        if (_state.value.playable) {
            engine.pause()
            saveCurrentProgress(completed = false)
        }
    }

    private fun saveCurrentProgress(completed: Boolean) {
        val snapshot = _state.value
        if (snapshot.animeId <= 0L || !snapshot.playable) return
        val position = engine.currentPosition()
        val duration = engine.duration()
        if (position <= 0L && duration <= 0L && !completed) return
        val finished = completed || (duration > 0L && position >= duration * 0.95f)
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            withContext(NonCancellable) {
                runCatching {
                    libraryRepository.saveProgress(
                        animeId = snapshot.animeId,
                        episodeNumber = snapshot.currentEpisode,
                        positionMs = position,
                        durationMs = duration,
                        completed = finished,
                    )
                }.onFailure { error ->
                    Diagnostics.error(
                        category = DiagnosticCategory.STORAGE,
                        component = "PlayerViewModel",
                        code = "PROGRESS_SAVE_FAILED",
                        message = "Could not save watch progress.",
                        throwable = error,
                    )
                }
            }
        }
    }

    private fun sourceLabel(source: PlaybackSource): String = when (source.kind) {
        PlaybackSourceKind.LOCAL_FILE -> "Local file"
        PlaybackSourceKind.EXPORTED_FILE -> "Saved file"
        PlaybackSourceKind.MANAGED_OFFLINE -> "Offline download"
        PlaybackSourceKind.AUTHORIZED_IN_APP -> source.providerName
    }

    private fun playbackErrorMessage(error: PlaybackException): String {
        val code = error.errorCode
        return when {
            code == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                code == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                code == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ->
                "Network connection failed. Check your internet and try again."
            code == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ||
                code == PlaybackException.ERROR_CODE_IO_NO_PERMISSION ->
                "The file is not available. Its access may have been revoked. Link the file again or choose another source."
            code == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
                code == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                code == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ->
                "This video format is not supported on this device."
            else -> "Playback failed (${error.errorCodeName}). Tap Retry."
        }
    }

    override fun onCleared() {
        tickerJob?.cancel()
        if (engine.hasPlayer()) {
            engine.player.removeListener(playerListener)
            engine.pause()
        }
        super.onCleared()
    }
}
