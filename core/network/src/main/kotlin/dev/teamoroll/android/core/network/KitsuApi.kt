package dev.teamoroll.android.core.network

import com.google.gson.JsonElement
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Path
import retrofit2.http.QueryMap

/**
 * Kitsu public JSON:API edge endpoints.
 * Docs: https://hummingbird-me.github.io/api-docs, terms: https://kitsu.io/terms
 * Public catalogue GETs need no key. Page size is at most 20.
 */
interface KitsuApi {
    @Headers("Accept: application/vnd.api+json")
    @GET("anime")
    suspend fun anime(@QueryMap query: Map<String, String>): JsonElement

    @Headers("Accept: application/vnd.api+json")
    @GET("anime/{id}")
    suspend fun animeDetail(
        @Path("id") id: String,
        @QueryMap query: Map<String, String>,
    ): JsonElement

    @Headers("Accept: application/vnd.api+json")
    @GET("genres")
    suspend fun genres(@QueryMap query: Map<String, String>): JsonElement
}
