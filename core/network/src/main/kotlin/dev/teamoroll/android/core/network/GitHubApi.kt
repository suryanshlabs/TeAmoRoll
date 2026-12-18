package dev.teamoroll.android.core.network

import com.google.gson.JsonElement
import okhttp3.Headers
import okhttp3.ResponseBody

/** One response from the GitHub REST API. Headers are kept for rate limiting. */
data class GitHubHttpResponse<T>(
    val code: Int,
    val headers: Headers,
    val body: T?,
) {
    val isSuccessful: Boolean get() = code in 200..299
    fun header(name: String): String? = headers[name]
}

/**
 * GitHub REST API (public, unauthenticated read-only GETs).
 *
 * - GET /repos/{owner}/{repo}/releases/latest returns the latest release and
 *   its asset download URLs.
 * - Release assets are downloaded from the URL the API returns.
 * - Unauthenticated REST requests are limited to 60 per hour. The provider
 *   persists rate-limit headers and never treats a fixed delay as a quota.
 * - Conditional release checks send If-None-Match and accept HTTP 304.
 * - No GitHub token is embedded in the app.
 */
interface GitHubApi {
    suspend fun latestRelease(etag: String? = null): GitHubHttpResponse<JsonElement>
    suspend fun downloadAsset(url: String, accept: String = "application/octet-stream"): GitHubHttpResponse<ResponseBody>
}
