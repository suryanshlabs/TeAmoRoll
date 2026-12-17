package dev.teamoroll.android.domain.catalog

import dev.teamoroll.android.core.model.AnimeDetail
import dev.teamoroll.android.core.model.AnimePage
import dev.teamoroll.android.core.model.AnimeTitle
import dev.teamoroll.android.core.model.ExternalLink
import dev.teamoroll.android.core.model.Genre
import dev.teamoroll.android.core.model.HomeContent
import dev.teamoroll.android.core.model.TitleNormalizer
import kotlinx.coroutines.flow.Flow

enum class CatalogSort(val label: String) {
    RELEVANCE("Best match"),
    POPULARITY("Most popular"),
    SCORE("Highest score"),
    NEWEST("Newest"),
    TITLE("Title A-Z"),
}

enum class TopCategory { TRENDING, POPULAR, TOP_RATED, RECENT }

enum class CatalogFormat(val label: String, val apiValue: String?) {
    ANY("Any format", null),
    TV("TV", "TV"),
    MOVIE("Movie", "MOVIE"),
    OVA("OVA", "OVA"),
    ONA("ONA", "ONA"),
    SPECIAL("Special", "SPECIAL"),
    TV_SHORT("TV Short", "TV_SHORT"),
    MUSIC("Music", "MUSIC"),
}

data class ProviderAnime(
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
)

data class ProviderRelation(
    val relationType: String,
    val providerEntryId: String,
    val title: String,
    val format: String?,
    val year: Int?,
)

data class ProviderEpisode(
    val number: Int,
    val title: String? = null,
    val thumbnailUrl: String? = null,
)

data class ProviderDetail(
    val anime: ProviderAnime,
    val relations: List<ProviderRelation> = emptyList(),
    val episodes: List<ProviderEpisode> = emptyList(),
)

data class ProviderPage(
    val items: List<ProviderAnime>,
    val page: Int,
    val hasNextPage: Boolean,
)

data class ProviderHome(
    val featured: List<ProviderAnime>,
    val trending: List<ProviderAnime>,
    val popular: List<ProviderAnime>,
    val recent: List<ProviderAnime>,
    val genres: List<String>,
)

data class ProviderInfo(
    val id: String,
    val displayName: String,
    val attribution: String,
    val enabled: Boolean,
    val note: String? = null,
    /** False for retired or non-functional services that are shown for information only. */
    val available: Boolean = true,
    /** Enabled when the user has never changed the library switches. */
    val defaultEnabled: Boolean = enabled,
    val termsUrl: String? = null,
    val websiteUrl: String? = null,
)

/**
 * A replaceable metadata provider. Implementations must only use documented,
 * permissible endpoints and must not invent availability.
 */
interface AnimeMetadataProvider {
    val info: ProviderInfo
    suspend fun home(): ProviderHome
    suspend fun search(
        query: String,
        page: Int,
        perPage: Int,
        genres: List<String>,
        format: String?,
        year: Int?,
        sort: CatalogSort,
    ): ProviderPage

    suspend fun top(category: TopCategory, page: Int, perPage: Int): ProviderPage
    suspend fun details(providerEntryId: String): ProviderDetail
    suspend fun genres(): List<String>
}

/**
 * Registry of metadata catalogues only. Playback providers live in the separate
 * AuthorizedPlaybackProviderRegistry and are never mixed with metadata.
 */
class AnimeMetadataProviderRegistry(
    private val providers: List<AnimeMetadataProvider>,
) {
    private val index: Map<String, AnimeMetadataProvider> = providers.associateBy { it.info.id }

    fun all(): List<AnimeMetadataProvider> = providers

    fun byId(id: String): AnimeMetadataProvider? = index[id]

    fun infos(): List<ProviderInfo> = providers.map { it.info }

    fun active(enabledIds: Set<String>): List<AnimeMetadataProvider> =
        providers.filter { it.info.available && it.info.id in enabledIds }

    fun defaultEnabledIds(): Set<String> =
        providers.filter { it.info.available && it.info.defaultEnabled }.map { it.info.id }.toSet()
}

interface CatalogRepository {
    val metadataSourceName: String

    /** All known metadata providers, including informational unavailable rows. */
    fun providers(): List<ProviderInfo>

    /** Providers enabled in Settings, in registry order. Disabled providers get no requests. */
    fun observeEnabledProviders(): Flow<List<ProviderInfo>>

    /** Last known failure message per metadata source. Cleared when the source succeeds again. */
    fun observeProviderHealth(): Flow<Map<String, String>>

    suspend fun home(forceRefresh: Boolean = false): Result<HomeContent>

    /**
     * Searches the selected source, or every enabled provider when [sourceId] is null
     * ("All Libraries"), merges duplicates, and returns partial results on failure.
     */
    suspend fun search(
        query: String,
        page: Int,
        genres: Set<String> = emptySet(),
        format: CatalogFormat = CatalogFormat.ANY,
        year: Int? = null,
        sort: CatalogSort = CatalogSort.RELEVANCE,
        sourceId: String? = null,
    ): Result<AnimePage>

    suspend fun details(animeId: Long, forceRefresh: Boolean = false): Result<AnimeDetail>
    suspend fun genres(): Result<List<Genre>>
    suspend fun suggestions(prefix: String, limit: Int = 8): List<String>
    suspend fun cachedAnime(animeId: Long): dev.teamoroll.android.core.model.Anime?
}

/** Successful identity match between a remote record and a local canonical row. */
sealed interface IdentityMatch {
    data class Existing(val canonicalId: Long, val confidence: Double, val reason: String) : IdentityMatch
    data object New : IdentityMatch
}

