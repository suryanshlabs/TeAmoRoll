package dev.teamoroll.android.core.model

data class AnimeTitle(
    val romaji: String,
    val english: String? = null,
    val native: String? = null,
) {
    val display: String
        get() = english?.takeIf { it.isNotBlank() } ?: romaji
}

data class ExternalLink(
    val site: String,
    val url: String,
    val type: String = "STREAMING",
)

data class AnimeSource(
    val providerId: String,
    val providerName: String,
    val providerEntryId: String,
    val attribution: String = "",
)

data class Anime(
    val id: Long,
    val providerId: String,
    val providerEntryId: String,
    val title: AnimeTitle,
    val alternativeTitles: List<String> = emptyList(),
    val synopsis: String = "",
    val posterUrl: String? = null,
    val bannerUrl: String? = null,
    val genres: List<String> = emptyList(),
    val averageScore: Int? = null,
    val episodeCount: Int? = null,
    val durationMinutes: Int? = null,
    val status: String? = null,
    val season: String? = null,
    val seasonYear: Int? = null,
    val format: String? = null,
    val studios: List<String> = emptyList(),
    val externalLinks: List<ExternalLink> = emptyList(),
    val sources: List<AnimeSource> = emptyList(),
) {
    val displayTitle: String get() = title.display
    val isMovie: Boolean get() = format.equals("MOVIE", ignoreCase = true)
    val providerCount: Int get() = sources.size
}

data class AnimeRelation(
    val relationType: String,
    val relatedAnimeId: Long?,
    val relatedProviderEntryId: String?,
    val title: String,
    val format: String?,
    val year: Int?,
)

data class Episode(
    val animeId: Long,
    val number: Int,
    val title: String? = null,
    val thumbnailUrl: String? = null,
)

enum class EpisodeWatchState { UNWATCHED, IN_PROGRESS, WATCHED }

data class AnimeDetail(
    val anime: Anime,
    val relations: List<AnimeRelation> = emptyList(),
    val episodes: List<Episode> = emptyList(),
    val metadataSource: String,
    val sources: List<AnimeSource> = emptyList(),
)

data class AnimePage(
    val items: List<Anime>,
    val page: Int,
    val hasNextPage: Boolean,
    /** Providers that failed for this page. Other providers still returned results. */
    val providerErrors: Map<String, String> = emptyMap(),
)

data class Genre(val name: String, val count: Int? = null)

data class HomeContent(
    val featured: List<Anime>,
    val trending: List<Anime>,
    val popular: List<Anime>,
    val recent: List<Anime>,
    val genres: List<Genre>,
    val metadataSource: String,
    val fromCache: Boolean = false,
)
