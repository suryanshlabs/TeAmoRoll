package dev.teamoroll.android.domain.catalog

import dev.teamoroll.android.core.model.AnimeSource

/** Result from one metadata provider for a single search request. */
data class ProviderSearchOutcome(
    val provider: ProviderInfo,
    val result: Result<ProviderPage>,
)

/** One deduplicated anime with all provider records that refer to it. */
data class AggregatedHit(
    val primary: ProviderInfo,
    val anime: ProviderAnime,
    val sources: List<AnimeSource>,
    /** providerId to providerEntryId pairs for every merged source. */
    val providerEntries: List<Pair<String, String>>,
)

data class AggregatedSearchPage(
    val hits: List<AggregatedHit>,
    val page: Int,
    val hasNextPage: Boolean,
    val succeededProviderIds: List<String>,
    val failedProviders: Map<String, String>,
)

/**
 * Pure merge logic for All Libraries search.
 *
 * Providers are processed in the order given (registry priority). Each remote
 * record is matched against groups already built in this page with
 * [AnimeIdentityResolver]; incompatible formats, remake years, films and
 * independent seasons stay separate. Metadata is merged only to fill missing
 * fields, and every provider that supplied a record stays visible in `sources`.
 */
object CatalogAggregator {

    fun merge(
        outcomes: List<ProviderSearchOutcome>,
        requestedPage: Int,
    ): AggregatedSearchPage {
        val groups = mutableListOf<Group>()
        val succeeded = mutableListOf<String>()
        val failed = LinkedHashMap<String, String>()

        for (outcome in outcomes) {
            val provider = outcome.provider
            val page = outcome.result.getOrNull()
            if (page == null) {
                val error = outcome.result.exceptionOrNull()
                failed[provider.id] = error?.message?.takeIf { it.isNotBlank() }
                    ?: error?.javaClass?.simpleName
                    ?: "Request failed"
                continue
            }
            succeeded += provider.id
            for (item in page.items) {
                val candidateSet = IdentityCandidateSet(
                    mappings = emptyMap(),
                    candidates = groups.mapIndexed { index, group -> group.asCandidate(index.toLong()) },
                )
                val match = AnimeIdentityResolver.resolve(
                    providerId = provider.id,
                    remote = item,
                    existing = candidateSet,
                )
                val existingIndex = (match as? IdentityMatch.Existing)?.canonicalId?.toInt()
                if (existingIndex != null && existingIndex in groups.indices) {
                    groups[existingIndex].add(provider, item)
                } else {
                    groups += Group(provider, item)
                }
            }
        }

        val hits = groups.map { group ->
            AggregatedHit(
                primary = group.primary,
                anime = group.anime,
                sources = group.sources.toList(),
                providerEntries = group.entries.toList(),
            )
        }
        val hasNext = outcomes.any { it.result.getOrNull()?.hasNextPage == true }
        val pageNumber = outcomes.mapNotNull { it.result.getOrNull()?.page }.maxOrNull() ?: requestedPage
        return AggregatedSearchPage(
            hits = hits,
            page = pageNumber,
            hasNextPage = hasNext,
            succeededProviderIds = succeeded,
            failedProviders = failed,
        )
    }

