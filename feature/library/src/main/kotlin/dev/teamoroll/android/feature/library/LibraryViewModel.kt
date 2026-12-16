package dev.teamoroll.android.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.teamoroll.android.core.model.LibraryEntry
import dev.teamoroll.android.core.model.LibraryStatus
import dev.teamoroll.android.core.model.HistoryEntry
import dev.teamoroll.android.domain.library.LibraryRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class LibraryTab(val label: String, val status: LibraryStatus?) {
    WATCHING("Watching", LibraryStatus.WATCHING),
    COMPLETED("Completed", LibraryStatus.COMPLETED),
    PLAN_TO_WATCH("Plan to Watch", LibraryStatus.PLAN_TO_WATCH),
    ON_HOLD("On Hold", LibraryStatus.ON_HOLD),
    DROPPED("Dropped", LibraryStatus.DROPPED),
    FAVORITES("Favorites", null),
    HISTORY("History", null),
}

data class LibraryUiState(
    val tab: LibraryTab = LibraryTab.WATCHING,
    val entries: List<LibraryEntry> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    val loading: Boolean = true,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
) : ViewModel() {

    private val selectedTab = MutableStateFlow(LibraryTab.WATCHING)

    val state: StateFlow<LibraryUiState> = selectedTab
        .flatMapLatest { tab ->
            when (tab) {
                LibraryTab.FAVORITES -> libraryRepository.observeFavorites().map { entries ->
                    LibraryUiState(tab = tab, entries = entries, loading = false)
                }
                LibraryTab.HISTORY -> libraryRepository.observeHistory().map { history ->
                    LibraryUiState(tab = tab, history = history, loading = false)
                }
                else -> libraryRepository.observeWatchlist(tab.status).map { entries ->
                    LibraryUiState(tab = tab, entries = entries, loading = false)
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    fun selectTab(tab: LibraryTab) {
        selectedTab.value = tab
    }

    fun toggleFavorite(entry: LibraryEntry) {
        viewModelScope.launch { libraryRepository.toggleFavorite(entry.anime) }
    }

    fun removeFromWatchlist(entry: LibraryEntry) {
        viewModelScope.launch { libraryRepository.removeFromWatchlist(entry.anime.id) }
    }

    fun deleteHistory(id: Long) {
        viewModelScope.launch { libraryRepository.deleteHistory(id) }
    }

    fun clearHistory() {
        viewModelScope.launch { libraryRepository.clearHistory() }
    }
}
