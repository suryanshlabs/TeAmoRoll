package dev.teamoroll.android.core.network

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Serialises requests for one provider with a minimum gap between them.
 * Each provider has its own client and interceptor, so a slow or throttled
 * provider never blocks a different provider.
 */
class RequestThrottleInterceptor(private val minIntervalMs: Long = 1000L) : Interceptor {
    private val lock = Any()
    private var lastRequestAtMs = 0L

    override fun intercept(chain: Interceptor.Chain): Response {
        synchronized(lock) {
            val now = monotonicMs()
            val waitMs = minIntervalMs - (now - lastRequestAtMs)
            if (lastRequestAtMs > 0L && waitMs > 0L) {
                try {
                    Thread.sleep(waitMs)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                }
            }
            lastRequestAtMs = monotonicMs()
        }
        return chain.proceed(chain.request())
    }

    private fun monotonicMs(): Long = System.nanoTime() / 1_000_000L
}
