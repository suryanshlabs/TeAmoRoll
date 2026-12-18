package dev.teamoroll.android.data.catalog

import okhttp3.Headers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class GitHubRateLimitPolicyTest {

    private val now = 1_000_000_000_000L

    private fun testHeaders(vararg pairs: Pair<String, String>): Headers =
        Headers.Builder().apply { pairs.forEach { (name, value) -> add(name, value) } }.build()

    @Test
    fun `exhausted quota blocks before any request until reset`() {
        val resetSeconds = now / 1000L + 1800L
        val quota = GitHubApiQuota(remaining = 0, resetAtEpochSeconds = resetSeconds)
        val error = GitHubRateLimitPolicy.beforeRequest(quota, now)
        assertNotNull(error)
        assertEquals(1800L, error!!.retryAfterSeconds)

        assertNull(GitHubRateLimitPolicy.beforeRequest(quota, resetSeconds * 1000L + 1L))
    }

    @Test
    fun `headers update remaining and reset values`() {
        val updated = GitHubRateLimitPolicy.updateFromHeaders(
            GitHubApiQuota(remaining = 0, resetAtEpochSeconds = 123L, blockedUntilMs = now + 5000L),
            testHeaders(
                "X-RateLimit-Remaining" to "12",
                "X-RateLimit-Reset" to "2000",
                "ETag" to "\"abc\"",
            ),
            now,
        )
        assertEquals(12, updated.remaining)
        assertEquals(2000L, updated.resetAtEpochSeconds)
        assertEquals(0L, updated.blockedUntilMs)
    }

    @Test
    fun `403 with remaining zero is a rate limit response`() {
        val result = GitHubRateLimitPolicy.onFailure(
            GitHubApiQuota(),
            403,
            testHeaders("X-RateLimit-Remaining" to "0", "X-RateLimit-Reset" to "1000000900"),
            now,
        )
        assertNotNull(result)
        assertEquals(0, result!!.quota.remaining)
        assertEquals(900L, result.error.retryAfterSeconds)
        assertNotNull(result.error)
    }

    @Test
    fun `403 without rate limit headers is not treated as rate limiting`() {
        val result = GitHubRateLimitPolicy.onFailure(GitHubApiQuota(), 403, testHeaders(), now)
        assertNull(result)
    }

    @Test
    fun `429 honours Retry-After seconds and HTTP date`() {
        val seconds = GitHubRateLimitPolicy.onFailure(
            GitHubApiQuota(),
            429,
            testHeaders("Retry-After" to "45"),
            now,
        )
        assertNotNull(seconds)
        assertEquals(45L, seconds!!.error.retryAfterSeconds)

        val date = GitHubRateLimitPolicy.onFailure(
            GitHubApiQuota(),
            429,
            testHeaders("Retry-After" to "Fri, 18 Dec 2026 03:22:00 GMT"),
            1_797_564_000_000L,
        )
        assertNotNull(date)
        assertEquals(120L, date!!.error.retryAfterSeconds)
    }

    @Test
    fun `429 without headers falls back to 60 seconds`() {
        val result = GitHubRateLimitPolicy.onFailure(GitHubApiQuota(), 429, testHeaders(), now)
        assertNotNull(result)
        assertEquals(60L, result!!.error.retryAfterSeconds)
        assertEquals(now + 60_000L, result.quota.blockedUntilMs)
    }

    @Test
    fun `quota state round trips through metadata`() {
        val quota = GitHubApiQuota(remaining = 5, resetAtEpochSeconds = 2000L, blockedUntilMs = now + 1000L)
        val meta = GitHubRateLimitPolicy.persistQuota(GitHubIndexMeta(), quota, "limited")
        val restored = GitHubRateLimitPolicy.quotaOf(meta)
        assertEquals(quota, restored)
        assertEquals("limited", meta.lastError)
    }

    @Test
    fun `non rate limit HTTP errors produce no rate limit result`() {
        assertNull(GitHubRateLimitPolicy.onFailure(GitHubApiQuota(), 404, testHeaders(), now))
        assertNull(GitHubRateLimitPolicy.onFailure(GitHubApiQuota(), 500, testHeaders(), now))
    }

}