    /** Fills blank fields of [base] from [incoming] without moving [base]'s identity. */
    fun mergeProviderAnime(base: ProviderAnime, incoming: ProviderAnime): ProviderAnime {
        val title = base.title.copy(
            romaji = base.title.romaji.ifBlank { incoming.title.romaji },
            english = base.title.english?.takeIf { it.isNotBlank() } ?: incoming.title.english,
            native = base.title.native?.takeIf { it.isNotBlank() } ?: incoming.title.native,
        )
        val primaryTitles = listOfNotNull(
            base.title.romaji,
            base.title.english,
            base.title.native,
            title.romaji,
            title.english,
            title.native,
        ).map { it.lowercase() }.toSet()
        val alternativeTitles = buildList {
            addAll(base.alternativeTitles)
            addAll(incoming.alternativeTitles)
            listOfNotNull(incoming.title.romaji, incoming.title.english, incoming.title.native).forEach { candidate ->
                if (candidate.isNotBlank() && candidate.lowercase() !in primaryTitles) add(candidate)
            }
        }.map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
        return base.copy(
            title = title,
            alternativeTitles = alternativeTitles,
            synopsis = base.synopsis.ifBlank { incoming.synopsis },
            posterUrl = base.posterUrl?.takeIf { it.isNotBlank() } ?: incoming.posterUrl,
            bannerUrl = base.bannerUrl?.takeIf { it.isNotBlank() } ?: incoming.bannerUrl,
            genres = (base.genres + incoming.genres).map { it.trim() }.filter { it.isNotBlank() }.distinct(),
            averageScore = base.averageScore ?: incoming.averageScore,
            episodeCount = base.episodeCount ?: incoming.episodeCount,
            durationMinutes = base.durationMinutes ?: incoming.durationMinutes,
            status = base.status?.takeIf { it.isNotBlank() } ?: incoming.status,
            season = base.season?.takeIf { it.isNotBlank() } ?: incoming.season,
            seasonYear = base.seasonYear ?: incoming.seasonYear,
            format = base.format?.takeIf { it.isNotBlank() } ?: incoming.format,
            studios = (base.studios + incoming.studios).map { it.trim() }.filter { it.isNotBlank() }.distinct(),
            externalLinks = (base.externalLinks + incoming.externalLinks)
                .distinctBy { it.url.trim().lowercase() },
        )
    }

    private class Group(
        val primary: ProviderInfo,
        anime: ProviderAnime,
    ) {
        var anime: ProviderAnime = anime
        val sources = mutableListOf(
            AnimeSource(
                providerId = primary.id,
                providerName = primary.displayName,
                providerEntryId = anime.providerEntryId,
                attribution = primary.attribution,
            ),
        )
        val entries = mutableListOf(primary.id to anime.providerEntryId)
        private val allTitles = mutableListOf<String>()

        init {
            collectTitles(anime)
        }

        fun add(provider: ProviderInfo, incoming: ProviderAnime) {
            // Keep the first local record as the primary, but merge metadata from
            // every provider so blank fields are filled.
            anime = mergeProviderAnime(anime, incoming)
            if (sources.none { it.providerId == provider.id }) {
                sources += AnimeSource(
                    providerId = provider.id,
                    providerName = provider.displayName,
                    providerEntryId = incoming.providerEntryId,
                    attribution = provider.attribution,
                )
                entries += provider.id to incoming.providerEntryId
            }
            collectTitles(incoming)
        }

        private fun collectTitles(record: ProviderAnime) {
            listOfNotNull(record.title.romaji, record.title.english, record.title.native).forEach {
                if (it.isNotBlank() && allTitles.none { existing -> existing.equals(it, ignoreCase = true) }) {
                    allTitles += it
                }
            }
            record.alternativeTitles.forEach {
                if (it.isNotBlank() && allTitles.none { existing -> existing.equals(it, ignoreCase = true) }) {
                    allTitles += it
                }
            }
        }

        fun asCandidate(id: Long): CanonicalCandidate = CanonicalCandidate(
            id = id,
            providerId = primary.id,
            providerEntryId = anime.providerEntryId,
            titles = allTitles.toList(),
            normalizedTitles = allTitles.map(AnimeIdentityResolver::normalizeTitle)
                .filter { it.isNotBlank() }
                .toSet(),
            year = anime.seasonYear,
            format = anime.format,
            episodeCount = anime.episodeCount,
        )
    }
}

/** Shared helper used by details merging too. */
fun mergeProviderDetails(
    base: ProviderDetail,
    incoming: ProviderDetail,
): ProviderDetail = ProviderDetail(
    anime = CatalogAggregator.mergeProviderAnime(base.anime, incoming.anime),
    relations = (base.relations + incoming.relations)
        .distinctBy { Triple(it.relationType.uppercase(), it.providerEntryId, it.title.lowercase()) },
    episodes = if (incoming.episodes.size > base.episodes.size) incoming.episodes else base.episodes,
)
