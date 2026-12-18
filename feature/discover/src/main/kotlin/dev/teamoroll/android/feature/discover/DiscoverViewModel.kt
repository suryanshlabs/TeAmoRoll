package dev.teamoroll.android.feature.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.teamoroll.android.core.common.toUserMessage
import dev.teamoroll.android.domain.catalog.CatalogRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DiscoverUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
    val content: dev.teamoroll.android.core.model.HomeContent? = null,
)

@HiltViewModel
class DiscoverViewModel @Inject constructor(
    private val catalogRepository: CatalogRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(DiscoverUiState())
    val state: StateFlow<DiscoverUiState> = _state.asStateFlow()

    init {
        load(force = false)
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
