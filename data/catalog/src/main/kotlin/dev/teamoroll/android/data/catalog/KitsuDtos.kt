package dev.teamoroll.android.data.catalog

import com.google.gson.annotations.SerializedName

data class KitsuListResponse(
    val data: List<KitsuAnimeResource>? = null,
    val included: List<KitsuIncluded>? = null,
    val links: KitsuLinks? = null,
    val meta: KitsuMeta? = null,
)

data class KitsuDetailResponse(
    val data: KitsuAnimeResource? = null,
    val included: List<KitsuIncluded>? = null,
)

data class KitsuGenreResponse(
    val data: List<KitsuGenreResource>? = null,
    val links: KitsuLinks? = null,
    val meta: KitsuMeta? = null,
)

data class KitsuGenreResource(
    val id: String = "",
    val attributes: KitsuGenreAttributes? = null,
)

data class KitsuGenreAttributes(
    val name: String? = null,
    val slug: String? = null,
)

data class KitsuLinks(val next: String? = null)

data class KitsuMeta(val count: Int? = null)

data class KitsuAnimeResource(
    val id: String = "",
    val attributes: KitsuAnimeAttributes? = null,
    val relationships: KitsuAnimeRelationships? = null,
)

data class KitsuAnimeAttributes(
    val canonicalTitle: String? = null,
    val titles: Map<String, String>? = null,
    val abbreviatedTitles: List<String>? = null,
    val synopsis: String? = null,
    val description: String? = null,
    val averageRating: String? = null,
    @SerializedName("userCount") val userCount: Int? = null,
    @SerializedName("favoritesCount") val favoritesCount: Int? = null,
    @SerializedName("startDate") val startDate: String? = null,
    @SerializedName("endDate") val endDate: String? = null,
    val subtype: String? = null,
    val status: String? = null,
    @SerializedName("episodeCount") val episodeCount: Int? = null,
    @SerializedName("episodeLength") val episodeLength: Int? = null,
    @SerializedName("posterImage") val posterImage: KitsuImage? = null,
    @SerializedName("coverImage") val coverImage: KitsuImage? = null,
    val nsfw: Boolean? = null,
)

data class KitsuImage(
    val large: String? = null,
    val original: String? = null,
    val medium: String? = null,
)

data class KitsuAnimeRelationships(
    val categories: KitsuRelationshipRef? = null,
)

data class KitsuRelationshipRef(val data: List<KitsuRef>? = null)

data class KitsuRef(
    val id: String? = null,
    val type: String? = null,
)

data class KitsuIncluded(
    val id: String = "",
    val type: String = "",
    val attributes: KitsuIncludedAttributes? = null,
    val relationships: KitsuIncludedRelationships? = null,
)

data class KitsuIncludedAttributes(
    val title: String? = null,
    val name: String? = null,
    val canonicalTitle: String? = null,
    val subtype: String? = null,
    val startDate: String? = null,
    val role: String? = null,
)

data class KitsuIncludedRelationships(
    val destination: KitsuDestination? = null,
)

data class KitsuDestination(val data: KitsuRef? = null)
