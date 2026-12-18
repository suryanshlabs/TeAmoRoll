package dev.teamoroll.android.data.catalog

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import dev.teamoroll.android.core.network.GitHubApi
import dev.teamoroll.android.core.network.GitHubHttpResponse
import dev.teamoroll.android.domain.catalog.AnimeMetadataProviderRegistry
import dev.teamoroll.android.domain.catalog.CatalogProviderIds
import dev.teamoroll.android.domain.catalog.CatalogSort
import dev.teamoroll.android.domain.catalog.MetadataException
import dev.teamoroll.android.domain.catalog.ProviderAnime
import dev.teamoroll.android.domain.catalog.ProviderPage
import dev.teamoroll.android.domain.catalog.TopCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

private fun testHeaders(vararg pairs: Pair<String, String>): Headers =
    Headers.Builder().apply { pairs.forEach { (name, value) -> add(name, value) } }.build()

class GitHubAnimeDatabaseProviderTest {

    private val releaseTag = "2026-50"

    private val databaseJsonLines = """
        {"license":{"name":"ODbL v1.0 + DbCL v1.0"},"lastUpdate":"2026-12-13"}
        {"sources":["https://myanimelist.net/anime/1","https://kitsu.app/anime/1"],"title":"Hero Tale","type":"TV","episodes":12,"status":"FINISHED","animeSeason":{"season":"FALL","year":2020},"picture":"https://cdn.myanimelist.net/images/anime/1.jpg","duration":{"value":24,"unit":"MINUTES"},"score":{"arithmeticMean":8.25},"synonyms":["Hero Story"],"studios":["Studio A"],"tags":["Action","Fantasy"]}
        {"sources":["https://anilist.co/anime/555"],"title":"Hero Tale Movie","type":"MOVIE","episodes":1,"status":"ONGOING","animeSeason":{"season":"SPRING","year":2021},"duration":{"value":90,"unit":"MINUTES"},"score":{"arithmeticMean":7.0},"tags":["Action"]}
        {"sources":[],"title":"No Stable Id"}
    """.trimIndent() + "\n"

    private fun releaseJson(tag: String, asset: Boolean = true): String {
        val assets = if (asset) {
            """[{"name":"${GitHubAnimeDatabaseProvider.DATABASE_ASSET}","browser_download_url":"https://github.com/cedya77/anime-offline-database/releases/download/$tag/anime-offline-database.jsonl","size":61585415}]"""
        } else {
            "[]"
        }
        return """{"tag_name":"$tag","published_at":"2026-12-13T06:48:13Z","assets":$assets}"""
    }

    private class FakeGitHubIndex : GitHubAnimeIndex {
        var meta = GitHubIndexMeta()
        val generations = LinkedHashMap<Long, LinkedHashMap<String, GitHubAnimeEntry>>()
        val insertBatchSizes = mutableListOf<Int>()
        val committedGenerations = mutableListOf<Long>()
        val discardedGenerations = mutableListOf<Long>()
        var clearCalls = 0

        override suspend fun meta(): GitHubIndexMeta = meta

        override suspend fun putMeta(meta: GitHubIndexMeta) {
            this.meta = meta
        }

        override suspend fun insertEntries(generation: Long, entries: List<GitHubAnimeEntry>) {
            insertBatchSizes += entries.size
            val target = generations.getOrPut(generation) { LinkedHashMap() }
            entries.forEach { target[it.id] = it }
        }

        override suspend fun commitGeneration(generation: Long, meta: GitHubIndexMeta) {
            val committed = generations[generation] ?: emptyMap()
            generations.clear()
            generations[generation] = LinkedHashMap(committed)
            committedGenerations += generation
            this.meta = meta
        }

        override suspend fun discardGeneration(generation: Long) {
            generations.remove(generation)
            discardedGenerations += generation
        }

        override suspend fun deleteGenerationsExcept(generation: Long) {
            generations.keys.toList().filter { it != generation }.forEach { generations.remove(it) }
        }

