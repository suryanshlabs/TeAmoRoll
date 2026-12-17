package dev.teamoroll.android.feature.details

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.teamoroll.android.core.common.toUserMessage
import dev.teamoroll.android.core.diagnostics.DiagnosticCategory
import dev.teamoroll.android.core.diagnostics.Diagnostics
import dev.teamoroll.android.core.model.AnimeDetail
import dev.teamoroll.android.core.model.EpisodeWatchState
import dev.teamoroll.android.core.model.LibraryEntry
import dev.teamoroll.android.core.model.LibraryStatus
import dev.teamoroll.android.core.model.PlaybackPlan
import dev.teamoroll.android.core.model.PlaybackSource
import dev.teamoroll.android.core.model.WatchProgress
import dev.teamoroll.android.core.navigation.TeAmoDestinations
import dev.teamoroll.android.domain.catalog.CatalogRepository
import dev.teamoroll.android.domain.library.LibraryRepository
import dev.teamoroll.android.domain.playback.PlaybackSessionManager
import dev.teamoroll.android.domain.playback.PlaybackSourceRepository
import dev.teamoroll.android.domain.playback.WhereToWatch
import dev.teamoroll.android.domain.playback.WhereToWatchBuilder
import dev.teamoroll.android.domain.storage.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DetailsUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
    val detail: AnimeDetail? = null,
    val entry: LibraryEntry? = null,
    val progress: WatchProgress? = null,
    val watchStates: Map<Int, EpisodeWatchState> = emptyMap(),
    val plan: PlaybackPlan? = null,
    val whereToWatch: WhereToWatch? = null,
    val targetEpisode: Int = 1,
    val linkedSources: List<PlaybackSource> = emptyList(),
    val message: String? = null,
)

@HiltViewModel
class DetailsViewModel @Inject constructor(
    private val catalogRepository: CatalogRepository,
    private val libraryRepository: LibraryRepository,
    private val sourceRepository: PlaybackSourceRepository,
    private val sessionManager: PlaybackSessionManager,
    private val settingsRepository: SettingsRepository,
    @ApplicationContext private val appContext: Context,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val animeId: Long = savedStateHandle.get<Long>(TeAmoDestinations.ARG_ANIME_ID) ?: 0L

    private val _state = MutableStateFlow(DetailsUiState())
    val state: StateFlow<DetailsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            libraryRepository.observeEntry(animeId).collect { entry ->
                _state.update { it.copy(entry = entry) }
            }
        }
        viewModelScope.launch {
            libraryRepository.observeProgress(animeId).collect { progress ->
                _state.update { it.copy(progress = progress) }
                refreshDerived()
            }
        }
        load(force = false)
    }

    fun refresh() = load(force = true)

    fun clearMessage() {
        _state.update { it.copy(message = null) }
    }

    fun toggleFavorite() {
        val anime = _state.value.detail?.anime ?: return
        viewModelScope.launch { libraryRepository.toggleFavorite(anime) }
    }

    fun setStatus(status: LibraryStatus) {
        val anime = _state.value.detail?.anime ?: return
        viewModelScope.launch { libraryRepository.setStatus(anime, status) }
    }

    fun removeFromLibrary() {
        viewModelScope.launch { libraryRepository.removeFromWatchlist(animeId) }
    }

    /**
     * Links a user-selected local video file to an episode. The original file
     * stays where it is; only a persisted content URI is stored.
     */
    fun attachLocalFile(episodeNumber: Int, uriString: String) {
        viewModelScope.launch {
            val uri = Uri.parse(uriString)
            val displayName = queryDisplayName(uri)
            val mimeType = runCatching { appContext.contentResolver.getType(uri) }.getOrNull()
            val permissionKept = runCatching {
                appContext.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                true
            }.getOrDefault(false)
            runCatching {
                sourceRepository.addLocalSource(
                    animeId = animeId,
                    episodeNumber = episodeNumber,
                    uri = uriString,
                    title = displayName ?: "Local video file",
                    mimeType = mimeType,
                )
            }.fold(
                onSuccess = {
                    _state.update {
                        it.copy(
                            message = if (permissionKept) {
                                "Local file linked to Episode $episodeNumber."
                            } else {
                                "Local file linked to Episode $episodeNumber. Lasting access was not granted; link it again if playback asks for the file."
                            },
                        )
                    }
                    refreshDerived()
                },
                onFailure = { error ->
                    _state.update { it.copy(message = error.message ?: "Could not link the local file.") }
                },
            )
        }
    }

    fun removeLocalSource(id: String) {
        viewModelScope.launch {
            sourceRepository.removeLocalSource(id)
            refreshDerived()
            _state.update { it.copy(message = "Local file link removed. The original file was not deleted.") }
        }
    }

    private fun load(force: Boolean) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    loading = it.detail == null && !force,
                    refreshing = it.detail != null && force,
                    error = null,
                )
            }
            catalogRepository.details(animeId, forceRefresh = force).fold(
                onSuccess = { detail ->
                    _state.update {
                        it.copy(loading = false, refreshing = false, error = null, detail = detail)
                    }
                    refreshDerived()
                },
                onFailure = { error ->
                    _state.update {
                        it.copy(
                            loading = false,
                            refreshing = false,
                            error = if (it.detail == null) error.toUserMessage() else null,
                        )
                    }
                },
            )
        }
    }

    private suspend fun refreshDerived() {
        val current = _state.value
        val detail = current.detail ?: return
        val episodeCount = maxOf(
            detail.anime.episodeCount ?: 0,
            detail.episodes.size,
            1,
        ).coerceAtMost(5_000)
        val progress = current.progress
        val states = runCatching {
            libraryRepository.episodeWatchStates(animeId, episodeCount)
        }.getOrDefault(emptyMap())
        val target = sessionManager.initialEpisodeNumber(progress, detail.episodes)
        val settings = settingsRepository.settings.first()
        val plan = sessionManager.plan(
            anime = detail.anime,
            episodeNumber = target,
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
        val whereToWatch = WhereToWatchBuilder.build(plan)
        val linked = runCatching { sourceRepository.linkedLocalSourcesForAnime(animeId) }.getOrDefault(emptyList())
        _state.update {
            it.copy(
                watchStates = states,
                plan = plan,
                whereToWatch = whereToWatch,
                targetEpisode = target,
                linkedSources = linked,
            )
        }
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && !cursor.isNull(index)) cursor.getString(index) else null
            } else {
                null
            }
        }
    }.getOrNull()
}
