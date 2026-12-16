package dev.teamoroll.android.data.catalog

import com.google.gson.annotations.SerializedName

data class TenraiListResponse(
    val pagination: TenraiPagination? = null,
    val data: List<TenraiAnimeDto>? = null,
)

data class TenraiPagination(
    @SerializedName("has_next_page") val hasNextPage: Boolean? = null,
    @SerializedName("current_page") val currentPage: Int? = null,
    @SerializedName("last_visible_page") val lastVisiblePage: Int? = null,
)

data class TenraiSingleResponse(val data: TenraiAnimeDto? = null)

data class TenraiGenresResponse(val data: List<TenraiGenreDto>? = null)

data class TenraiGenreDto(
    @SerializedName("mal_id") val malId: Int = 0,
    val name: String? = null,
    val count: Int? = null,
)

data class TenraiAnimeDto(
    @SerializedName("mal_id") val malId: Int = 0,
    val title: String? = null,
    @SerializedName("title_english") val titleEnglish: String? = null,
    @SerializedName("title_japanese") val titleJapanese: String? = null,
    @SerializedName("title_synonyms") val titleSynonyms: List<String>? = null,
    val type: String? = null,
    val episodes: Int? = null,
    val status: String? = null,
    val aired: TenraiAiredDto? = null,
    val duration: String? = null,
    val score: Double? = null,
    val synopsis: String? = null,
    val images: TenraiImagesDto? = null,
    val genres: List<TenraiNamedDto>? = null,
    val studios: List<TenraiNamedDto>? = null,
    val season: String? = null,
    val year: Int? = null,
    val streaming: List<TenraiLinkDto>? = null,
    val relations: List<TenraiRelationGroupDto>? = null,
)

data class TenraiAiredDto(
    val from: String? = null,
    val to: String? = null,
)

data class TenraiImagesDto(
    val jpg: TenraiImageVariantsDto? = null,
    val webp: TenraiImageVariantsDto? = null,
)

data class TenraiImageVariantsDto(
    @SerializedName("image_url") val imageUrl: String? = null,
    @SerializedName("large_image_url") val largeImageUrl: String? = null,
)

data class TenraiNamedDto(val name: String? = null)

data class TenraiLinkDto(
    val name: String? = null,
    val url: String? = null,
)

data class TenraiRelationGroupDto(
    val relation: String? = null,
    val entry: List<TenraiRelationEntryDto>? = null,
)

data class TenraiRelationEntryDto(
    @SerializedName("mal_id") val malId: Int? = null,
    val type: String? = null,
    val name: String? = null,
    @SerializedName("media_type") val mediaType: String? = null,
)
