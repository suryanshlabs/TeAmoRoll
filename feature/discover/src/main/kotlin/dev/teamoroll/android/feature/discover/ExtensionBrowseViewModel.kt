package dev.teamoroll.android.feature.discover

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.JsonArray
import com.google.gson.JsonParser
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.teamoroll.android.core.navigation.TeAmoDestinations
import dev.teamoroll.android.domain.extension.ContentCategory
import dev.teamoroll.android.domain.extension.ExtensionCatalogRepository
import dev.teamoroll.android.domain.extension.SourceEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SourceListItem(
    val id: String,
    val title: String,
    val cover: String = "",
    val url: String = "",
)

data class SourceChapter(
    val id: String,
    val title: String,
    val number: String = "",
    val url: String = "",
)

fun categoryFromRouteId(routeId: String): ContentCategory? = when (routeId) {
    TeAmoDestinations.CATEGORY_MANGA, TeAmoDestinations.CATEGORY_READ -> ContentCategory.MANGA
    TeAmoDestinations.CATEGORY_MANHWA -> ContentCategory.MANHWA
    TeAmoDestinations.CATEGORY_MANHWA_18 -> ContentCategory.MANHWA_18
    TeAmoDestinations.CATEGORY_MANHUA -> ContentCategory.MANHUA
    TeAmoDestinations.CATEGORY_WEBTOON -> ContentCategory.WEBTOON
    TeAmoDestinations.CATEGORY_COMICS -> ContentCategory.COMICS
    TeAmoDestinations.CATEGORY_LIGHT_NOVEL -> ContentCategory.LIGHT_NOVEL
    TeAmoDestinations.CATEGORY_WEB, TeAmoDestinations.CATEGORY_ANIME_WEB -> ContentCategory.ANIME_WEB
    TeAmoDestinations.CATEGORY_WATCH, TeAmoDestinations.CATEGORY_ANIME_SCRAPER -> ContentCategory.ANIME_SCRAPER
    TeAmoDestinations.CATEGORY_LIVE_TV, TeAmoDestinations.CATEGORY_ANIME_API -> ContentCategory.ANIME_API
    else -> null
}

