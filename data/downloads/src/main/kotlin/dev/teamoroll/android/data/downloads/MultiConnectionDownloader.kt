package dev.teamoroll.android.data.downloads

import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class DownloadException(message: String, cause: Throwable? = null) : Exception(message, cause)
class FileChangedException(message: String) : Exception(message)
private class RangeRejectedException(message: String) : Exception(message)

data class MultiConnectionConfig(
    /** Requested by the user: 2, 4, 8, 16 or 32. Treated as a maximum, not a promise. */
    val requestedConnections: Int = 2,
    /** Provider or device limit. Effective connections never exceed this. */
    val maxConnections: Int = Int.MAX_VALUE,
    val chunkSizeBytes: Long = 0L,
    val maxRetries: Int = 2,
    val allowResume: Boolean = true,
)

data class DownloadProgress(
    val requestedConnections: Int,
    val effectiveConnections: Int,
    val activeConnections: Int,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
    val note: String? = null,
)

data class DownloadOutcome(
    val bytesDownloaded: Long,
    val requestedConnections: Int,
    val effectiveConnections: Int,
    val note: String? = null,
)

private data class PartialMeta(
    val url: String = "",
    val etag: String? = null,
    val lastModified: String? = null,
    val total: Long = 0L,
    val chunkSize: Long = 0L,
    val completed: List<Int> = emptyList(),
)

/**
 * Direct authorised HTTP(S) file downloader with optional parallel byte ranges.
 *
 * Rules:
 * - The requested connection count is a maximum. Effective connections are capped
 *   by server support (HTTP 206 + valid Content-Range), the provider/device cap in
 *   [MultiConnectionConfig.maxConnections], the number of chunks and 32.
 * - If the server does not support ranges or rejects a range, the download falls
 *   back to one connection and reports that in telemetry.
 * - Ranges are written at their exact offsets in the temporary file.
 * - Completion is verified by byte count and chunk coverage before success.
 * - Interrupted parallel downloads keep a `.part` file and a small JSON sidecar.
 *   Resume revalidates ETag/Last-Modified total identity. A changed file restarts.
 */
