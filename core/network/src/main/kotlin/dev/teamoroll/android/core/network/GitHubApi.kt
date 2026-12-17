package dev.teamoroll.android.core.network

import com.google.gson.JsonElement
import okhttp3.ResponseBody
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.Streaming
import retrofit2.http.Url

/**
 * GitHub REST API (public, unauthenticated read-only GETs).
 *
 * Documentation: https://docs.github.com/en/rest
 * - GET /repos/{owner}/{repo}/releases/latest returns the latest release and
 *   its asset download URLs.
 * - Release assets are downloaded from the URL the API returns.
 * - Unauthenticated REST requests are limited to 60 per hour.
 * - No GitHub token is embedded in the app.
 */
interface GitHubApi {
    @Headers(
        "Accept: application/vnd.github+json",
        "X-GitHub-Api-Version: 2022-11-28",
    )
    @GET("repos/cedya77/anime-offline-database/releases/latest")
    suspend fun latestRelease(): JsonElement

    @Streaming
    @GET
    suspend fun downloadAsset(
        @Url url: String,
        @Header("Accept") accept: String = "application/octet-stream",
    ): ResponseBody
}
