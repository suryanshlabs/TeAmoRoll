package dev.teamoroll.android.data.catalog

import com.google.gson.Gson
import dev.teamoroll.android.core.common.HtmlText
import dev.teamoroll.android.core.model.AnimeTitle
import dev.teamoroll.android.domain.catalog.AnimeMetadataProvider
import dev.teamoroll.android.domain.catalog.CatalogProviderIds
import dev.teamoroll.android.domain.catalog.CatalogSort
import dev.teamoroll.android.domain.catalog.MetadataException
import dev.teamoroll.android.domain.catalog.ProviderAnime
import dev.teamoroll.android.domain.catalog.ProviderDetail
import dev.teamoroll.android.domain.catalog.ProviderEpisode
import dev.teamoroll.android.domain.catalog.ProviderHome
import dev.teamoroll.android.domain.catalog.ProviderInfo
import dev.teamoroll.android.domain.catalog.ProviderPage
import dev.teamoroll.android.domain.catalog.ProviderRelation
import dev.teamoroll.android.domain.catalog.TopCategory
import dev.teamoroll.android.core.network.KitsuApi
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import kotlin.math.roundToInt

/**
 * Kitsu JSON:API metadata adapter.
 *
 * Verified against https://hummingbird-me.github.io/api-docs and live public
 * GET responses on 2026-12-16:
 * - Base https://kitsu.io/api/edge/, public catalogue reads need no key
 * - Page size max 20; offset pagination; include=categories returns category names
 * - Kitsu publishes no rate limit; requests are spaced to one per second
 * - Kitsu terms allow personal non-commercial use and say API use is subject to
 *   separate terms available on request. The library is read-only, uses no
 *   account or OAuth, and can be disabled in Settings > Manage libraries.
 */