class MultiConnectionDownloader(
    private val client: OkHttpClient,
    private val gson: Gson = Gson(),
) {
    private val activeCalls: MutableSet<Call> = Collections.newSetFromMap(ConcurrentHashMap())

    suspend fun download(
        url: String,
        tempFile: File,
        metaFile: File = File(tempFile.parentFile, tempFile.name + ".meta.json"),
        userAgent: String,
        config: MultiConnectionConfig = MultiConnectionConfig(),
        onProgress: suspend (DownloadProgress) -> Unit = {},
    ): DownloadOutcome = withContext(Dispatchers.IO) {
        tempFile.parentFile?.mkdirs()
        val requested = config.requestedConnections.coerceIn(1, MAX_CONNECTIONS)
        val maxConnections = config.maxConnections.coerceAtLeast(1)
        try {
            val probe = probe(url, userAgent, config.maxRetries)
            if (!probe.supportsRanges || probe.total <= 0L) {
                val note = if (requested > 1) {
                    "Server does not support parallel byte ranges. Using 1 connection."
                } else {
                    null
                }
                return@withContext singleConnection(
                    url = url,
                    tempFile = tempFile,
                    metaFile = metaFile,
                    userAgent = userAgent,
                    requested = requested,
                    totalHint = probe.total,
                    note = note,
                    maxRetries = config.maxRetries,
                    onProgress = onProgress,
                )
            }
            try {
                parallelDownload(
                    url = url,
                    tempFile = tempFile,
                    metaFile = metaFile,
                    userAgent = userAgent,
                    requested = requested,
                    maxConnections = maxConnections,
                    total = probe.total,
                    etag = probe.etag,
                    lastModified = probe.lastModified,
                    config = config,
                    onProgress = onProgress,
                )
            } catch (e: RangeRejectedException) {
                cancelActive()
                tempFile.delete()
                metaFile.delete()
                singleConnection(
                    url = url,
                    tempFile = tempFile,
                    metaFile = metaFile,
                    userAgent = userAgent,
                    requested = requested,
                    totalHint = probe.total,
                    note = "Server rejected byte ranges (${e.message}). Fell back to 1 connection.",
                    maxRetries = config.maxRetries,
                    onProgress = onProgress,
                )
            }
        } catch (e: CancellationException) {
            cancelActive()
            throw e
        } finally {
            cancelActive()
        }
    }

    // ---------------------------------------------------------------------
    // Probe + single connection fallback
    // ---------------------------------------------------------------------

    private suspend fun probe(url: String, userAgent: String, maxRetries: Int): ProbeResult {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Range", "bytes=0-0")
            .build()
        val response = executeWithRetry(request, maxRetries)
        response.use { resp ->
            val code = resp.code
            if (code == 416) return ProbeResult(supportsRanges = false, total = -1L, etag = null, lastModified = null)
            if (code !in 200..299) throw DownloadException(httpMessage(code))
            val etag = resp.header("ETag")
            val lastModified = resp.header("Last-Modified")
            if (code == 206) {
                val range = parseContentRange(resp.header("Content-Range"))
                if (range == null || range.start != 0L || range.total == null || range.total <= 0L) {
                    // Invalid Content-Range: do not trust parallel ranges. Fall back safely.
                    return ProbeResult(supportsRanges = false, total = -1L, etag = etag, lastModified = lastModified)
                }
                return ProbeResult(
                    supportsRanges = true,
                    total = range.total,
                    etag = etag,
                    lastModified = lastModified,
                )
            }
            val length = resp.body?.contentLength()?.takeIf { it > 0L } ?: -1L
            return ProbeResult(supportsRanges = false, total = length, etag = etag, lastModified = lastModified)
        }
    }

    private suspend fun singleConnection(
        url: String,
        tempFile: File,
        metaFile: File,
        userAgent: String,
        requested: Int,
        totalHint: Long,
        note: String?,
        maxRetries: Int,
        onProgress: suspend (DownloadProgress) -> Unit,
    ): DownloadOutcome {
        tempFile.delete()
        metaFile.delete()
        val request = Request.Builder().url(url).header("User-Agent", userAgent).build()
        val response = executeWithRetry(request, maxRetries)
        response.use { resp ->
            if (resp.code !in 200..299) throw DownloadException(httpMessage(resp.code))
            val body = resp.body ?: throw DownloadException("Download failed: the server sent an empty response.")
            val total = body.contentLength().takeIf { it > 0L } ?: totalHint
            RandomAccessFile(tempFile, "rw").use { raf ->
                raf.setLength(0L)
                var written = 0L
                var lastBytes = 0L
                var lastTime = System.nanoTime()
                var lastEmit = 0L
                body.byteStream().use { input ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read > 0) {
                            raf.write(buffer, 0, read)
                            written += read
                            val now = System.nanoTime()
                            val elapsed = now - lastTime
                            if (elapsed >= EMIT_INTERVAL_MS * 1_000_000L) {
                                val speed = ((written - lastBytes) * 1_000_000_000L / elapsed).coerceAtLeast(0L)
                                lastBytes = written
                                lastTime = now
                                lastEmit = now
                                onProgress(
                                    DownloadProgress(
                                        requestedConnections = requested,
                                        effectiveConnections = 1,
                                        activeConnections = 1,
                                        bytesDownloaded = written,
                                        totalBytes = total.takeIf { it > 0L } ?: written,
                                        speedBytesPerSec = speed,
                                        note = note,
                                    ),
                                )
                            }
                        }
                    }
                }
                if (total > 0L && written != total) {
                    throw DownloadException("Download ended early ($written of $total bytes). Try again.")
                }
                onProgress(
                    DownloadProgress(
                        requestedConnections = requested,
                        effectiveConnections = 1,
                        activeConnections = 0,
                        bytesDownloaded = written,
                        totalBytes = total.takeIf { it > 0L } ?: written,
                        speedBytesPerSec = 0L,
                        note = note,
                    ),
                )
                return DownloadOutcome(
                    bytesDownloaded = written,
                    requestedConnections = requested,
                    effectiveConnections = 1,
                    note = note,
                )
            }
        }
    }

    // ---------------------------------------------------------------------
    // Parallel byte-range pipeline
    // ---------------------------------------------------------------------

    private suspend fun parallelDownload(
        url: String,
        tempFile: File,
        metaFile: File,
        userAgent: String,
        requested: Int,
        maxConnections: Int,
        total: Long,
        etag: String?,
        lastModified: String?,
        config: MultiConnectionConfig,
        onProgress: suspend (DownloadProgress) -> Unit,
    ): DownloadOutcome = coroutineScope {
        var chunkSize = config.chunkSizeBytes.takeIf { it > 0L }
            ?: maxOf(MIN_CHUNK_BYTES, ceilDiv(total, requested.toLong()))
        val completed = ConcurrentHashMap.newKeySet<Int>()
        var resumed = false

        if (config.allowResume && tempFile.exists() && metaFile.exists()) {
            val meta = runCatching { gson.fromJson(metaFile.readText(), PartialMeta::class.java) }.getOrNull()
            val sameIdentity = meta != null &&
                meta.url == url &&
                meta.total == total &&
                meta.chunkSize > 0L &&
                sameValidator(meta.etag, etag) &&
                sameValidator(meta.lastModified, lastModified) &&
                tempFile.length() == total
            if (sameIdentity && meta != null) {
                chunkSize = meta.chunkSize
                completed.addAll(meta.completed.filter { it >= 0 })
                resumed = true
            } else {
                tempFile.delete()
                metaFile.delete()
            }
        }
        if (!resumed) {
            RandomAccessFile(tempFile, "rw").use { it.setLength(total) }
        }

        val chunkCount = ceilDiv(total, chunkSize).toInt().coerceAtLeast(1)
        completed.removeAll { it !in 0 until chunkCount }
        val effective = minOf(requested, maxConnections, chunkCount, MAX_CONNECTIONS).coerceAtLeast(1)
        var note: String? = if (effective < requested) {
            "Requested $requested connections; server or device limit allows $effective."
        } else {
            null
        }
        if (resumed && completed.isNotEmpty()) {
            note = listOfNotNull(note, "Resumed with ${completed.size} of $chunkCount parts already complete.").joinToString(" ")
        }

        val missing = (0 until chunkCount).filter { it !in completed }.toMutableList()
        val nextIndex = AtomicInteger(0)
        val active = AtomicInteger(0)
        val chunkProgress = ConcurrentHashMap<Int, AtomicLong>()
        val random = java.util.Random()

        fun progressBytes(): Long {
            var sum = 0L
            for (index in 0 until chunkCount) {
                val length = chunkLength(index, chunkSize, total)
                sum += if (index in completed) length else (chunkProgress[index]?.get() ?: 0L).coerceIn(0L, length)
            }
            return sum.coerceIn(0L, total)
        }

        suspend fun emit(activeCount: Int, speed: Long) {
            onProgress(
                DownloadProgress(
                    requestedConnections = requested,
                    effectiveConnections = effective,
                    activeConnections = activeCount,
                    bytesDownloaded = progressBytes(),
                    totalBytes = total,
                    speedBytesPerSec = speed,
                    note = note,
                ),
            )
        }

        emit(0, 0L)
        persistMeta(metaFile, url, etag, lastModified, total, chunkSize, completed)

        val progressJob = launch {
            var lastBytes = progressBytes()
            var lastTime = System.nanoTime()
            while (true) {
                delay(EMIT_INTERVAL_MS)
                val bytes = progressBytes()
                val now = System.nanoTime()
                val elapsed = now - lastTime
                val speed = if (elapsed > 0L) ((bytes - lastBytes) * 1_000_000_000L / elapsed).coerceAtLeast(0L) else 0L
                lastBytes = bytes
                lastTime = now
                emit(active.get(), speed)
            }
        }

        try {
            val workers = (0 until minOf(effective, missing.size).coerceAtLeast(1)).map {
                launch {
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val listIndex = nextIndex.getAndIncrement()
                        if (listIndex >= missing.size) break
                        val chunkIndex = missing[listIndex]
                        downloadChunk(
                            url = url,
                            tempFile = tempFile,
                            userAgent = userAgent,
                            chunkIndex = chunkIndex,
                            chunkSize = chunkSize,
                            total = total,
                            expectedEtag = etag,
                            expectedLastModified = lastModified,
                            maxRetries = config.maxRetries,
                            active = active,
                            chunkProgress = chunkProgress,
                            random = random,
                        )
                        completed += chunkIndex
                        chunkProgress[chunkIndex] = AtomicLong(chunkLength(chunkIndex, chunkSize, total))
                        persistMeta(metaFile, url, etag, lastModified, total, chunkSize, completed)
                    }
                }
            }
            workers.forEach { it.join() }
        } finally {
            progressJob.cancel()
        }

        // Verify every chunk and byte is present before success.
        val missingAfter = (0 until chunkCount).filter { it !in completed }
        if (missingAfter.isNotEmpty()) {
            throw DownloadException("Download finished with ${missingAfter.size} missing parts. Resume to retry.")
        }
        if (tempFile.length() != total) {
            throw DownloadException("Download size check failed (${tempFile.length()} of $total bytes).")
        }
        metaFile.delete()
        emit(0, 0L)
        DownloadOutcome(
            bytesDownloaded = total,
            requestedConnections = requested,
            effectiveConnections = effective,
            note = note,
        )
    }

    private suspend fun downloadChunk(
        url: String,
        tempFile: File,
        userAgent: String,
        chunkIndex: Int,
        chunkSize: Long,
        total: Long,
        expectedEtag: String?,
        expectedLastModified: String?,
        maxRetries: Int,
        active: AtomicInteger,
        chunkProgress: ConcurrentHashMap<Int, AtomicLong>,
        random: java.util.Random,
    ) {
        val start = chunkIndex * chunkSize
        val end = minOf(total - 1L, start + chunkSize - 1L)
        val expectedLength = end - start + 1L
        var lastError: Throwable? = null
        var invalidRangeAttempts = 0

        while (true) {
            currentCoroutineContext().ensureActive()
            chunkProgress[chunkIndex] = AtomicLong(0L)
            active.incrementAndGet()
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", userAgent)
                    .header("Range", "bytes=$start-$end")
                    .header("Accept-Encoding", "identity")
                    .build()
                val response = executeWithRetry(request, maxRetries)
                response.use { resp ->
                    val code = resp.code
                    if (code == 200) {
                        throw RangeRejectedException("HTTP 200 instead of 206")
                    }
                    if (code == 416) {
                        throw RangeRejectedException("HTTP 416")
                    }
                    if (code != 206) {
                        throw DownloadException(httpMessage(code))
                    }
                    val range = parseContentRange(resp.header("Content-Range"))
                    if (range == null || range.start != start || range.end != end || range.total != total) {
                        invalidRangeAttempts++
                        if (invalidRangeAttempts > maxRetries) {
                            throw DownloadException("The server sent an invalid Content-Range for bytes $start-$end. Download stopped.")
                        }
                        delay((500L * invalidRangeAttempts) + random.nextInt(250))
                        return@use
                    }
                    val respEtag = resp.header("ETag")
                    val respLastModified = resp.header("Last-Modified")
                    if (expectedEtag != null && respEtag != null && expectedEtag != respEtag) {
                        throw FileChangedException("The file changed on the server (ETag changed). Start the download again.")
                    }
                    if (expectedEtag == null && expectedLastModified != null &&
                        respLastModified != null && expectedLastModified != respLastModified
                    ) {
                        throw FileChangedException("The file changed on the server (Last-Modified changed). Start the download again.")
                    }
                    val body = resp.body ?: throw IOException("Empty response body for bytes $start-$end")
                    var position = start
                    var chunkWritten = 0L
                    RandomAccessFile(tempFile, "rw").use { raf ->
                        raf.seek(start)
                        body.byteStream().use { input ->
                            val buffer = ByteArray(BUFFER_BYTES)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read < 0) break
                                if (read == 0) continue
                                if (position + read > end + 1L) {
                                    throw DownloadException("The server sent more bytes than requested for range $start-$end.")
                                }
                                raf.write(buffer, 0, read)
                                position += read
                                chunkWritten += read
                                chunkProgress[chunkIndex]?.set(chunkWritten)
                            }
                        }
                    }
                    if (chunkWritten != expectedLength) {
                        throw IOException("Short range read: $chunkWritten of $expectedLength bytes for range $start-$end")
                    }
                    return
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: FileChangedException) {
                throw e
            } catch (e: RangeRejectedException) {
                throw e
            } catch (e: DownloadException) {
                throw e
            } catch (e: IOException) {
                lastError = e
                if (invalidRangeAttempts >= maxRetries) {
                    throw DownloadException(
                        "Network error while downloading bytes $start-$end: ${e.message ?: "connection lost"}. Pause and resume, or try again.",
                        e,
                    )
                }
                invalidRangeAttempts++
                delay(600L * invalidRangeAttempts + random.nextInt(300))
            } catch (e: Exception) {
                lastError = e
                throw DownloadException(e.message ?: "Download failed while reading a byte range.", e)
            } finally {
                active.decrementAndGet()
            }
        }
    }

    // ---------------------------------------------------------------------
    // HTTP helpers
    // ---------------------------------------------------------------------

    private suspend fun executeWithRetry(request: Request, maxRetries: Int): Response {
        var attempt = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            val call = client.newCall(request)
            activeCalls += call
            try {
                val response = call.execute()
                val code = response.code
                val retryable = code == 429 || code == 503 || code == 408 || code >= 500
                if (retryable && attempt < maxRetries) {
                    val retryAfterMs = parseRetryAfterMs(response.header("Retry-After"))
                        ?: when (code) {
                            429 -> 2_000L * (attempt + 1)
                            503 -> 1_500L * (attempt + 1)
                            else -> 800L * (attempt + 1)
                        }
                    response.close()
                    delay(retryAfterMs.coerceIn(200L, 60_000L))
                    attempt++
                    continue
                }
                return response
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                if (attempt < maxRetries && !call.isCanceled()) {
                    delay(600L * (attempt + 1))
                    attempt++
                    continue
                }
                throw DownloadException("Network error: ${e.message ?: "connection failed"}. Check your connection and try again.", e)
            } finally {
                activeCalls -= call
            }
        }
    }

    private fun cancelActive() {
        activeCalls.toList().forEach { runCatching { it.cancel() } }
        activeCalls.clear()
    }

    @Synchronized
    private fun persistMeta(
        metaFile: File,
        url: String,
        etag: String?,
        lastModified: String?,
        total: Long,
        chunkSize: Long,
        completed: Set<Int>,
    ) {
        runCatching {
            metaFile.parentFile?.mkdirs()
            val meta = PartialMeta(
                url = url,
                etag = etag,
                lastModified = lastModified,
                total = total,
                chunkSize = chunkSize,
                completed = completed.sorted(),
            )
            metaFile.writeText(gson.toJson(meta))
        }
    }

    internal data class ProbeResult(
        val supportsRanges: Boolean,
        val total: Long,
        val etag: String?,
        val lastModified: String?,
    )

    data class ContentRange(val start: Long, val end: Long, val total: Long?)

    companion object {
        const val MAX_CONNECTIONS = 32
        const val MIN_CHUNK_BYTES = 16L * 1024L
        private const val BUFFER_BYTES = 64 * 1024
        private const val EMIT_INTERVAL_MS = 250L

        fun ceilDiv(value: Long, divisor: Long): Long {
            if (divisor <= 0L) return value
            return (value + divisor - 1L) / divisor
        }

        fun chunkLength(index: Int, chunkSize: Long, total: Long): Long {
            val start = index.toLong() * chunkSize
            if (start >= total) return 0L
            return minOf(chunkSize, total - start)
        }

        /** Parses "bytes start-end/total" or an unknown total shown as an asterisk. */
        fun parseContentRange(header: String?): ContentRange? {
            val value = header?.trim() ?: return null
            val match = Regex("^bytes\\s+(\\d+)-(\\d+)/(\\d+|\\*)$", RegexOption.IGNORE_CASE).matchEntire(value)
                ?: return null
            val start = match.groupValues[1].toLongOrNull() ?: return null
            val end = match.groupValues[2].toLongOrNull() ?: return null
            val totalRaw = match.groupValues[3]
            val total = if (totalRaw == "*") null else totalRaw.toLongOrNull() ?: return null
            if (start < 0 || end < start) return null
            if (total != null && end >= total) return null
            return ContentRange(start, end, total)
        }

        fun parseRetryAfterMs(header: String?): Long? {
            val raw = header?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            raw.toLongOrNull()?.let { seconds -> return seconds.coerceIn(0L, 60L) * 1000L }
            // HTTP-date Retry-After
            return runCatching {
                val date = java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", java.util.Locale.US)
                    .apply { timeZone = java.util.TimeZone.getTimeZone("GMT") }
                    .parse(raw)
                (date.time - System.currentTimeMillis()).coerceIn(0L, 60_000L)
            }.getOrNull()
        }

        private fun sameValidator(saved: String?, current: String?): Boolean =
            saved == null || current == null || saved == current

        fun httpMessage(code: Int): String = when (code) {
            416 -> "The server rejected the requested byte range (HTTP 416)."
            429 -> "The server is rate limiting downloads (HTTP 429). Wait and try again."
            503 -> "The server is busy (HTTP 503). Try again later."
            403 -> "The server refused this download (HTTP 403)."
            404 -> "The file was not found on the server (HTTP 404)."
            else -> "Download failed: the server returned HTTP $code."
        }
    }
}