        override suspend fun search(query: GitHubSearchQuery): GitHubEntryPage {
            val filtered = generations[query.generation]?.values.orEmpty().filter { entry ->
                (query.tokens.isEmpty() || query.tokens.all { entry.searchText.contains(it) }) &&
                    (query.format == null || formatMatches(entry.type, query.format)) &&
                    (query.year == null || entry.year == query.year) &&
                    (query.genres.isEmpty() || query.genres.all { wanted ->
                        entry.tags.any { it.equals(wanted, ignoreCase = true) }
                    })
            }
            val sorted = when (query.sort) {
                CatalogSort.RELEVANCE -> {
                    if (query.tokens.isEmpty()) {
                        filtered.sortedWith(compareByDescending<GitHubAnimeEntry> { it.score ?: 0.0 }.thenBy { it.title.lowercase() })
                    } else {
                        val joined = query.tokens.joinToString(" ")
                        filtered.sortedWith(
                            compareByDescending<GitHubAnimeEntry> {
                                val title = it.title.lowercase()
                                when {
                                    title == joined -> 3
                                    title.startsWith(joined) -> 2
                                    else -> 1
                                }
                            }.thenByDescending { it.score ?: 0.0 }.thenBy { it.title.lowercase() },
                        )
                    }
                }
                CatalogSort.POPULARITY, CatalogSort.SCORE ->
                    filtered.sortedWith(compareByDescending<GitHubAnimeEntry> { it.score ?: 0.0 }.thenBy { it.title.lowercase() })
                CatalogSort.NEWEST ->
                    filtered.sortedWith(
                        compareByDescending<GitHubAnimeEntry> { it.year ?: 0 }
                            .thenByDescending { it.score ?: 0.0 }
                            .thenBy { it.title.lowercase() },
                    )
                CatalogSort.TITLE -> filtered.sortedBy { it.title.lowercase() }
            }
            return slice(sorted, query.page.coerceAtLeast(1), query.perPage.coerceIn(1, 50))
        }

        override suspend fun top(
            category: TopCategory,
            page: Int,
            perPage: Int,
            generation: Long,
        ): GitHubEntryPage {
            val entries = generations[generation]?.values.orEmpty()
            val sorted = when (category) {
                TopCategory.TRENDING, TopCategory.POPULAR, TopCategory.TOP_RATED ->
                    entries.sortedWith(compareByDescending<GitHubAnimeEntry> { it.score ?: 0.0 }.thenBy { it.title.lowercase() })
                TopCategory.RECENT ->
                    entries.sortedWith(
                        compareByDescending<GitHubAnimeEntry> { it.year ?: 0 }
                            .thenByDescending { it.score ?: 0.0 }
                            .thenBy { it.title.lowercase() },
                    )
            }
            return slice(sorted, page.coerceAtLeast(1), perPage.coerceIn(1, 50))
        }

        override suspend fun findById(generation: Long, id: String): GitHubAnimeEntry? =
            generations[generation]?.get(id)

        override suspend fun clear() {
            clearCalls++
            meta = GitHubIndexMeta()
            generations.clear()
            insertBatchSizes.clear()
            committedGenerations.clear()
            discardedGenerations.clear()
        }

        private fun formatMatches(raw: String?, wanted: String): Boolean {
            val type = raw?.uppercase() ?: return false
            if (type == wanted) return true
            return wanted == "TV_SHORT" && (type == "TV_SPECIAL" || type == "SPECIAL")
        }

        private fun slice(items: List<GitHubAnimeEntry>, page: Int, perPage: Int): GitHubEntryPage {
            val from = (page - 1) * perPage
            if (from >= items.size) return GitHubEntryPage(emptyList(), false)
            val end = (from + perPage).coerceAtMost(items.size)
            return GitHubEntryPage(items.subList(from, end).toList(), end < items.size)
        }
    }

