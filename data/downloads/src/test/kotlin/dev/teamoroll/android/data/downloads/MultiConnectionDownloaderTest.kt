package dev.teamoroll.android.data.downloads

import dev.teamoroll.android.domain.downloads.DownloadRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Controlled local HTTP server tests for the multi-connection download engine.
 * No external network is used.
 */
class MultiConnectionDownloaderTest {

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val downloader = MultiConnectionDownloader(client)

    private fun payload(size: Int): ByteArray = ByteArray(size) { index -> ((index * 31 + 7) and 0xFF).toByte() }

    private fun tempDir(): File = Files.createTempDirectory("download-test").toFile().also { it.deleteOnExit() }

    /** Controlled test server supporting Range, 206, 416, 429 and configurable ETag. */
    private class TestServer(
        initialData: ByteArray,
        @Volatile var etag: String = "\"v1\"",
        @Volatile var supportRanges: Boolean = true,
        @Volatile var rejectRangesWith416: Boolean = false,
        @Volatile var failFirstResponses: Int = 0,
        @Volatile var failureCode: Int = 429,
        @Volatile var invalidContentRange: Boolean = false,
        private val blockRangeNotStartingAtZero: CountDownLatch? = null,
    ) : AutoCloseable {
        @Volatile
        var data: ByteArray = initialData

        private val serverSocket = ServerSocket(0, 128, InetAddress.getByName("127.0.0.1"))
        private val executor = Executors.newCachedThreadPool()
        private val running = java.util.concurrent.atomic.AtomicBoolean(true)
        val requests = ConcurrentLinkedQueue<String>()
        val active = AtomicInteger(0)
        val maxActive = AtomicInteger(0)
        val rangedRequests = AtomicInteger(0)
        val failuresRemaining = AtomicInteger(failFirstResponses)

        val url: String get() = "http://127.0.0.1:${serverSocket.localPort}/file"

        init {
            Thread {
                while (running.get()) {
                    val socket = try {
                        serverSocket.accept()
                    } catch (_: Throwable) {
                        break
                    }
                    executor.execute { handle(socket) }
                }
            }.apply {
                isDaemon = true
                name = "download-test-server"
                start()
            }
        }

        fun clearRequests() {
            requests.clear()
            maxActive.set(0)
            rangedRequests.set(0)
        }

        private fun readLine(input: InputStream): String? {
            val builder = StringBuilder()
            while (true) {
                val value = input.read()
                if (value == -1) return if (builder.isEmpty()) null else builder.toString()
                if (value == '\n'.code) {
                    if (builder.endsWith("\r")) builder.setLength(builder.length - 1)
                    return builder.toString()
                }
                builder.append(value.toChar())
                if (builder.length > 16_384) return null
            }
        }

        private fun handle(socket: Socket) {
            val nowActive = active.incrementAndGet()
            maxActive.accumulateAndGet(nowActive, ::maxOf)
            try {
                socket.use { client ->
                    client.soTimeout = 20_000
                    val input = client.getInputStream().buffered()
                    val lines = mutableListOf<String>()
                    while (true) {
                        val line = readLine(input) ?: return
                        if (line.isEmpty()) break
                        lines += line
                        if (lines.size > 200) return
                    }
                    if (lines.isEmpty()) return
                    val rangeHeader = lines.drop(1)
                        .firstOrNull { it.startsWith("Range:", ignoreCase = true) }
                        ?.substringAfter(":")
                        ?.trim()
                    requests += (rangeHeader ?: "FULL")
                    val out = client.getOutputStream().buffered()

                    fun respond(code: Int, reason: String, headers: Map<String, String>, body: ByteArray) {
                        val head = buildString {
                            append("HTTP/1.1 ").append(code).append(' ').append(reason).append("\r\n")
                            headers.forEach { (name, value) -> append(name).append(": ").append(value).append("\r\n") }
                            append("Content-Length: ").append(body.size).append("\r\n")
                            append("Connection: close\r\n\r\n")
                        }
                        out.write(head.toByteArray(Charsets.ISO_8859_1))
                        if (body.isNotEmpty()) out.write(body)
                        out.flush()
                    }

                    if (failuresRemaining.getAndDecrement() > 0) {
                        respond(failureCode, "Failure", mapOf("Retry-After" to "0"), ByteArray(0))
                        return
                    }
                    if (rejectRangesWith416 && rangeHeader != null) {
                        respond(416, "Range Not Satisfiable", emptyMap(), ByteArray(0))
                        return
                    }
                    val current = data
                    val parsedRange = parseRange(rangeHeader, current.size.toLong())
                    if (supportRanges && parsedRange != null) {
                        rangedRequests.incrementAndGet()
                        val (start, end) = parsedRange
                        if (blockRangeNotStartingAtZero != null && start > 0L) {
                            blockRangeNotStartingAtZero.await(5, TimeUnit.SECONDS)
                        }
                        val slice = current.copyOfRange(start.toInt(), (end + 1).toInt())
                        val contentRange = if (invalidContentRange && end > 0L) {
                            "bytes ${start + 1}-${end + 1}/${current.size}"
                        } else {
                            "bytes $start-$end/${current.size}"
                        }
                        respond(
                            206,
                            "Partial Content",
                            mapOf(
                                "ETag" to etag,
                                "Accept-Ranges" to "bytes",
                                "Content-Range" to contentRange,
                            ),
                            slice,
                        )
                    } else {
                        val headers = mutableMapOf("ETag" to etag)
                        if (supportRanges) headers["Accept-Ranges"] = "bytes"
                        respond(200, "OK", headers, current)
                    }
                }
            } catch (_: Throwable) {
                runCatching { socket.close() }
            } finally {
                active.decrementAndGet()
            }
        }

        private fun parseRange(header: String?, size: Long): Pair<Long, Long>? {
            if (header == null) return null
            val match = Regex("bytes=(\\d+)-(\\d*)").matchEntire(header.trim()) ?: return null
            val start = match.groupValues[1].toLongOrNull() ?: return null
            val end = match.groupValues[2].toLongOrNull() ?: (size - 1)
            if (start < 0 || end < start || end >= size) return null
            return start to end
        }

        override fun close() {
            running.set(false)
            runCatching { serverSocket.close() }
            executor.shutdownNow()
        }
    }