@HiltViewModel
class CategorySourcesViewModel @Inject constructor(
    repository: ExtensionCatalogRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val routeCategoryId: String = savedStateHandle[TeAmoDestinations.ARG_CATEGORY] ?: ""
    val category: ContentCategory? = categoryFromRouteId(routeCategoryId)
    val title: String = category?.label ?: "Sources"

    val sources: StateFlow<List<SourceEntry>> = repository.sourceEntries
        .map { entries -> entries.filter { entry -> category != null && category in entry.categories } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

data class SourceBrowseUiState(
    val sourceName: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    val items: List<SourceListItem> = emptyList(),
    val query: String = "",
    val detailsTitle: String? = null,
    val detailsDescription: String? = null,
    val detailsCover: String? = null,
    val chapters: List<SourceChapter> = emptyList(),
    val pages: List<String> = emptyList(),
    val readerOpen: Boolean = false,
    val message: String? = null,
)

@HiltViewModel
class SourceBrowseViewModel @Inject constructor(
    private val repository: ExtensionCatalogRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val sourceId: String = savedStateHandle[TeAmoDestinations.ARG_SOURCE_ID] ?: ""
    private val categoryId: String = savedStateHandle[TeAmoDestinations.ARG_CATEGORY] ?: ""
    private val category: ContentCategory? = categoryFromRouteId(categoryId)

    private val _state = MutableStateFlow(SourceBrowseUiState())
    val state: StateFlow<SourceBrowseUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val source = repository.sourceEntries.first().firstOrNull { it.id == sourceId }
            _state.update { it.copy(sourceName = source?.name.orEmpty()) }
            loadPopular()
        }
    }

    fun loadPopular() = runAction("popular") { query(sourceId, "popular", "1") }

    fun search(query: String) {
        _state.update { it.copy(query = query) }
        runAction("search") { query(sourceId, "search", query, "1") }
    }

    private fun runAction(label: String, block: suspend () -> Result<String>) {
        _state.update { it.copy(loading = true, error = null, message = null) }
        viewModelScope.launch {
            block().fold(
                onSuccess = { json ->
                    val items = parseItems(json)
                    _state.update {
                        it.copy(loading = false, items = items, error = if (items.isEmpty()) "No results." else null)
                    }
                },
                onFailure = { error ->
                    _state.update { it.copy(loading = false, error = error.message ?: "Could not load $label.") }
                },
            )
        }
    }

    fun openItem(item: SourceListItem) {
        _state.update {
            it.copy(
                loading = true,
                error = null,
                detailsTitle = item.title,
                detailsDescription = null,
                detailsCover = item.cover.ifBlank { null },
                chapters = emptyList(),
                message = null,
            )
        }
        viewModelScope.launch {
            val detailsResult = repository.querySource(sourceId, "details", item.id)
            val chaptersResult = repository.querySource(sourceId, "chapters", item.id)
            detailsResult.onSuccess { json ->
                val obj = runCatching { JsonParser.parseString(json).asJsonObject }.getOrNull()
                if (obj != null) {
                    _state.update {
                        it.copy(
                            detailsTitle = obj.get("title")?.takeIf { t -> !t.isJsonNull }?.asString ?: item.title,
                            detailsDescription = obj.get("description")?.takeIf { d -> !d.isJsonNull }?.asString,
                            detailsCover = obj.get("cover")?.takeIf { c -> !c.isJsonNull && c.asString.isNotBlank() }?.asString
                                ?: item.cover.ifBlank { null },
                        )
                    }
                }
            }
            chaptersResult.fold(
                onSuccess = { json ->
                    val chapters = parseChapters(json)
                    _state.update {
                        it.copy(
                            loading = false,
                            chapters = chapters,
                            error = if (chapters.isEmpty()) "This source returned no chapters or episodes." else null,
                        )
                    }
                },
                onFailure = { error ->
                    _state.update { it.copy(loading = false, error = error.message ?: "Could not load chapter list.") }
                },
            )
        }
    }

    /** Returns a playable stream URL for anime chapters, or opens pages for reading. */
    fun openChapter(chapter: SourceChapter, onPlay: (String, String) -> Unit, onOpenWeb: (String) -> Unit) {
        _state.update { it.copy(loading = true, error = null, message = null) }
        viewModelScope.launch {
            when (category) {
                ContentCategory.ANIME_WEB -> {
                    val url = if (chapter.url.isNotBlank()) chapter.url else {
                        repository.querySource(sourceId, "streamUrl", chapter.id).getOrNull().orEmpty()
                    }
                    _state.update { it.copy(loading = false) }
                    if (url.isNotBlank()) onOpenWeb(url) else _state.update { it.copy(error = "No page URL for this episode.") }
                }
                ContentCategory.ANIME_SCRAPER, ContentCategory.ANIME_API -> {
                    val result = repository.querySource(sourceId, "streamUrl", chapter.id)
                    val streamUrl = result.getOrNull().orEmpty()
                    _state.update { it.copy(loading = false) }
                    if (streamUrl.isNotBlank()) {
                        onPlay(streamUrl, "${_state.value.detailsTitle ?: _state.value.sourceName} - ${chapter.title}")
                    } else {
                        _state.update {
                            it.copy(
                                error = "No direct HLS/MP4 stream was found. Open the episode page in the WebView stack instead.",
                                message = chapter.url.ifBlank { null },
                            )
                        }
                    }
                }
                null -> _state.update { it.copy(loading = false, error = "Unknown content category.") }
                else -> {
                    // Reading categories: fetch page images (or page URLs) and open the reader.
                    val result = repository.querySource(sourceId, "pages", chapter.id)
                    result.fold(
                        onSuccess = { json ->
                            val pages = parsePages(json)
                            _state.update {
                                it.copy(
                                    loading = false,
                                    pages = pages,
                                    readerOpen = pages.isNotEmpty(),
                                    error = if (pages.isEmpty()) "No pages returned for this chapter." else null,
                                )
                            }
                            // A page URL that is not an image (for example a web novel) opens in the browser reader.
                            val first = pages.firstOrNull()
                            if (pages.size == 1 && first != null && !looksLikeImage(first)) {
                                onOpenWeb(first)
                                _state.update { it.copy(readerOpen = false) }
                            }
                        },
                        onFailure = { error ->
                            _state.update { it.copy(loading = false, error = error.message ?: "Could not load pages.") }
                        },
                    )
                }
            }
        }
    }

    fun closeReader() = _state.update { it.copy(readerOpen = false) }

    fun openChapterInWeb(chapter: SourceChapter, onOpenWeb: (String) -> Unit) {
        if (chapter.url.isNotBlank()) onOpenWeb(chapter.url)
    }

    fun clearMessage() = _state.update { it.copy(message = null) }

    private suspend fun query(sourceId: String, action: String, arg1: String = "", arg2: String = ""): Result<String> =
        repository.querySource(sourceId, action, arg1, arg2)

    private fun parseItems(json: String): List<SourceListItem> = runCatching {
        val array = JsonParser.parseString(json).asJsonArray
        array.mapNotNull { element ->
            val obj = runCatching { element.asJsonObject }.getOrNull() ?: return@mapNotNull null
            val id = obj.get("id")?.takeIf { it.isJsonPrimitive }?.asString ?: return@mapNotNull null
            SourceListItem(
                id = id,
                title = obj.get("title")?.takeIf { it.isJsonPrimitive }?.asString ?: id,
                cover = obj.get("cover")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty(),
                url = obj.get("url")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty(),
            )
        }
    }.getOrDefault(emptyList())

    private fun parseChapters(json: String): List<SourceChapter> = runCatching {
        val array = JsonParser.parseString(json).asJsonArray
        array.mapNotNull { element ->
            val obj = runCatching { element.asJsonObject }.getOrNull() ?: return@mapNotNull null
            val id = obj.get("id")?.takeIf { it.isJsonPrimitive }?.asString ?: return@mapNotNull null
            SourceChapter(
                id = id,
                title = obj.get("title")?.takeIf { it.isJsonPrimitive }?.asString ?: id,
                number = obj.get("number")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty(),
                url = obj.get("url")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty(),
            )
        }
    }.getOrDefault(emptyList())

    private fun parsePages(json: String): List<String> = runCatching {
        val obj = JsonParser.parseString(json).asJsonObject
        val array: JsonArray = obj.getAsJsonArray("pages") ?: return emptyList()
        array.mapNotNull { it.takeIf { e -> e.isJsonPrimitive }?.asString }
    }.getOrDefault(emptyList())

    private fun looksLikeImage(url: String): Boolean {
        val path = url.substringBefore('?').lowercase()
        return path.endsWith(".jpg") || path.endsWith(".jpeg") || path.endsWith(".png") ||
            path.endsWith(".webp") || path.endsWith(".gif")
    }

    companion object {
        val ARG_SOURCE_ID = TeAmoDestinations.ARG_SOURCE_ID
    }
}
