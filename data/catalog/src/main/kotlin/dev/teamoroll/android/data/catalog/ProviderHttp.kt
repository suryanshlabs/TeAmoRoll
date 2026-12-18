package dev.teamoroll.android.data.catalog

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonParseException
import dev.teamoroll.android.core.diagnostics.DiagnosticCategory
import dev.teamoroll.android.core.diagnostics.Diagnostics
import dev.teamoroll.android.domain.catalog.MetadataException
import kotlinx.coroutines.delay
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException

/**
 * Runs one provider request with bounded retries. 429 and 503 honour
 * Retry-After (capped at 30 seconds) so a public provider is never flooded.
 * Timeouts and HTTP errors become [MetadataException] with a clear message.
 */
internal suspend fun <T> providerRequest(
    providerName: String,
    parse: (JsonElement) -> T,
    call: suspend () -> JsonElement,
): T {
    var lastError: Throwable? = null
    for (attempt in 0..2) {
        try {
            return parse(call())
        } catch (e: HttpException) {
            lastError = e
            val code = e.code()
            val rateLimited = code == 429 ||
                (code == 403 && e.response()?.headers()?.get("X-RateLimit-Remaining") == "0")
            val retryable = rateLimited || code == 503 || code >= 500
            if (retryable && attempt < 2) {
                val retryAfter = e.response()?.headers()?.get("Retry-After")?.trim()?.toLongOrNull()
                    ?.coerceIn(1L, 30L)
                    ?: when (code) {
                        429, 403 -> 2L * (attempt + 1)
                        else -> 1L
                    }
                delay(retryAfter * 1000L)
                continue
            }
            Diagnostics.error(
                category = DiagnosticCategory.NETWORK,
                component = "ProviderHttp",
                code = "HTTP_$code",
                message = "$providerName request failed with HTTP $code.",
                throwable = e,
            )
            throw MetadataException(
                when (code) {
                    404 -> "$providerName could not find that anime."
                    416 -> "$providerName rejected the requested range."
                    429 -> "$providerName is rate limiting requests. Try again shortly."
                    403 -> if (rateLimited) {
                        "$providerName is rate limiting requests. Try again later."
                    } else {
                        "$providerName refused the request (HTTP 403)."
                    }
                    400 -> "$providerName rejected the request."
                    else -> "$providerName returned HTTP $code."
                },
                cause = e,
            )
        } catch (e: JsonParseException) {
            Diagnostics.error(
                category = DiagnosticCategory.SOURCES,
                component = "ProviderHttp",
                code = "MALFORMED_RESPONSE",
                message = "$providerName returned an unreadable response.",
                throwable = e,
            )
            throw MetadataException("$providerName returned an unreadable response.", cause = e)
        } catch (e: IOException) {
            lastError = e
            if (attempt < 1) {
                delay(800L)
            } else {
                Diagnostics.error(
                    category = DiagnosticCategory.NETWORK,
                    component = "ProviderHttp",
                    code = if (e is SocketTimeoutException) "NETWORK_TIMEOUT" else "NETWORK_ERROR",
                    message = "Could not reach $providerName.",
                    throwable = e,
                )
                throw MetadataException(
                    "Could not reach $providerName. Check your connection and try again.",
                    cause = e,
                )
            }
        } catch (e: MetadataException) {
            throw e
        }
    }
    throw MetadataException("$providerName request failed.", cause = lastError)
}

internal fun <T> JsonElement.parseAs(gson: Gson, clazz: Class<T>): T? =
    runCatching { gson.fromJson(this, clazz) }.getOrNull()