    @Test
    fun parallelDownloadIsCorrectForAllConnectionOptions() = runBlocking {
        for (connections in listOf(2, 4, 8, 16, 32)) {
            val data = payload(2 * 1024 * 1024 + 12345)
            TestServer(data).use { server ->
                val dir = tempDir()
                val temp = File(dir, "file.part")
                val meta = File(dir, "file.part.meta.json")
                val result = downloader.download(
                    url = server.url,
                    tempFile = temp,
                    metaFile = meta,
                    userAgent = "test",
                    config = MultiConnectionConfig(requestedConnections = connections),
                )
                assertEquals("effective connections for $connections", connections, result.effectiveConnections)
                assertEquals(connections, result.requestedConnections)
                assertEquals(data.size.toLong(), result.bytesDownloaded)
                assertArrayEquals("file bytes for $connections", data, temp.readBytes())
                assertEquals(data.size.toLong(), temp.length())
                assertFalse("meta removed after success", meta.exists())
                assertTrue("server saw range requests for $connections", server.rangedRequests.get() >= connections)
                // Probe + one request per chunk.
                assertTrue(server.requests.size >= connections + 1)
            }
        }
    }

    @Test
    fun serverWithoutRangeSupportFallsBackToOneConnection() = runBlocking {
        val data = payload(512 * 1024)
        TestServer(data, supportRanges = false).use { server ->
            val dir = tempDir()
            val temp = File(dir, "fallback.part")
            val result = downloader.download(
                url = server.url,
                tempFile = temp,
                metaFile = File(dir, "fallback.part.meta.json"),
                userAgent = "test",
                config = MultiConnectionConfig(requestedConnections = 8),
            )
            assertEquals(8, result.requestedConnections)
            assertEquals(1, result.effectiveConnections)
            assertNotNull(result.note)
            assertTrue(result.note!!.contains("does not support parallel byte ranges"))
            assertArrayEquals(data, temp.readBytes())
        }
    }

    @Test
    fun http416RangeRejectionFallsBackToOneConnection() = runBlocking {
        val data = payload(300 * 1024)
        TestServer(data, rejectRangesWith416 = true).use { server ->
            val dir = tempDir()
            val temp = File(dir, "rejected.part")
            val result = downloader.download(
                url = server.url,
                tempFile = temp,
                metaFile = File(dir, "rejected.part.meta.json"),
                userAgent = "test",
                config = MultiConnectionConfig(requestedConnections = 4),
            )
            assertEquals(1, result.effectiveConnections)
            assertEquals(data.size.toLong(), result.bytesDownloaded)
            assertArrayEquals(data, temp.readBytes())
        }
    }