    private class FakeGitHubApi(
        var tag: String = "2026-50",
        var etag: String = "\"etag-1\"",
        var database: String = "",
    ) : GitHubApi {
        var releaseCalls = 0
        var downloadCalls = 0
        val sentEtags = mutableListOf<String?>()
        val downloadedUrls = mutableListOf<String>()
        var releaseOverride: (suspend () -> GitHubHttpResponse<JsonElement>)? = null
        var downloadOverride: (suspend () -> GitHubHttpResponse<ResponseBody>)? = null

        override suspend fun latestRelease(etag: String?): GitHubHttpResponse<JsonElement> {
            releaseCalls++
            sentEtags += etag
            releaseOverride?.let { return it() }
            val assets = """[{"name":"${GitHubAnimeDatabaseProvider.DATABASE_ASSET}","browser_download_url":"https://github.com/cedya77/anime-offline-database/releases/download/$tag/anime-offline-database.jsonl","size":61585415}]"""
            val json = """{"tag_name":"$tag","published_at":"2026-12-13T06:48:13Z","assets":$assets}"""
            return GitHubHttpResponse(
                code = 200,
                headers = testHeaders("ETag" to this.etag),
                body = JsonParser.parseString(json),
            )
        }

        override suspend fun downloadAsset(url: String, accept: String): GitHubHttpResponse<ResponseBody> {
            downloadCalls++
            downloadedUrls += url
            downloadOverride?.let { return it() }
            return GitHubHttpResponse(
                code = 200,
                headers = testHeaders("Content-Type" to "application/json"),
                body = database.toResponseBody("application/json".toMediaType()),
            )
        }
    }

    private class Harness(
        database: String,
    ) {
        var now: Long = 1_000_000_000_000L
        val api = FakeGitHubApi(database = database)
        val index = FakeGitHubIndex()
        fun provider() = GitHubAnimeDatabaseProvider(
            api = api,
            index = index,
            io = Dispatchers.Unconfined,
            clock = { now },
        )
    }

    private fun Harness.search(
        provider: GitHubAnimeDatabaseProvider,
        query: String = "hero",
        page: Int = 1,
        perPage: Int = 10,
        genres: List<String> = emptyList(),
        format: String? = null,
        year: Int? = null,
        sort: CatalogSort = CatalogSort.RELEVANCE,
    ): ProviderPage = kotlinx.coroutines.runBlocking {
        provider.search(query, page, perPage, genres, format, year, sort)
    }

    @Test
    fun `release parsing reads tag, asset url and etag metadata`() {
        val release = GitHubDatabaseParser.parseRelease(releaseJson("2026-50"))
        assertEquals("2026-50", release.tagName)
        val asset = release.assets.single()
        assertEquals(GitHubAnimeDatabaseProvider.DATABASE_ASSET, asset.name)
        assertTrue(asset.browserDownloadUrl!!.startsWith("https://github.com/"))
    }

    @Test
    fun `provider is off by default and disabled provider receives no requests`() = runTest {
        val harness = Harness(databaseJsonLines)
        val provider = harness.provider()
        assertFalse(provider.info.enabled)
        assertFalse(provider.info.defaultEnabled)
        assertEquals(CatalogProviderIds.GITHUB_ANIME_DATABASE, provider.info.id)
        assertTrue(provider.info.attribution.contains("cedya77/anime-offline-database"))
        assertTrue(provider.info.attribution.contains("manami-project"))

        val registry = AnimeMetadataProviderRegistry(listOf(provider))
        assertTrue(registry.defaultEnabledIds().isEmpty())
        assertTrue(registry.active(emptySet()).isEmpty())
        assertEquals(0, harness.api.releaseCalls)
        assertEquals(0, harness.api.downloadCalls)
    }

    @Test
    fun `enabled provider streams into index, searches, paginates and maps details`() = runTest {
        val harness = Harness(databaseJsonLines)
        val provider = harness.provider()

        val page1 = provider.search("hero", 1, 1, emptyList(), null, null, CatalogSort.RELEVANCE)
        assertEquals(1, page1.items.size)
        assertEquals("mal:1", page1.items.single().providerEntryId)
        assertEquals(83, page1.items.single().averageScore)
        assertTrue(page1.hasNextPage)
        assertEquals(1, harness.api.releaseCalls)
        assertEquals(1, harness.api.downloadCalls)
        assertEquals(listOf(2), harness.index.insertBatchSizes)
        assertEquals("2026-50", harness.index.meta.releaseTag)
        assertEquals(2, harness.index.meta.entryCount)
        assertEquals("\"etag-1\"", harness.index.meta.etag)

        val page2 = provider.search("hero", 2, 1, emptyList(), null, null, CatalogSort.RELEVANCE)
        assertEquals("anilist:555", page2.items.single().providerEntryId)
        assertFalse(page2.hasNextPage)
        assertEquals(1, harness.api.downloadCalls)

        val movie = provider.search("hero", 1, 10, emptyList(), "MOVIE", 2021, CatalogSort.RELEVANCE)
        assertEquals("anilist:555", movie.items.single().providerEntryId)

        val byGenre = provider.search("", 1, 10, listOf("Fantasy"), null, null, CatalogSort.RELEVANCE)
        assertEquals(listOf("mal:1"), byGenre.items.map { it.providerEntryId })

        val detail = provider.details("mal:1")
        assertEquals(12, detail.episodes.size)
        assertEquals("Hero Story", detail.anime.alternativeTitles.single())
        assertTrue(detail.anime.externalLinks.isEmpty())

        val home = provider.home()
        assertEquals("mal:1", home.featured.first().providerEntryId)
        assertEquals(2, home.genres.size)
        assertTrue(provider.genres().containsAll(listOf("Action", "Fantasy")))
        val top = provider.top(TopCategory.RECENT, 1, 2)
        assertEquals("anilist:555", top.items.first().providerEntryId)
        assertFalse(top.hasNextPage)

        val missing = runCatching { provider.details("mal:999999") }.exceptionOrNull()
        assertTrue(missing is MetadataException)
        assertTrue(missing!!.message!!.contains("was not found"))
    }

