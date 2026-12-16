package dev.teamoroll.android.core.network

import com.google.gson.JsonElement
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.QueryMap

/**
 * Tenrai public REST API v1 (Jikan v4-compatible schema).
 * Docs: https://api.tenrai.org/documentation, terms: https://tenrai.org/terms
 * Public access needs no key. Limits: 120 requests/minute, 4 requests/second.
 */
interface TenraiApi {
    @GET("anime")
    suspend fun anime(@QueryMap query: Map<String, String>): JsonElement

    @GET("anime/{id}/full")
    suspend fun animeFull(
        @Path("id") id: String,
        @QueryMap query: Map<String, String>,
    ): JsonElement

    @GET("top/anime")
    suspend fun topAnime(@QueryMap query: Map<String, String>): JsonElement

    @GET("seasons/now")
    suspend fun seasonNow(@QueryMap query: Map<String, String>): JsonElement

    @GET("genres/anime")
    suspend fun genres(@QueryMap query: Map<String, String>): JsonElement
}