class KitsuProvider @Inject constructor(
    private val api: KitsuApi,
    private val gson: Gson,
) : AnimeMetadataProvider {

    override val info = ProviderInfo(
        id = CatalogProviderIds.KITSU,
        displayName = "Kitsu",
        attribution = "Anime metadata by Kitsu (unofficial). TeAmoRoll is not affiliated with Kitsu.",
        enabled = true,
        defaultEnabled = true,
        available = true,
        note = "Public read-only JSON:API catalogue GETs only. No account, user library or OAuth is used. Requests are spaced to one per second. Kitsu's terms permit personal non-commercial use and mention separate API terms on request; turn this library off if you prefer only Tenrai.",
        termsUrl = "https://kitsu.io/terms",
        websiteUrl = "https://kitsu.io/",
    )

    private val genreCache = AtomicReference<List<String>?>(null)

    override suspend fun home(): ProviderHome {
        val featured = list(includeParams() + mapOf("sort" to "-averageRating", "page[limit]" to "6")).items
        val trending = list(includeParams() + mapOf("sort" to "-userCount", "page[limit]" to "12")).items
        val popular = list(includeParams() + mapOf("sort" to "-favoritesCount", "page[limit]" to "12")).items
        val recent = list(includeParams() + mapOf("sort" to "-startDate", "page[limit]" to "12")).items
        val genres = runCatching { genres() }.getOrDefault(emptyList())
        return ProviderHome(
            featured = featured,
            trending = trending,
            popular = popular,
            recent = recent,
            genres = genres,
        )
    }

    override suspend fun search(
        query: String,
        page: Int,
        perPage: Int,
        genres: List<String>,
        format: String?,
        year: Int?,
        sort: CatalogSort,
    ): ProviderPage {
        val safePage = page.coerceAtLeast(1)
        val limit = perPage.coerceIn(1, 20)
        val params = linkedMapOf(
            "page[limit]" to limit.toString(),
            "page[offset]" to ((safePage - 1) * limit).toString(),
            "include" to "categories",
        )
        val trimmed = query.trim().take(200)
        if (trimmed.isNotEmpty()) params["filter[text]"] = trimmed
        val sortValue = when (sort) {
            CatalogSort.RELEVANCE -> if (trimmed.isEmpty()) "-userCount" else null
            CatalogSort.POPULARITY -> "-userCount"
            CatalogSort.SCORE -> "-averageRating"
            CatalogSort.NEWEST -> "-startDate"
            CatalogSort.TITLE -> "canonicalTitle"
        }
        if (sortValue != null) params["sort"] = sortValue
        val pageResult = list(params)
        val normalizedFormat = format?.trim()?.uppercase()?.takeIf { it.isNotEmpty() && it != "ANY" }
        val filtered = pageResult.items.filter { anime ->
            (normalizedFormat == null || anime.format.equals(normalizedFormat, ignoreCase = true)) &&
                (year == null || anime.seasonYear == year) &&
                (genres.isEmpty() || genres.all { wanted -> anime.genres.any { it.equals(wanted, ignoreCase = true) } })
        }
        return ProviderPage(items = filtered, page = safePage, hasNextPage = pageResult.hasNextPage)
    }

    override suspend fun top(category: TopCategory, page: Int, perPage: Int): ProviderPage {
        val safePage = page.coerceAtLeast(1)
        val limit = perPage.coerceIn(1, 20)
        val sort = when (category) {
            TopCategory.TRENDING -> "-userCount"
            TopCategory.POPULAR -> "-userCount"
            TopCategory.TOP_RATED -> "-averageRating"
            TopCategory.RECENT -> "-startDate"
        }
        val params = mapOf(
            "page[limit]" to limit.toString(),
            "page[offset]" to ((safePage - 1) * limit).toString(),
            "include" to "categories",
            "sort" to sort,
        )
        return list(params).copy(page = safePage)
    }

    override suspend fun details(providerEntryId: String): ProviderDetail {
        val id = providerEntryId.trim().takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
            ?: throw MetadataException("The Kitsu anime ID is not valid.")
        val response = providerRequest("Kitsu", { element -> gson.fromJson(element, KitsuDetailResponse::class.java) }) {
            api.animeDetail(id, mapOf("include" to "categories,mediaRelationships.destination"))
        }
        val resource = response.data ?: throw MetadataException("Anime was not found on Kitsu.")
        val included = response.included.orEmpty()
        val includedById = included.filter { it.type == "anime" }.associateBy { it.id }
        val relations = included.filter { it.type == "mediaRelationships" }.mapNotNull { relation ->
            val role = relation.attributes?.role?.trim()?.takeIf { it.isNotEmpty() } ?: "related"
            val destinationId = relation.relationships?.destination?.data?.id ?: return@mapNotNull null
            val destination = includedById[destinationId] ?: return@mapNotNull null
            val title = destination.attributes?.canonicalTitle?.trim()?.takeIf { it.isNotEmpty() }
                ?: return@mapNotNull null
            ProviderRelation(
                relationType = role.uppercase().replace(' ', '_'),
                providerEntryId = destinationId,
                title = title,
                format = normalizeFormat(destination.attributes?.subtype),
                year = destination.attributes?.startDate?.take(4)?.toIntOrNull(),
            )
        }.distinctBy { Triple(it.relationType, it.providerEntryId, it.title) }
        val anime = mapResource(resource, included) ?: throw MetadataException("Kitsu returned an incomplete anime record.")
        val count = anime.episodeCount?.coerceAtMost(3_000) ?: 0
        return ProviderDetail(
            anime = anime,
            relations = relations,
            episodes = (1..count).map { ProviderEpisode(number = it) },
        )
    }

    override suspend fun genres(): List<String> {
        genreCache.get()?.let { cached -> if (cached.isNotEmpty()) return cached }
        val names = linkedSetOf<String>()
        var offset = 0
        var pages = 0
        while (pages < 8) {
            val response = providerRequest("Kitsu", { element -> gson.fromJson(element, KitsuGenreResponse::class.java) }) {
                api.genres(mapOf("page[limit]" to "20", "page[offset]" to offset.toString()))
            }
            response.data.orEmpty().forEach { genre ->
                genre.attributes?.name?.trim()?.takeIf { it.isNotEmpty() }?.let { names += it }
            }
            pages++
            if (response.links?.next.isNullOrBlank() || response.data.isNullOrEmpty()) break
            offset += 20
        }
        val result = names.toList()
        if (result.isNotEmpty()) genreCache.set(result)
        return result
    }

    private suspend fun list(params: Map<String, String>): ProviderPage {
        val response = providerRequest("Kitsu", { element -> gson.fromJson(element, KitsuListResponse::class.java) }) {
            api.anime(params)
        }
        val included = response.included.orEmpty()
        val items = response.data.orEmpty().mapNotNull { mapResource(it, included) }
        val offset = params["page[offset]"]?.toIntOrNull() ?: 0
        val limit = params["page[limit]"]?.toIntOrNull()?.takeIf { it > 0 } ?: 20
        return ProviderPage(
            items = items,
            page = offset / limit + 1,
            hasNextPage = !response.links?.next.isNullOrBlank(),
        )
    }

    private fun includeParams(): Map<String, String> = mapOf("include" to "categories")

    internal fun mapResource(resource: KitsuAnimeResource, included: List<KitsuIncluded>): ProviderAnime? {
        val attrs = resource.attributes ?: return null
        if (resource.id.isBlank()) return null
        val canonical = attrs.canonicalTitle?.trim().orEmpty()
        val titlesMap = attrs.titles.orEmpty()
        val romaji = titlesMap["en_jp"]?.trim()?.takeIf { it.isNotEmpty() }
            ?: titlesMap["ja_jp"]?.trim()?.takeIf { it.isNotEmpty() }
            ?: canonical
        val english = titlesMap["en"]?.trim()?.takeIf { it.isNotEmpty() }
            ?: titlesMap["en_us"]?.trim()?.takeIf { it.isNotEmpty() }
            ?: canonical.takeIf { it.isNotEmpty() && !it.equals(romaji, ignoreCase = true) }
        val native = titlesMap["ja_jp"]?.trim()?.takeIf { it.isNotEmpty() }
        if (romaji.isEmpty() && english == null && native == null) return null
        val primary = romaji.ifEmpty { english ?: native ?: "Untitled" }
        val categoryById = included.filter { it.type == "categories" }
            .associate { it.id to it.attributes?.title?.trim() }
        val genres = resource.relationships?.categories?.data.orEmpty()
            .mapNotNull { categoryById[it.id] }
            .filter { it.isNotEmpty() }
            .distinct()
        val altTitles = buildList {
            attrs.abbreviatedTitles.orEmpty().forEach { if (it.isNotBlank()) add(it.trim()) }
            titlesMap.values.forEach { if (it.isNotBlank() && !it.equals(primary, ignoreCase = true)) add(it.trim()) }
        }.filter { it.isNotBlank() && it.length <= 160 }.distinctBy { it.lowercase() }
        val synopsis = HtmlText.toPlainText(attrs.synopsis ?: attrs.description)
        val score = attrs.averageRating?.toDoubleOrNull()?.let { it.roundToInt().coerceIn(0, 100) }
        val poster = attrs.posterImage?.large ?: attrs.posterImage?.original ?: attrs.posterImage?.medium
        val banner = attrs.coverImage?.large ?: attrs.coverImage?.original
        return ProviderAnime(
            providerEntryId = resource.id,
            title = AnimeTitle(romaji = primary, english = english, native = native),
            alternativeTitles = altTitles,
            synopsis = synopsis,
            posterUrl = poster,
            bannerUrl = banner,
            genres = genres,
            averageScore = score,
            episodeCount = attrs.episodeCount?.takeIf { it > 0 },
            durationMinutes = attrs.episodeLength?.takeIf { it > 0 },
            status = normalizeStatus(attrs.status),
            season = null,
            seasonYear = attrs.startDate?.take(4)?.toIntOrNull(),
            format = normalizeFormat(attrs.subtype),
            studios = emptyList(),
            externalLinks = emptyList(),
        )
    }

    companion object {
        fun normalizeFormat(raw: String?): String? = when (raw?.trim()?.lowercase()) {
            null, "" -> null
            "tv" -> "TV"
            "movie" -> "MOVIE"
            "ova" -> "OVA"
            "ona" -> "ONA"
            "special" -> "SPECIAL"
            "music" -> "MUSIC"
            "tv short" -> "TV_SHORT"
            else -> raw.trim().uppercase().replace(' ', '_')
        }

        fun normalizeStatus(raw: String?): String? = when (raw?.trim()?.lowercase()) {
            null, "" -> null
            "finished" -> "FINISHED"
            "current" -> "RELEASING"
            "upcoming", "tba" -> "NOT_YET_RELEASED"
            else -> raw.trim().uppercase().replace(' ', '_')
        }
    }
}
