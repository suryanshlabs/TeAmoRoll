package dev.teamoroll.android.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.teamoroll.android.core.common.toUserMessage
import dev.teamoroll.android.core.model.ContinueWatching
import dev.teamoroll.android.core.model.HomeContent
import dev.teamoroll.android.domain.catalog.CatalogRepository
import dev.teamoroll.android.domain.library.LibraryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
    val content: HomeContent? = null,
    val continueWatching: List<ContinueWatching> = emptyList(),
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val catalogRepository: CatalogRepository,
    private val libraryRepository: LibraryRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            libraryRepository.observeContinueWatching().collect { items ->
                _state.update { it.copy(continueWatching = items) }
            }
        }
        load(force = false)
        viewModelScope.launch {
            catalogRepository.observeEnabledProviders()
                .map { list -> list.joinToString(",") { it.id } }
                .distinctUntilChanged()
                .drop(1)
                .collect { load(force = true) }
        }
    }

    fun refresh() = load(force = true)

    private fun load(force: Boolean) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    loading = it.content == null && !force,
                    refreshing = it.content != null,
                    error = null,
                )
            }
            catalogRepository.home(forceRefresh = force).fold(
                onSuccess = { content ->
                    _state.update {
                        it.copy(loading = false, refreshing = false, error = null, content = content)
                    }
                },
                onFailure = { error ->
                    _state.update {
                        it.copy(
                            loading = false,
                            refreshing = false,
                            error = if (it.content == null) error.toUserMessage() else it.error,
                        )
                    }
                },
            )
        }
    }
}
