package dev.teamoroll.android.data.catalog

import com.google.gson.JsonParseException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.Reader

class GitHubDatabaseStreamParserTest {

    private val sample = """
        {"license":{"name":"ODbL v1.0 + DbCL v1.0"},"lastUpdate":"2026-12-13"}
        {"sources":["https://myanimelist.net/anime/1","https://kitsu.app/anime/1"],"title":"Hero Tale","type":"TV","episodes":12,"status":"FINISHED","animeSeason":{"season":"FALL","year":2020},"picture":"https://cdn.myanimelist.net/images/anime/1.jpg","duration":{"value":24,"unit":"MINUTES"},"score":{"arithmeticMean":8.25},"synonyms":["Hero Story"],"studios":["Studio A"],"tags":["Action","Fantasy"]}
        {"sources":["https://anilist.co/anime/555"],"title":"Hero Tale Movie","type":"MOVIE","episodes":1,"status":"ONGOING","animeSeason":{"season":"SPRING","year":2021},"duration":{"value":90,"unit":"MINUTES"},"score":{"arithmeticMean":7.0},"tags":["Action"]}
        {"sources":[],"title":"No Stable Id"}
    """.trimIndent() + "\n"

    @Test
    fun `JSONL parser skips metadata and invalid rows and keeps compact fields`() {
        val entries = GitHubDatabaseParser.jsonLines(sample.reader()).toList()
        assertEquals(2, entries.size)
        assertEquals("mal:1", entries[0].id)
        assertEquals("Hero Tale", entries[0].title)
        assertEquals(12, entries[0].episodes)
        assertEquals(2020, entries[0].year)
        assertEquals(1440, entries[0].durationSeconds)
        assertEquals(8.25, entries[0].score!!, 0.001)
        assertEquals(listOf("Action", "Fantasy"), entries[0].tags)
        assertEquals("anilist:555", entries[1].id)
        assertEquals("ONGOING", entries[1].status)
    }

    @Test
    fun `JSONL parser accepts BOM and blank lines`() {
        val text = "\uFEFF" + """{"sources":["https://myanimelist.net/anime/8"],"title":"Blank Lines"}""" + "\n\n"
        val entries = GitHubDatabaseParser.jsonLines(text.reader()).toList()
        assertEquals(listOf("mal:8"), entries.map { it.id })
    }

    @Test
    fun `malformed JSONL line throws parse exception`() {
        val error = runCatching {
            GitHubDatabaseParser.jsonLines("""{"title":"broken"""" .reader()).toList()
        }.exceptionOrNull()
        assertTrue(error is JsonParseException || error is IllegalStateException)
    }

    /**
     * Generates 60,000 lines on demand. The sink keeps only counters, so the
     * test fails if the parser starts collecting entries in memory.
     */
    @Test
    fun `large dataset streams with bounded retained heap`() {
        val total = 60_000
        val reader = GeneratedJsonlReader(total)
        var count = 0
        var lastId = ""
        var totalTitleChars = 0L

        System.gc()
        Thread.sleep(80)
        val before = usedHeapBytes()
        val parsed = GitHubDatabaseParser.parseJsonLines(reader) { entry ->
            count++
            lastId = entry.id
            totalTitleChars += entry.title.length
        }
        val after = usedHeapBytes()
        System.gc()
        Thread.sleep(80)
        val retained = usedHeapBytes() - before
        println("LARGE_DATASET_STREAM total=$total retainedBytes=$retained")

        assertEquals(total, parsed)
        assertEquals(total, count)
        assertEquals("mal:$total", lastId)
        assertTrue(totalTitleChars > 0L)
        assertTrue(
            "Streaming parser retained ${retained / (1024 * 1024)} MB for $total entries",
            retained < MAX_RETAINED_BYTES,
        )
    }

    private fun usedHeapBytes(): Long {
        val runtime = Runtime.getRuntime()
        return runtime.totalMemory() - runtime.freeMemory()
    }

    /** Emits one JSONL line at a time without storing the dataset. */
    private class GeneratedJsonlReader(private val total: Int) : Reader() {
        private var lineIndex = 0
        private var current: String = metadataLine()
        private var position = 0

        override fun read(cbuf: CharArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (position >= current.length) {
                if (lineIndex >= total) return -1
                lineIndex++
                if (lineIndex > total) return -1
                current = entryLine(lineIndex)
                position = 0
            }
            val available = current.length - position
            val toCopy = minOf(len, available)
            current.toCharArray(cbuf, off, position, position + toCopy)
            position += toCopy
            return toCopy
        }

        override fun close() {
            position = current.length
            lineIndex = total
        }

        private fun metadataLine(): String =
            """{"license":{"name":"ODbL v1.0 + DbCL v1.0"},"lastUpdate":"2026-12-13"}""" + "\n"

        private fun entryLine(index: Int): String =
            """{"sources":["https://myanimelist.net/anime/$index"],"title":"Streaming Dataset Entry $index","type":"TV","episodes":12,"status":"FINISHED","animeSeason":{"season":"FALL","year":2020},"duration":{"value":24,"unit":"MINUTES"},"score":{"arithmeticMean":7.5},"tags":["Action","Drama"]}""" + "\n"
    }

    companion object {
        private const val MAX_RETAINED_BYTES = 24L * 1024L * 1024L
    }
}
