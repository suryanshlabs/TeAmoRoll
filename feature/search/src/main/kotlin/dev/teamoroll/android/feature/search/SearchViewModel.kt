package dev.teamoroll.android.feature.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.teamoroll.android.core.common.toUserMessage
import dev.teamoroll.android.core.model.Anime
import dev.teamoroll.android.core.navigation.TeAmoDestinations
import dev.teamoroll.android.domain.catalog.CatalogFormat
import dev.teamoroll.android.domain.catalog.CatalogRepository
import dev.teamoroll.android.domain.catalog.CatalogSort
import dev.teamoroll.android.domain.catalog.ProviderInfo
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SearchUiState(
    val query: String = "",
    val suggestions: List<String> = emptyList(),
    val genres: List<String> = emptyList(),
    val selectedGenres: Set<String> = emptySet(),
    val format: CatalogFormat = CatalogFormat.ANY,
    val year: Int? = null,
    val sort: CatalogSort = CatalogSort.RELEVANCE,
    /** Null means All Libraries: search every enabled metadata catalogue. */
    val selectedSourceId: String? = null,
    val providers: List<ProviderInfo> = emptyList(),
    val results: List<Anime> = emptyList(),
    val page: Int = 0,
    val hasNextPage: Boolean = false,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val providerErrors: Map<String, String> = emptyMap(),
    val hasSearched: Boolean = false,
) {
    val hasActiveFilters: Boolean
        get() = selectedGenres.isNotEmpty() || format != CatalogFormat.ANY || year != null || sort != CatalogSort.RELEVANCE

    val selectedSourceLabel: String
        get() = if (selectedSourceId == null) {
            "All Libraries"
        } else {
            providers.firstOrNull { it.id == selectedSourceId }?.displayName ?: "All Libraries"
        }
}

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val catalogRepository: CatalogRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val _state = MutableStateFlow(
        SearchUiState(selectedGenres = setOfNotNull(savedStateHandle.get<String>(TeAmoDestinations.ARG_GENRE))),
    )
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private var searchJob: Job? = null
    private var suggestionJob: Job? = null

    init {
        viewModelScope.launch {
            catalogRepository.observeEnabledProviders().collect { providers ->
                val current = _state.value
                val nextSource = current.selectedSourceId?.takeIf { id -> providers.any { it.id == id } }
                val changed = current.providers.map { it.id } != providers.map { it.id } || nextSource != current.selectedSourceId
                _state.update { it.copy(providers = providers, selectedSourceId = nextSource) }
                if (changed) scheduleSearch(debounceMs = 0)
            }
        }
        viewModelScope.launch {
            catalogRepository.genres().onSuccess { list ->
                _state.update { it.copy(genres = list.map { genre -> genre.name }) }
            }
        }
        scheduleSearch(debounceMs = 0)
    }

    fun onQueryChange(value: String) {
        _state.update { it.copy(query = value) }
        scheduleSuggestions(value)
        scheduleSearch()
    }

    fun submitSearch() {
        _state.update { it.copy(suggestions = emptyList()) }
        scheduleSearch(debounceMs = 0)
    }

    fun applySuggestion(suggestion: String) {
        _state.update { it.copy(query = suggestion, suggestions = emptyList()) }
        scheduleSearch(debounceMs = 0)
    }

    fun toggleGenre(genre: String) {
        _state.update { current ->
            val next = if (genre in current.selectedGenres) current.selectedGenres - genre else current.selectedGenres + genre
            current.copy(selectedGenres = next)
        }
        scheduleSearch(debounceMs = 0)
    }

    fun setFormat(format: CatalogFormat) {
        _state.update { it.copy(format = format) }
        scheduleSearch(debounceMs = 0)
    }

    fun setYear(year: Int?) {
        _state.update { it.copy(year = year) }
        scheduleSearch(debounceMs = 0)
    }

    fun setSort(sort: CatalogSort) {
        _state.update { it.copy(sort = sort) }
        scheduleSearch(debounceMs = 0)
    }

    fun setSource(sourceId: String?) {
        val id = sourceId?.takeIf { candidate -> _state.value.providers.any { it.id == candidate } }
        if (id == _state.value.selectedSourceId) return
        _state.update { it.copy(selectedSourceId = id) }
        scheduleSearch(debounceMs = 0)
    }

    fun clearFilters() {
        _state.update {
            it.copy(selectedGenres = emptySet(), format = CatalogFormat.ANY, year = null, sort = CatalogSort.RELEVANCE)
        }
        scheduleSearch(debounceMs = 0)
    }

    fun retry() = scheduleSearch(debounceMs = 0)

    fun loadNextPage() {
        val current = _state.value
        if (!current.hasNextPage || current.loading || current.loadingMore) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch { runSearch(reset = false) }
    }

    private fun scheduleSuggestions(value: String) {
        suggestionJob?.cancel()
        if (value.isBlank()) {
            _state.update { it.copy(suggestions = emptyList()) }
            return
        }
        suggestionJob = viewModelScope.launch {
            delay(250)
            val suggestions = runCatching { catalogRepository.suggestions(value, 6) }.getOrDefault(emptyList())
            if (_state.value.query == value) {
                _state.update { it.copy(suggestions = suggestions.filter { it.lowercase() != value.trim().lowercase() }) }
            }
        }
    }

    private fun scheduleSearch(debounceMs: Long = 350) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (debounceMs > 0) delay(debounceMs)
            runSearch(reset = true)
        }
    }

    private suspend fun runSearch(reset: Boolean) {
        val snapshot = _state.value
        val targetPage = if (reset) 1 else snapshot.page + 1
        _state.update {
            if (reset) it.copy(loading = true, loadingMore = false, error = null)
            else it.copy(loadingMore = true, error = null)
        }
        val result = catalogRepository.search(
            query = snapshot.query,
            page = targetPage,
            genres = snapshot.selectedGenres,
            format = snapshot.format,
            year = snapshot.year,
            sort = snapshot.sort,
            sourceId = snapshot.selectedSourceId,
        )
        // Ignore results that belong to an outdated query, filter or source.
        val latest = _state.value
        if (latest.query != snapshot.query ||
            latest.selectedGenres != snapshot.selectedGenres ||
            latest.format != snapshot.format ||
            latest.year != snapshot.year ||
            latest.sort != snapshot.sort ||
            latest.selectedSourceId != snapshot.selectedSourceId
        ) {
            return
        }
        result.fold(
            onSuccess = { page ->
                _state.update { current ->
                    val merged = if (reset) {
                        page.items
                    } else {
                        (current.results + page.items).distinctBy { it.id }
                    }
                    current.copy(
                        results = merged,
                        page = page.page,
                        hasNextPage = page.hasNextPage,
                        loading = false,
                        loadingMore = false,
                        error = null,
                        providerErrors = page.providerErrors,
                        hasSearched = true,
                    )
                }
            },
            onFailure = { error ->
                _state.update {
                    it.copy(
                        loading = false,
                        loadingMore = false,
                        error = error.toUserMessage(),
                        providerErrors = emptyMap(),
                        hasSearched = true,
                    )
                }
            },
        )
    }
}
