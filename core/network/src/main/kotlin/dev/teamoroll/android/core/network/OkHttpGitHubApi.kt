package dev.teamoroll.android.core.network

import com.google.gson.Gson
import com.google.gson.JsonElement
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Small OkHttp implementation for the two fixed GitHub requests. It exposes
 * response headers for rate limiting and supports coroutine cancellation by
 * cancelling the underlying HTTP call.
 */
@Singleton
class OkHttpGitHubApi @Inject constructor(
    @GitHubClient private val client: OkHttpClient,
) : GitHubApi {

    private val gson = Gson()

    override suspend fun latestRelease(etag: String?): GitHubHttpResponse<JsonElement> {
        val builder = Request.Builder()
            .url(RELEASE_URL)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
        if (!etag.isNullOrBlank()) builder.header("If-None-Match", etag)
        val response = execute(builder.build())
        val body = response.body
        if (response.code !in 200..299 || response.code == 304) {
            body?.close()
            return GitHubHttpResponse(response.code, response.headers, null)
        }
        val parsed = try {
            body?.charStream()?.use { reader -> gson.fromJson(reader, JsonElement::class.java) }
        } catch (e: Throwable) {
            body?.close()
            throw e
        } ?: throw IOException("GitHub release response was empty.")
        return GitHubHttpResponse(response.code, response.headers, parsed)
    }

    override suspend fun downloadAsset(
        url: String,
        accept: String,
    ): GitHubHttpResponse<ResponseBody> {
        val request = Request.Builder()
            .url(url)
            .header("Accept", accept)
            .build()
        val response = execute(request)
        val body = response.body
        if (response.code !in 200..299) {
            body?.close()
            return GitHubHttpResponse(response.code, response.headers, null)
        }
        return GitHubHttpResponse(response.code, response.headers, body)
    }

    private suspend fun execute(request: Request): Response = suspendCancellableCoroutine { continuation ->
        val call = client.newCall(request)
        continuation.invokeOnCancellation { runCatching { call.cancel() } }
        call.enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    if (continuation.isActive) {
                        continuation.resume(response)
                    } else {
                        runCatching { response.close() }
                    }
                }
            },
        )
    }

    companion object {
        const val RELEASE_URL =
            "https://api.github.com/repos/cedya77/anime-offline-database/releases/latest"
    }
}
