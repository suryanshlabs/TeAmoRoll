package dev.teamoroll.android.feature.web

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.teamoroll.android.core.database.BrowserBookmarkEntity
import dev.teamoroll.android.core.database.BrowserDao
import dev.teamoroll.android.core.database.BrowserHistoryEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class BrowserViewModel @Inject constructor(
    private val dao: BrowserDao,
) : ViewModel() {

    val bookmarks: StateFlow<List<BrowserBookmarkEntity>> = dao.observeBookmarks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val history: StateFlow<List<BrowserHistoryEntity>> = dao.observeHistory(200)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun addBookmark(url: String, title: String) {
        if (url.isBlank()) return
        viewModelScope.launch {
            dao.upsertBookmark(BrowserBookmarkEntity(url = url, title = title.ifBlank { url }, createdAt = System.currentTimeMillis()))
        }
    }

    fun removeBookmark(url: String) {
        viewModelScope.launch { dao.deleteBookmark(url) }
    }

    fun recordVisit(url: String, title: String) {
        if (url.isBlank() || !url.startsWith("https://")) return
        viewModelScope.launch {
            dao.insertHistory(BrowserHistoryEntity(url = url, title = title.ifBlank { url }, visitedAt = System.currentTimeMillis()))
        }
    }

    fun clearHistory() {
        viewModelScope.launch { dao.clearHistory() }
    }
}