    @Test
    fun `cache is reused inside refresh interval without new requests`() = runTest {
        val harness = Harness(databaseJsonLines)
        val provider = harness.provider()
        provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        harness.now += GitHubAnimeDatabaseProvider.REFRESH_INTERVAL_MS - 1L
        provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        assertEquals(1, harness.api.releaseCalls)
        assertEquals(1, harness.api.downloadCalls)
    }

    @Test
    fun `new release uses ETag and downloads once replacing old generation`() = runTest {
        val harness = Harness(databaseJsonLines)
        val provider = harness.provider()
        provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)

        harness.now += GitHubAnimeDatabaseProvider.REFRESH_INTERVAL_MS + 1L
        harness.api.tag = "2026-51"
        harness.api.etag = "\"etag-2\""
        harness.api.database = """
            {"license":{"name":"ODbL v1.0 + DbCL v1.0"}}
            {"sources":["https://myanimelist.net/anime/77"],"title":"New Show","type":"TV","episodes":24,"tags":["Drama"]}
        """.trimIndent() + "\n"

        val page = provider.search("new", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        assertEquals("mal:77", page.items.single().providerEntryId)
        assertEquals(listOf(null, "\"etag-1\""), harness.api.sentEtags)
        assertEquals(2, harness.api.releaseCalls)
        assertEquals(2, harness.api.downloadCalls)
        assertEquals("2026-51", harness.index.meta.releaseTag)
        assertEquals(1, harness.index.generations.size)
        assertTrue(harness.index.generations.keys.single() == harness.index.meta.activeGeneration)
        assertNull(harness.index.meta.lastError)
        val old = provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        assertTrue(old.items.isEmpty())
    }

    @Test
    fun `HTTP 304 reuses local dataset and updates check time`() = runTest {
        val harness = Harness(databaseJsonLines)
        val provider = harness.provider()
        provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        harness.now += GitHubAnimeDatabaseProvider.REFRESH_INTERVAL_MS + 1L
        harness.api.releaseOverride = {
            GitHubHttpResponse(304, testHeaders("ETag" to harness.api.etag), null)
        }
        val page = provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        assertEquals(2, page.items.size)
        assertEquals(2, harness.api.releaseCalls)
        assertEquals(1, harness.api.downloadCalls)
        assertEquals("\"etag-1\"", harness.api.sentEtags.last())
        assertEquals(harness.now, harness.index.meta.lastCheckedAt)
        assertNull(harness.index.meta.lastError)
    }

    @Test
    fun `rate limit 403 stores blocked state and next call makes zero requests`() = runTest {
        val harness = Harness(databaseJsonLines)
        val provider = harness.provider()
        val reset = harness.now / 1000L + 3600L
        harness.api.releaseOverride = {
            GitHubHttpResponse(
                403,
                testHeaders("X-RateLimit-Remaining" to "0", "X-RateLimit-Reset" to reset.toString()),
                null,
            )
        }
        val first = runCatching {
            provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        }.exceptionOrNull()
        assertTrue(first is MetadataException)
        val firstError = first as MetadataException
        assertTrue(firstError.message!!.contains("rate limiting"))
        assertEquals(3600L, firstError.retryAfterSeconds)
        assertEquals(1, harness.api.releaseCalls)
        assertTrue(harness.index.meta.apiBlockedUntilMs > harness.now)

        val second = runCatching {
            provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        }.exceptionOrNull()
        assertTrue(second is MetadataException)
        assertEquals(1, harness.api.releaseCalls)

        harness.now = harness.index.meta.apiBlockedUntilMs + 1000L
        harness.api.releaseOverride = null
        val recovered = provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        assertEquals(2, recovered.items.size)
        assertEquals(2, harness.api.releaseCalls)
    }

