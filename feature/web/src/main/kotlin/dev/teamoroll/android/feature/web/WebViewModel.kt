package dev.teamoroll.android.feature.web

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.teamoroll.android.domain.storage.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class WebSite(
    val id: String,
    val name: String,
    val url: String,
    val description: String,
    val isUserAdded: Boolean,
    val isBookmarked: Boolean,
)

data class WebUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
    val sites: List<WebSite> = emptyList(),
)

@HiltViewModel
class WebViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(WebUiState())
    val state: StateFlow<WebUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun refresh() = load()

    private fun load() {
        viewModelScope.launch {
            _state.update {
                it.copy(loading = it.sites.isEmpty() && !it.refreshing, refreshing = it.sites.isNotEmpty(), error = null)
            }
            try {
                val settings = settingsRepository.settings.first()
                val bookmarkedIds = (settings.websiteBookmarks ?: emptySet()).map { it.trim() }.filter { it.isNotBlank() }.toSet()
                val userSites = (settings.userWebsites ?: emptyList()).map { it.trim() }.filter { it.isNotBlank() }
                val all = mutableListOf<WebSite>()
                for (site in CURATED_SITES) {
                    all += site.copy(isBookmarked = site.id in bookmarkedIds)
                }
                for (url in userSites) {
                    val existing = all.firstOrNull { it.url == url }
                    if (existing != null) {
                        all += existing.copy(isUserAdded = true, isBookmarked = true)
                    } else {
                        all += WebSite(
                            id = "user-${url.hashCode()}",
                            name = url.substringAfter("://").substringBefore("/", "-"),
                            url = url,
                            description = "User-added website",
                            isUserAdded = true,
                            isBookmarked = true,
                        )
                    }
                }
                _state.update { it.copy(loading = false, refreshing = false, sites = all.sortedBy { it.name.lowercase() }) }
            } catch (e: Exception) {
                _state.update {
                    it.copy(loading = false, refreshing = false, error = e.message ?: "Could not load websites")
                }
            }
        }
    }

    fun toggleBookmark(id: String) {
        viewModelScope.launch {
            val current = _state.value.sites.firstOrNull { it.id == id }
            if (current == null) return@launch
            val bookmarked = current.isBookmarked
            settingsRepository.setWebsiteBookmark(id, !bookmarked)
            _state.update {
                it.copy(sites = it.sites.map { s -> if (s.id == id) s.copy(isBookmarked = !bookmarked) else s })
            }
        }
    }

    fun removeSite(site: WebSite?) {
        if (site == null || !site.isUserAdded) return
        viewModelScope.launch {
            settingsRepository.removeUserWebsite(site.url)
            _state.update {
                it.copy(sites = it.sites.filter { it.url != site.url })
            }
        }
    }

    companion object {
        private val CURATED_SITES = listOf(
            WebSite("web-github", "GitHub", "https://github.com", "Hosting for code and projects", false, false),
            WebSite("web-mihon", "Mihon", "https://mihonapp.com", "Mihon reading app project", false, false),
            WebSite("web-anilist", "AniList", "https://anilist.co", "Anime and manga tracking", false, false),
            WebSite("web-myanimelist", "MyAnimeList", "https://myanimelist.net", "Anime and manga database", false, false),
            WebSite("web-kitsu", "Kitsu", "https://kitsu.io", "Anime and manga tracking", false, false),
        )
    }
}