data class CanonicalCandidate(
    val id: Long,
    val providerId: String,
    val providerEntryId: String,
    val titles: List<String>,
    val normalizedTitles: Set<String>,
    val year: Int?,
    val format: String?,
    val episodeCount: Int?,
)

class IdentityCandidateSet(
    val mappings: Map<String, Long>,
    val candidates: List<CanonicalCandidate>,
)

/**
 * Canonical anime identity resolver. Matching order:
 * 1. Known provider mapping.
 * 2. Exact normalised primary title.
 * 3. Exact normalised alternative title.
 * 4. Title + year + format.
 * 5. Confidence based fuzzy title matching (never across different formats or clear year conflicts).
 */
object AnimeIdentityResolver {
    fun normalizeTitle(raw: String): String = TitleNormalizer.normalizeTitle(raw)

    fun stripSeasonSuffix(raw: String): String = TitleNormalizer.stripSeasonSuffix(raw)

    fun resolve(
        providerId: String,
        remote: ProviderAnime,
        existing: IdentityCandidateSet,
        preferredCanonicalId: Long? = null,
    ): IdentityMatch {
        val mappingKey = "$providerId:${remote.providerEntryId}"
        existing.mappings[mappingKey]?.let {
            return IdentityMatch.Existing(it, 1.0, "provider-mapping")
        }
        if (preferredCanonicalId != null && existing.candidates.any { it.id == preferredCanonicalId }) {
            return IdentityMatch.Existing(preferredCanonicalId, 1.0, "preferred-canonical")
        }

        val remoteTitles = buildList {
            add(remote.title.romaji)
            remote.title.english?.let(::add)
            remote.title.native?.let(::add)
            addAll(remote.alternativeTitles)
        }.filter { it.isNotBlank() }
        val remoteNormalized = remoteTitles.map(::normalizeTitle).filter { it.isNotBlank() }.toSet()
        val remotePrimary = normalizeTitle(remote.title.romaji).ifBlank { normalizeTitle(remote.title.display) }
        val remoteYear = remote.seasonYear
        val remoteFormat = remote.format?.uppercase()?.trim()

        fun formatsCompatible(candidate: CanonicalCandidate): Boolean {
            val cf = candidate.format?.uppercase()?.trim()
            return cf == null || remoteFormat == null || cf == remoteFormat
        }

        // Remakes and different adaptations can share an exact title. When both
        // records have a known year, the years must agree before any merge.
        fun yearsAgree(candidate: CanonicalCandidate): Boolean {
            val cy = candidate.year
            return cy == null || remoteYear == null || cy == remoteYear
        }

        // 2. Exact normalised primary title against existing titles.
        existing.candidates.firstOrNull { c ->
            c.normalizedTitles.contains(remotePrimary) && formatsCompatible(c) && yearsAgree(c)
        }?.let { return IdentityMatch.Existing(it.id, 0.96, "exact-title") }

        // 3. Alternative title match.
        existing.candidates.firstOrNull { c ->
            c.normalizedTitles.any { remoteNormalized.contains(it) } && formatsCompatible(c) && yearsAgree(c)
        }?.let { return IdentityMatch.Existing(it.id, 0.9, "alternative-title") }

        // 4. Title + year + format (primary title without season suffix).
        val remoteBase = stripSeasonSuffix(remote.title.romaji)
        existing.candidates.firstOrNull { c ->
            val bases = c.titles.map { stripSeasonSuffix(it) }.toSet()
            remoteBase.isNotBlank() && bases.contains(remoteBase) &&
                remoteYear != null && c.year == remoteYear && formatsCompatible(c)
        }?.let { return IdentityMatch.Existing(it.id, 0.88, "title-year-format") }

        // 5. Confidence-based fuzzy matching. A fuzzy match must agree on format,
        // must not have a clear year conflict, and must not be a different season.
        var best: CanonicalCandidate? = null
        var bestScore = 0.0
        for (candidate in existing.candidates) {
            if (!formatsCompatible(candidate)) continue
            if (candidate.year != null && remoteYear != null && candidate.year != remoteYear) continue
            val candidatePrimary = candidate.titles.firstOrNull()?.let(::stripSeasonSuffix) ?: continue
            for (title in remoteTitles) {
                val score = similarity(stripSeasonSuffix(title), candidatePrimary)
                if (score > bestScore) {
                    bestScore = score
                    best = candidate
                }
            }
        }
        if (best != null && bestScore >= 0.93) {
            return IdentityMatch.Existing(best.id, bestScore, "fuzzy-title")
        }
        return IdentityMatch.New
    }

    /** Dice coefficient over bigrams. Works for Latin and non-Latin scripts. */
    fun similarity(a: String, b: String): Double {
        val x = a.filter { it.isLetterOrDigit() }
        val y = b.filter { it.isLetterOrDigit() }
        if (x.isEmpty() || y.isEmpty()) return 0.0
        if (x == y) return 1.0
        if (x.length < 2 || y.length < 2) return 0.0
        val first = HashMap<String, Int>()
        for (i in 0 until x.length - 1) {
            val gram = x.substring(i, i + 2)
            first[gram] = (first[gram] ?: 0) + 1
        }
        var overlap = 0
        for (i in 0 until y.length - 1) {
            val gram = y.substring(i, i + 2)
            val count = first[gram] ?: 0
            if (count > 0) {
                overlap++
                first[gram] = count - 1
            }
        }
        return (2.0 * overlap) / ((x.length - 1) + (y.length - 1))
    }
}