    @Test
    fun `429 Retry-After is respected`() = runTest {
        val harness = Harness(databaseJsonLines)
        val provider = harness.provider()
        harness.api.releaseOverride = {
            GitHubHttpResponse(429, testHeaders("Retry-After" to "120"), null)
        }
        val error = runCatching {
            provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        }.exceptionOrNull()
        assertTrue(error is MetadataException)
        val rateError = error as MetadataException
        assertEquals(120L, rateError.retryAfterSeconds)
        assertTrue(rateError.message!!.contains("2 minutes"))
        assertEquals(120_000L, harness.index.meta.apiBlockedUntilMs - harness.now)
    }

    @Test
    fun `rate limited refresh keeps local cache and persists blocked quota`() = runTest {
        val harness = Harness(databaseJsonLines)
        val provider = harness.provider()
        provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        harness.now += GitHubAnimeDatabaseProvider.REFRESH_INTERVAL_MS + 1L
        val reset = harness.now / 1000L + 1800L
        harness.api.releaseOverride = {
            GitHubHttpResponse(
                403,
                testHeaders("X-RateLimit-Remaining" to "0", "X-RateLimit-Reset" to reset.toString()),
                null,
            )
        }
        val page = provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        assertEquals(2, page.items.size)
        assertEquals(2, harness.api.releaseCalls)
        assertTrue(harness.index.meta.apiBlockedUntilMs > harness.now)
        assertEquals(0, harness.index.meta.apiRemaining)
        assertEquals(harness.now, harness.index.meta.lastCheckedAt)

        provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        assertEquals(2, harness.api.releaseCalls)
    }

    @Test
    fun `offline refresh falls back to local cache and backs off`() = runTest {
        val harness = Harness(databaseJsonLines)
        val provider = harness.provider()
        provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        harness.now += GitHubAnimeDatabaseProvider.REFRESH_INTERVAL_MS + 1L
        harness.api.releaseOverride = { throw IOException("offline") }
        val page = provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        assertEquals(2, page.items.size)
        assertEquals(2, harness.api.releaseCalls)
        assertEquals(harness.now, harness.index.meta.lastCheckedAt)
        assertNotNull(harness.index.meta.lastError)

        provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        assertEquals(2, harness.api.releaseCalls)
    }

    @Test
    fun `offline first load without cache returns clear error`() = runTest {
        val harness = Harness(databaseJsonLines)
        val provider = harness.provider()
        harness.api.releaseOverride = { throw IOException("offline") }
        val error = runCatching {
            provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        }.exceptionOrNull()
        assertTrue(error is MetadataException)
        assertTrue(error!!.message!!.contains("Could not reach GitHub"))
        assertFalse(harness.index.meta.hasLocalData)
    }

    @Test
    fun `failed new download keeps old generation and discards staging rows`() = runTest {
        val harness = Harness(databaseJsonLines)
        val provider = harness.provider()
        provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        val oldGeneration = harness.index.meta.activeGeneration

        harness.now += GitHubAnimeDatabaseProvider.REFRESH_INTERVAL_MS + 1L
        harness.api.tag = "2026-51"
        harness.api.downloadOverride = { throw IOException("download failed") }
        val page = provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        assertEquals("mal:1", page.items.first().providerEntryId)
        assertEquals("2026-50", harness.index.meta.releaseTag)
        assertEquals(oldGeneration, harness.index.meta.activeGeneration)
        assertEquals(listOf(oldGeneration), harness.index.generations.keys.toList())
        assertTrue(harness.index.discardedGenerations.isNotEmpty())
        assertEquals(harness.now, harness.index.meta.lastCheckedAt)
    }