    @Test
    fun providerOrDeviceConnectionLimitCapsEffectiveConnections() = runBlocking {
        val data = payload(2 * 1024 * 1024)
        TestServer(data).use { server ->
            val dir = tempDir()
            val temp = File(dir, "capped.part")
            val result = downloader.download(
                url = server.url,
                tempFile = temp,
                metaFile = File(dir, "capped.part.meta.json"),
                userAgent = "test",
                config = MultiConnectionConfig(requestedConnections = 32, maxConnections = 4),
            )
            assertEquals(32, result.requestedConnections)
            assertEquals(4, result.effectiveConnections)
            assertTrue(result.note!!.contains("server or device limit allows 4"))
            assertTrue("active connections never exceeded provider cap", server.maxActive.get() <= 4)
            assertArrayEquals(data, temp.readBytes())
        }
    }

    @Test
    fun invalidContentRangeStopsWithClearError() = runBlocking {
        val data = payload(512 * 1024)
        TestServer(data, invalidContentRange = true).use { server ->
            val dir = tempDir()
            val temp = File(dir, "invalid.part")
            try {
                downloader.download(
                    url = server.url,
                    tempFile = temp,
                    metaFile = File(dir, "invalid.part.meta.json"),
                    userAgent = "test",
                    config = MultiConnectionConfig(requestedConnections = 2, maxRetries = 0),
                )
                fail("download should fail on invalid Content-Range")
            } catch (e: DownloadException) {
                assertTrue(e.message!!.contains("invalid Content-Range"))
            }
        }
    }

    @Test
    fun retryAfter429IsHonouredThenDownloadSucceeds() = runBlocking {
        val data = payload(256 * 1024)
        TestServer(data, failFirstResponses = 1, failureCode = 429).use { server ->
            val dir = tempDir()
            val temp = File(dir, "retry.part")
            val started = System.nanoTime()
            val result = downloader.download(
                url = server.url,
                tempFile = temp,
                metaFile = File(dir, "retry.part.meta.json"),
                userAgent = "test",
                config = MultiConnectionConfig(requestedConnections = 2),
            )
            val elapsedMs = (System.nanoTime() - started) / 1_000_000L
            assertTrue("Retry-After should delay the retry", elapsedMs >= 150L)
            assertTrue(server.requests.size >= 2)
            assertArrayEquals(data, temp.readBytes())
            assertEquals(data.size.toLong(), result.bytesDownloaded)
        }
    }

    @Test
    fun http503WithRetryAfterIsRetriedThenDownloadSucceeds() = runBlocking {
        val data = payload(128 * 1024)
        TestServer(data, failFirstResponses = 1, failureCode = 503).use { server ->
            val dir = tempDir()
            val temp = File(dir, "retry503.part")
            val result = downloader.download(
                url = server.url,
                tempFile = temp,
                metaFile = File(dir, "retry503.part.meta.json"),
                userAgent = "test",
                config = MultiConnectionConfig(requestedConnections = 2),
            )
            assertTrue(server.requests.size >= 3)
            assertArrayEquals(data, temp.readBytes())
            assertEquals(data.size.toLong(), result.bytesDownloaded)
        }
    }

    @Test
    fun cancelledParallelDownloadResumesFromCompletedChunks() = runBlocking {
        val data = payload(1024 * 1024)
        val blockSecond = CountDownLatch(1)
        TestServer(data, blockRangeNotStartingAtZero = blockSecond).use { server ->
            val dir = tempDir()
            val temp = File(dir, "resume.part")
            val meta = File(dir, "resume.part.meta.json")
            val chunkSize = 512L * 1024L
            val config = MultiConnectionConfig(requestedConnections = 2, chunkSizeBytes = chunkSize)

            val job = async(Dispatchers.IO) {
                downloader.download(
                    url = server.url,
                    tempFile = temp,
                    metaFile = meta,
                    userAgent = "test",
                    config = config,
                )
            }
            withTimeout(10_000) {
                while (!(meta.exists() && meta.readText().contains("\"completed\":[0]"))) {
                    delay(25)
                }
            }
            job.cancelAndJoin()
            blockSecond.countDown()
            assertTrue("partial file kept for resume", temp.exists())
            assertTrue(meta.exists())

            server.clearRequests()
            val resumed = downloader.download(
                url = server.url,
                tempFile = temp,
                metaFile = meta,
                userAgent = "test",
                config = config,
            )
            assertEquals(2, resumed.effectiveConnections)
            assertTrue("resume note is reported", resumed.note!!.contains("Resumed"))
            assertArrayEquals(data, temp.readBytes())
            assertFalse(meta.exists())
            // Second run must not re-request the already completed first half.
            assertFalse(server.requests.any { it == "bytes=0-${chunkSize - 1}" })
        }
    }

