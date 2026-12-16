package dev.teamoroll.android.data.catalog

import com.google.gson.Gson
import dev.teamoroll.android.core.common.HtmlText
import dev.teamoroll.android.core.model.AnimeTitle
import dev.teamoroll.android.core.model.ExternalLink
import dev.teamoroll.android.core.network.TenraiApi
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
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import kotlin.math.roundToInt

/**
 * Tenrai API v1 metadata adapter (Jikan v4-compatible schema).
 *
 * Verified against https://api.tenrai.org/documentation on 2026-12-16:
 * - Base https://api.tenrai.org/v1/, public access needs no key
 * - Public limits: 120 requests/minute, 4 requests/second; 429 carries Retry-After
 * - Terms permit personal and commercial apps; no Server Key is embedded here
 */
class TenraiProvider @Inject constructor(
    private val api: TenraiApi,
    private val gson: Gson,
) : AnimeMetadataProvider {

    override val info = ProviderInfo(
        id = CatalogProviderIds.TENRAI,
        displayName = "Tenrai",
        attribution = "Anime metadata by Tenrai (unofficial MyAnimeList data). TeAmoRoll is not affiliated with Tenrai or MyAnimeList.",
        enabled = true,
        defaultEnabled = true,
        available = true,
        note = "Public beta REST API with the Jikan v4 schema. Requests are spaced to stay below the published 4/second and 120/minute limits. No server key is included.",
        termsUrl = "https://tenrai.org/terms",
        websiteUrl = "https://tenrai.org/",
    )

    private val genreIndex = AtomicReference<Map<String, Int>?>(null)

    override suspend fun home(): ProviderHome {
        val featured = topAnime(mapOf("limit" to "6", "sfw" to "true")).items
        val trending = topAnime(mapOf("filter" to "airing", "limit" to "12", "sfw" to "true")).items
        val popular = topAnime(mapOf("filter" to "bypopularity", "limit" to "12", "sfw" to "true")).items
        val recent = seasonNow(
            mapOf("limit" to "12", "sfw" to "true", "order_by" to "start_date", "sort" to "desc"),
        ).items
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
        val params = linkedMapOf(
            "page" to safePage.toString(),
            "limit" to perPage.coerceIn(1, 25).toString(),
            "sfw" to "true",
        )
        val trimmed = query.trim().take(300)
        if (trimmed.isNotEmpty()) params["q"] = trimmed
        format?.let { apiFormat(it) }?.let { params["type"] = it }
        year?.let { params["year"] = it.toString() }
        if (genres.isNotEmpty()) {
            val ids = resolveGenreIds(genres)
            if (ids.isNotEmpty()) params["genres"] = ids.joinToString(",")
        }
        when (sort) {
            CatalogSort.RELEVANCE -> if (trimmed.isEmpty()) {
                params["order_by"] = "members"
                params["sort"] = "desc"
            }
            CatalogSort.POPULARITY -> {
                params["order_by"] = "members"
                params["sort"] = "desc"
            }
            CatalogSort.SCORE -> {
                params["order_by"] = "score"
                params["sort"] = "desc"
            }
            CatalogSort.NEWEST -> {
                params["order_by"] = "start_date"
                params["sort"] = "desc"
            }
            CatalogSort.TITLE -> {
                params["order_by"] = "title"
                params["sort"] = "asc"
            }
        }
        val response = providerRequest("Tenrai", { element -> gson.fromJson(element, TenraiListResponse::class.java) }) {
            api.anime(params)
        }
        var items = response.data.orEmpty().mapNotNull(::mapAnime)
        // If a genre name was not in the Tenrai ID list, enforce the filter locally.
        if (genres.isNotEmpty()) {
            items = items.filter { anime ->
                genres.all { wanted -> anime.genres.any { it.equals(wanted, ignoreCase = true) } }
            }
        }
        return ProviderPage(
            items = items,
            page = response.pagination?.currentPage ?: safePage,
            hasNextPage = response.pagination?.hasNextPage ?: false,
        )
    }

    override suspend fun top(category: TopCategory, page: Int, perPage: Int): ProviderPage {
        val safePage = page.coerceAtLeast(1)
        val base = linkedMapOf(
            "page" to safePage.toString(),
            "limit" to perPage.coerceIn(1, 25).toString(),
            "sfw" to "true",
        )
        return when (category) {
            TopCategory.TRENDING -> topAnime(base + mapOf("filter" to "airing"))
            TopCategory.POPULAR -> topAnime(base + mapOf("filter" to "bypopularity"))
            TopCategory.TOP_RATED -> topAnime(base)
            TopCategory.RECENT -> seasonNow(base + mapOf("order_by" to "start_date", "sort" to "desc"))
        }
    }

    override suspend fun details(providerEntryId: String): ProviderDetail {
        val id = providerEntryId.toIntOrNull()?.takeIf { it > 0 }
            ?: throw MetadataException("The Tenrai anime ID is not valid.")
        val response = providerRequest("Tenrai", { element -> gson.fromJson(element, TenraiSingleResponse::class.java) }) {
            api.animeFull(id.toString(), mapOf("sfw" to "true"))
        }
        val dto = response.data ?: throw MetadataException("Anime was not found on Tenrai.")
        return mapDetail(dto)
    }

    override suspend fun genres(): List<String> {
        genreIndex.get()?.let { cached -> if (cached.isNotEmpty()) return cached.keys.sorted() }
        val data = fetchGenreEntries()
        return data.keys.sorted()
    }

    private suspend fun topAnime(params: Map<String, String>): ProviderPage {
        val response = providerRequest("Tenrai", { element -> gson.fromJson(element, TenraiListResponse::class.java) }) {
            api.topAnime(params)
        }
        return ProviderPage(
            items = response.data.orEmpty().mapNotNull(::mapAnime),
            page = response.pagination?.currentPage ?: params["page"]?.toIntOrNull() ?: 1,
            hasNextPage = response.pagination?.hasNextPage ?: false,
        )
    }

    private suspend fun seasonNow(params: Map<String, String>): ProviderPage {
        val response = providerRequest("Tenrai", { element -> gson.fromJson(element, TenraiListResponse::class.java) }) {
            api.seasonNow(params)
        }
        return ProviderPage(
            items = response.data.orEmpty().mapNotNull(::mapAnime),
            page = response.pagination?.currentPage ?: params["page"]?.toIntOrNull() ?: 1,
            hasNextPage = response.pagination?.hasNextPage ?: false,
        )
    }

    private suspend fun fetchGenreEntries(): Map<String, Int> {
        val response = providerRequest("Tenrai", { element -> gson.fromJson(element, TenraiGenresResponse::class.java) }) {
            api.genres(mapOf("sfw" to "true"))
        }
        val map = linkedMapOf<String, Int>()
        response.data.orEmpty().forEach { entry ->
            val name = entry.name?.trim().orEmpty()
            if (entry.malId > 0 && name.isNotEmpty()) map[name] = entry.malId
        }
        if (map.isNotEmpty()) genreIndex.set(map)
        return map
    }

    private suspend fun resolveGenreIds(genres: List<String>): List<Int> {
        val index = genreIndex.get()?.takeIf { it.isNotEmpty() } ?: fetchGenreEntries()
        val byLower = index.entries.associate { (name, id) -> name.lowercase() to id }
        return genres.mapNotNull { byLower[it.trim().lowercase()] }.distinct()
    }

    internal fun mapAnime(dto: TenraiAnimeDto): ProviderAnime? {
        if (dto.malId <= 0) return null
        val romaji = dto.title?.trim().orEmpty()
        val english = dto.titleEnglish?.trim()?.takeIf { it.isNotEmpty() }
        val native = dto.titleJapanese?.trim()?.takeIf { it.isNotEmpty() }
        if (romaji.isEmpty() && english == null && native == null) return null
        val primary = romaji.ifEmpty { english ?: native ?: "Untitled" }
        val synonyms = dto.titleSynonyms.orEmpty()
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.length <= 160 }
            .distinct()
        val poster = dto.images?.webp?.largeImageUrl
            ?: dto.images?.jpg?.largeImageUrl
            ?: dto.images?.webp?.imageUrl
            ?: dto.images?.jpg?.imageUrl
        val links = dto.streaming.orEmpty().mapNotNull { link ->
            val name = link.name?.trim().orEmpty()
            val url = link.url?.trim().orEmpty()
            if (name.isEmpty() || url.isEmpty()) null else ExternalLink(site = name, url = url, type = "STREAMING")
        }
        val year = dto.year ?: dto.aired?.from?.take(4)?.toIntOrNull()
        val episodeCount = dto.episodes?.takeIf { it > 0 }
        return ProviderAnime(
            providerEntryId = dto.malId.toString(),
            title = AnimeTitle(romaji = primary, english = english, native = native),
            alternativeTitles = synonyms,
            synopsis = HtmlText.toPlainText(dto.synopsis),
            posterUrl = poster,
            bannerUrl = null,
            genres = dto.genres.orEmpty().mapNotNull { it.name?.trim()?.takeIf(String::isNotEmpty) },
            averageScore = dto.score?.let { (it * 10.0).roundToInt().coerceIn(0, 100) },
            episodeCount = episodeCount,
            durationMinutes = parseDurationMinutes(dto.duration),
            status = normalizeStatus(dto.status),
            season = dto.season?.trim()?.uppercase()?.takeIf { it.isNotEmpty() },
            seasonYear = year,
            format = normalizeFormat(dto.type),
            studios = dto.studios.orEmpty().mapNotNull { it.name?.trim()?.takeIf(String::isNotEmpty) },
            externalLinks = links.distinctBy { it.url },
        )
    }

    internal fun mapDetail(dto: TenraiAnimeDto): ProviderDetail {
        val anime = mapAnime(dto) ?: throw MetadataException("Tenrai returned an incomplete anime record.")
        val relations = dto.relations.orEmpty().flatMap { group ->
            val relationType = (group.relation ?: "related").trim().uppercase().replace(' ', '_')
            group.entry.orEmpty().mapNotNull { entry ->
                val entryId = entry.malId ?: return@mapNotNull null
                if (!entry.type.equals("anime", ignoreCase = true)) return@mapNotNull null
                ProviderRelation(
                    relationType = relationType,
                    providerEntryId = entryId.toString(),
                    title = entry.name?.trim().orEmpty().ifEmpty { "Untitled" },
                    format = normalizeFormat(entry.mediaType),
                    year = null,
                )
            }
        }.distinctBy { Triple(it.relationType, it.providerEntryId, it.title) }
        val count = dto.episodes?.takeIf { it > 0 }?.coerceAtMost(3_000) ?: 0
        val episodes = (1..count).map { ProviderEpisode(number = it) }
        return ProviderDetail(anime = anime, relations = relations, episodes = episodes)
    }

    companion object {
        fun normalizeFormat(raw: String?): String? {
            val value = raw?.trim()?.lowercase() ?: return null
            if (value.isEmpty()) return null
            return when (value) {
                "tv" -> "TV"
                "movie", "film" -> "MOVIE"
                "ova" -> "OVA"
                "ona" -> "ONA"
                "special", "tv special", "cm", "pv" -> "SPECIAL"
                "tv short" -> "TV_SHORT"
                "music" -> "MUSIC"
                else -> value.uppercase().replace(' ', '_')
            }
        }

        fun normalizeStatus(raw: String?): String? {
            val value = raw?.trim()?.lowercase() ?: return null
            if (value.isEmpty()) return null
            return when {
                value.contains("finished") -> "FINISHED"
                value.contains("not yet") -> "NOT_YET_RELEASED"
                value.contains("airing") || value.contains("currently") -> "RELEASING"
                else -> value.uppercase().replace(' ', '_')
            }
        }

        fun parseDurationMinutes(raw: String?): Int? {
            val value = raw?.trim() ?: return null
            val hours = Regex("(\\d+)\\s*hr", RegexOption.IGNORE_CASE).find(value)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val minutes = Regex("(\\d+)\\s*min", RegexOption.IGNORE_CASE).find(value)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val total = hours * 60 + minutes
            return total.takeIf { it > 0 }
        }

        fun apiFormat(format: String?): String? = when (format?.trim()?.uppercase()) {
            "TV" -> "tv"
            "MOVIE" -> "movie"
            "OVA" -> "ova"
            "ONA" -> "ona"
            "SPECIAL" -> "special"
            "TV_SHORT" -> "tv_special"
            "MUSIC" -> "music"
            else -> null
        }
    }
}
