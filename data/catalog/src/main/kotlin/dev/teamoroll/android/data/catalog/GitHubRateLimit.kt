package dev.teamoroll.android.data.catalog

import dev.teamoroll.android.domain.catalog.MetadataException
import okhttp3.Headers
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** Persisted quota state for the unauthenticated GitHub REST API (60 requests/hour). */
internal data class GitHubApiQuota(
    val remaining: Int? = null,
    val resetAtEpochSeconds: Long? = null,
    val blockedUntilMs: Long = 0L,
)

internal data class GitHubRateLimitResult(
    val error: MetadataException,
    val quota: GitHubApiQuota,
)

/**
 * GitHub rate-limit rules:
 * - 60 unauthenticated REST requests per hour.
 * - X-RateLimit-Remaining / X-RateLimit-Reset are authoritative.
 * - Retry-After is honoured on 429 / secondary limit 403 responses.
 * - A blocked state refuses the request before any network call.
 *
 * Release asset downloads use the returned CDN URL. They do not consume the
 * REST quota, but 429/Retry-After is still respected.
 */
internal object GitHubRateLimitPolicy {

    fun beforeRequest(quota: GitHubApiQuota, nowMs: Long): MetadataException? {
        if (quota.blockedUntilMs > nowMs) {
            return rateLimitError(secondsUntil(quota.blockedUntilMs, nowMs))
        }
        val remaining = quota.remaining
        val resetSeconds = quota.resetAtEpochSeconds
        if (remaining != null && remaining <= 0 && resetSeconds != null) {
            val resetMs = resetSeconds * 1000L
            if (resetMs > nowMs) {
                return rateLimitError(secondsUntil(resetMs, nowMs))
            }
        }
        return null
    }

    fun updateFromHeaders(quota: GitHubApiQuota, headers: Headers, nowMs: Long): GitHubApiQuota {
        val remaining = headers["X-RateLimit-Remaining"]?.trim()?.toIntOrNull() ?: quota.remaining
        val reset = headers["X-RateLimit-Reset"]?.trim()?.toLongOrNull() ?: quota.resetAtEpochSeconds
        return quota.copy(
            remaining = remaining,
            resetAtEpochSeconds = reset,
            blockedUntilMs = 0L,
        )
    }

    /**
     * Returns a rate-limit failure and updated quota when [code] is a rate-limit
     * response. Returns null for ordinary HTTP errors (404, 500 and so on).
     */
    fun onFailure(
        quota: GitHubApiQuota,
        code: Int,
        headers: Headers,
        nowMs: Long,
    ): GitHubRateLimitResult? {
        val headerRemaining = headers["X-RateLimit-Remaining"]?.trim()?.toIntOrNull()
        val headerReset = headers["X-RateLimit-Reset"]?.trim()?.toLongOrNull()
        val retryAfterSeconds = parseRetryAfterSeconds(headers["Retry-After"], nowMs)
        val isRateLimited = code == 429 ||
            (code == 403 && (headerRemaining == 0 || retryAfterSeconds != null))
        if (!isRateLimited) return null

        val resetWaitSeconds = headerReset?.let { (it - nowMs / 1000L).coerceAtLeast(1L) }
        val waitSeconds = (retryAfterSeconds ?: resetWaitSeconds ?: DEFAULT_RETRY_SECONDS)
            .coerceAtLeast(1L)
            .coerceAtMost(MAX_RETRY_SECONDS)
        val blockedUntil = nowMs + waitSeconds * 1000L
        val newQuota = quota.copy(
            remaining = headerRemaining ?: 0,
            resetAtEpochSeconds = headerReset ?: quota.resetAtEpochSeconds ?: ((nowMs + waitSeconds * 1000L) / 1000L),
            blockedUntilMs = blockedUntil,
        )
        return GitHubRateLimitResult(rateLimitError(waitSeconds), newQuota)
    }

    fun persistQuota(meta: GitHubIndexMeta, quota: GitHubApiQuota, lastError: String? = meta.lastError): GitHubIndexMeta =
        meta.copy(
            apiRemaining = quota.remaining,
            apiResetEpochSeconds = quota.resetAtEpochSeconds,
            apiBlockedUntilMs = quota.blockedUntilMs,
            lastError = lastError,
        )

    fun quotaOf(meta: GitHubIndexMeta): GitHubApiQuota = GitHubApiQuota(
        remaining = meta.apiRemaining,
        resetAtEpochSeconds = meta.apiResetEpochSeconds,
        blockedUntilMs = meta.apiBlockedUntilMs,
    )

    private fun rateLimitError(waitSeconds: Long): MetadataException {
        val message = when {
            waitSeconds >= 120 -> "GitHub is rate limiting requests. Try again in ${(waitSeconds + 59) / 60} minutes."
            waitSeconds >= 60 -> "GitHub is rate limiting requests. Try again in 1 minute."
            else -> "GitHub is rate limiting requests. Try again in $waitSeconds seconds."
        }
        return MetadataException(message, retryAfterSeconds = waitSeconds)
    }

    private fun secondsUntil(targetMs: Long, nowMs: Long): Long =
        ((targetMs - nowMs + 999L) / 1000L).coerceAtLeast(1L)

    private fun parseRetryAfterSeconds(raw: String?, nowMs: Long): Long? {
        val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        value.toLongOrNull()?.let { return it.coerceAtLeast(1L) }
        return runCatching {
            val instant = ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()
            ((instant.toEpochMilli() - nowMs + 999L) / 1000L).coerceAtLeast(1L)
        }.getOrNull()
    }

    private const val DEFAULT_RETRY_SECONDS = 60L
    private const val MAX_RETRY_SECONDS = 24L * 60L * 60L
}