    @Test
    fun changedEtagRestartsInsteadOfMixingOldAndNewBytes() = runBlocking {
        val oldData = payload(1024 * 1024)
        val newData = ByteArray(1024 * 1024) { index -> ((index * 17 + 3) and 0xFF).toByte() }
        val blockSecond = CountDownLatch(1)
        TestServer(oldData, etag = "\"v1\"", blockRangeNotStartingAtZero = blockSecond).use { server ->
            val dir = tempDir()
            val temp = File(dir, "changed.part")
            val meta = File(dir, "changed.part.meta.json")
            val chunkSize = 512L * 1024L
            val config = MultiConnectionConfig(requestedConnections = 2, chunkSizeBytes = chunkSize)

            val job = async(Dispatchers.IO) {
                downloader.download(
                    url = server.url,
                    tempFile = temp,
                    metaFile = meta,
                    userAgent = "test",
                    config = config,
                )
            }
            withTimeout(10_000) {
                while (!(meta.exists() && meta.readText().contains("\"completed\":[0]"))) {
                    delay(25)
                }
            }
            job.cancelAndJoin()
            server.data = newData
            server.etag = "\"v2\""
            blockSecond.countDown()

            val result = downloader.download(
                url = server.url,
                tempFile = temp,
                metaFile = meta,
                userAgent = "test",
                config = config,
            )
            assertEquals(newData.size.toLong(), result.bytesDownloaded)
            assertArrayEquals("resume must restart when ETag changes", newData, temp.readBytes())
        }
    }

    @Test
    fun cancelledDownloadStopsAndDoesNotReportSuccess() = runBlocking {
        val data = payload(1024 * 1024)
        val blockSecond = CountDownLatch(1)
        TestServer(data, blockRangeNotStartingAtZero = blockSecond).use { server ->
            val dir = tempDir()
            val temp = File(dir, "cancel.part")
            val meta = File(dir, "cancel.part.meta.json")
            val job = async(Dispatchers.IO) {
                downloader.download(
                    url = server.url,
                    tempFile = temp,
                    metaFile = meta,
                    userAgent = "test",
                    config = MultiConnectionConfig(requestedConnections = 2, chunkSizeBytes = 512L * 1024L),
                )
            }
            withTimeout(10_000) {
                while (!(meta.exists() && meta.readText().contains("\"completed\":[0]"))) {
                    delay(25)
                }
            }
            job.cancelAndJoin()
            blockSecond.countDown()
            assertTrue(job.isCancelled)
            assertFalse(meta.readText().contains("[0,1]"))
        }
    }

    @Test
    fun insufficientSpaceIsRejectedBeforeDownload() {
        assertFalse(DownloadRules.hasEnoughSpace(DownloadRules.SAFETY_MARGIN_BYTES - 1L, null))
        assertTrue(DownloadRules.hasEnoughSpace(DownloadRules.SAFETY_MARGIN_BYTES + 1024L, 1024L))
        assertFalse(DownloadRules.hasEnoughSpace(DownloadRules.SAFETY_MARGIN_BYTES + 1024L, 2048L))
    }

    @Test
    fun contentRangeAndRetryAfterParsingIsStrict() {
        val valid = MultiConnectionDownloader.parseContentRange("bytes 0-99/1000")
        assertNotNull(valid)
        assertEquals(0L, valid!!.start)
        assertEquals(99L, valid.end)
        assertEquals(1000L, valid.total)
        assertEquals(null, MultiConnectionDownloader.parseContentRange("bytes 0-99/*")?.total)
        assertEquals(null, MultiConnectionDownloader.parseContentRange("items 0-99/1000"))
        assertEquals(null, MultiConnectionDownloader.parseContentRange("bytes 100-50/1000"))
        assertEquals(null, MultiConnectionDownloader.parseContentRange("bytes 0-1000/1000"))
        assertEquals(null, MultiConnectionDownloader.parseContentRange("bytes 0-99/0")?.takeIf { it.end >= 0 })
        assertEquals(3000L, MultiConnectionDownloader.parseRetryAfterMs("3"))
        assertEquals(60_000L, MultiConnectionDownloader.parseRetryAfterMs("999"))
        assertEquals(null, MultiConnectionDownloader.parseRetryAfterMs("not-a-date"))
    }
}
