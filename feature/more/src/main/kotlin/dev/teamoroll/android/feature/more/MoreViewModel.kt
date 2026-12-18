package dev.teamoroll.android.feature.more

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

data class MoreUiState(
    val backEnabled: Boolean = true,
)

@HiltViewModel
class MoreViewModel @Inject constructor() : ViewModel() {

    private val _state = MutableStateFlow(MoreUiState())
    val state: StateFlow<MoreUiState> = _state.asStateFlow()

    fun onBack() {
        _state.value = _state.value.copy(backEnabled = false)
    }
}
