package dev.teamoroll.android.feature.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.teamoroll.android.core.model.DownloadRecord
import dev.teamoroll.android.core.model.StorageLocation
import dev.teamoroll.android.domain.downloads.DownloadRepository
import dev.teamoroll.android.domain.storage.StorageDirectoryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class DownloadFilter(val label: String) {
    ACTIVE("Active"),
    QUEUED("Queued"),
    COMPLETED("Completed"),
    FAILED("Failed"),
}

data class DownloadsUiState(
    val downloads: List<DownloadRecord> = emptyList(),
    val loading: Boolean = true,
    val filter: DownloadFilter = DownloadFilter.ACTIVE,
    val location: StorageLocation = StorageLocation(),
    val freeSpaceBytes: Long = 0L,
    val message: String? = null,
)

@HiltViewModel
class DownloadsViewModel @Inject constructor(
    private val downloadRepository: DownloadRepository,
    private val storageDirectoryRepository: StorageDirectoryRepository,
) : ViewModel() {

    private val filter = MutableStateFlow(DownloadFilter.ACTIVE)
    private val freeSpace = MutableStateFlow(0L)
    private val message = MutableStateFlow<String?>(null)

    val state: StateFlow<DownloadsUiState> = combine(
        downloadRepository.observeDownloads(),
        storageDirectoryRepository.location,
        filter,
        freeSpace,
        message,
    ) { downloads, location, selectedFilter, free, msg ->
        DownloadsUiState(
            downloads = downloads,
            loading = false,
            filter = selectedFilter,
            location = location,
            freeSpaceBytes = free,
            message = msg,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DownloadsUiState())

    init {
        refreshFreeSpace()
    }

    fun selectFilter(value: DownloadFilter) {
        filter.value = value
    }

    fun clearMessage() {
        message.value = null
    }

    fun refreshFreeSpace() {
        viewModelScope.launch {
            freeSpace.value = storageDirectoryRepository.freeSpaceBytes()
        }
    }

    fun setDirectory(uri: String) {
        viewModelScope.launch {
            storageDirectoryRepository.setDirectory(uri)
                .onSuccess { location ->
                    message.value = "Download folder ready. Files are saved under " +
                        "${location.rootFolderName}/ inside ${location.label ?: "the selected folder"}."
                }
                .onFailure { error ->
                    message.value = error.message ?: "The selected folder could not be used. Choose another folder."
                }
            refreshFreeSpace()
        }
    }

    fun pause(id: String) = act { downloadRepository.pause(id) }
    fun resume(id: String) = act { downloadRepository.resume(id) }
    fun cancel(id: String) = act { downloadRepository.cancel(id) }
    fun retry(id: String) = act { downloadRepository.retry(id) }
    fun delete(id: String) = act { downloadRepository.delete(id) }

    fun deleteAllForAnime(animeId: Long) {
        act { downloadRepository.deleteAllForAnime(animeId) }
    }

    private fun act(block: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            block()
                .onFailure { error -> message.value = error.message ?: "The action failed. Try again." }
            refreshFreeSpace()
        }
    }
}