    @Test
    fun `malformed new dataset keeps old cache and discards staging rows`() = runTest {
        val harness = Harness(databaseJsonLines)
        val provider = harness.provider()
        provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        val oldGeneration = harness.index.meta.activeGeneration

        harness.now += GitHubAnimeDatabaseProvider.REFRESH_INTERVAL_MS + 1L
        harness.api.tag = "2026-51"
        harness.api.database = """
            {"license":{"name":"ODbL v1.0 + DbCL v1.0"}}
            {"sources":["https://myanimelist.net/anime/99"],"title":"Broken Row","type":"TV"}
            {"sources":["https://myanimelist.net/anime/100"],"title":
        """.trimIndent() + "\n"
        val page = provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        assertEquals("mal:1", page.items.first().providerEntryId)
        assertEquals("2026-50", harness.index.meta.releaseTag)
        assertEquals(oldGeneration, harness.index.meta.activeGeneration)
        assertEquals(setOf(oldGeneration), harness.index.generations.keys)
        assertTrue(harness.index.discardedGenerations.isNotEmpty())
    }

    @Test
    fun `cancellation during asset download rethrows and removes staging rows`() = runTest {
        val harness = Harness(databaseJsonLines)
        val provider = harness.provider()
        harness.api.downloadOverride = { throw CancellationException("cancelled") }
        val error = runCatching {
            provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        }.exceptionOrNull()
        assertTrue(error is CancellationException)
        assertFalse(harness.index.meta.hasLocalData)
        assertTrue(harness.index.generations.isEmpty())
        assertTrue(harness.index.discardedGenerations.isNotEmpty())
    }

    @Test
    fun `cancellation during release request rethrows without persisting data`() = runTest {
        val harness = Harness(databaseJsonLines)
        val provider = harness.provider()
        harness.api.releaseOverride = { throw CancellationException("cancelled") }
        val error = runCatching {
            provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        }.exceptionOrNull()
        assertTrue(error is CancellationException)
        assertEquals(0, harness.api.downloadCalls)
        assertFalse(harness.index.meta.hasLocalData)
    }

    @Test
    fun `release without database asset fails with clear message`() = runTest {
        val harness = Harness(databaseJsonLines)
        val provider = harness.provider()
        harness.api.releaseOverride = {
            GitHubHttpResponse(
                200,
                testHeaders("ETag" to "x"),
                JsonParser.parseString(releaseJson("2026-50", asset = false)),
            )
        }
        val error = runCatching {
            provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        }.exceptionOrNull()
        assertTrue(error is MetadataException)
        assertTrue(error!!.message!!.contains("no anime database asset"))
        assertEquals(0, harness.api.downloadCalls)
    }

    @Test
    fun `large JSONL stream is inserted in bounded batches`() = runTest {
        val lines = buildString {
            append("""{"license":{"name":"ODbL v1.0 + DbCL v1.0"}}""").append('\n')
            for (i in 1..1200) {
                append("""{"sources":["https://myanimelist.net/anime/$i"],"title":"Bulk Show $i","type":"TV","episodes":12,"status":"FINISHED","animeSeason":{"year":2020},"score":{"arithmeticMean":7.5},"tags":["Action","Drama"]}""")
                append('\n')
            }
        }
        val harness = Harness(lines)
        val provider = harness.provider()
        val page = provider.search("bulk", 1, 20, emptyList(), null, null, CatalogSort.TITLE)
        assertEquals(20, page.items.size)
        assertTrue(page.hasNextPage)
        assertEquals(1, harness.api.downloadCalls)
        assertEquals(1200, harness.index.meta.entryCount)
        assertEquals(5, harness.index.insertBatchSizes.size)
        assertTrue(harness.index.insertBatchSizes.all { it <= GitHubAnimeDatabaseProvider.BATCH_SIZE })
        assertEquals(250, harness.index.insertBatchSizes.max())
        assertEquals(1200, harness.index.insertBatchSizes.sum())
    }

    @Test
    fun `clearCache removes local index and next search checks GitHub again`() = runTest {
        val harness = Harness(databaseJsonLines)
        val provider = harness.provider()
        provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        provider.clearCache()
        assertEquals(1, harness.index.clearCalls)
        assertFalse(harness.index.meta.hasLocalData)
        provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        assertEquals(2, harness.api.releaseCalls)
        assertEquals(2, harness.api.downloadCalls)
    }
}
