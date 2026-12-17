package dev.teamoroll.android.data.catalog

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import dev.teamoroll.android.core.network.GitHubApi
import dev.teamoroll.android.domain.catalog.AnimeMetadataProviderRegistry
import dev.teamoroll.android.domain.catalog.CatalogProviderIds
import dev.teamoroll.android.domain.catalog.CatalogSort
import dev.teamoroll.android.domain.catalog.MetadataException
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubAnimeDatabaseProviderTest {

    private val releaseJson = """
        {
          "tag_name": "2026-50",
          "published_at": "2026-12-13T06:48:13Z",
          "assets": [
            {
              "name": "anime-offline-database-minified.json",
              "browser_download_url": "https://github.com/cedya77/anime-offline-database/releases/download/2026-50/anime-offline-database-minified.json",
              "size": 61585427
            }
          ]
        }
    """.trimIndent()

    private val databaseJson = """
        {
          "license": {"name": "ODbL"},
          "lastUpdate": "2026-12-13",
          "data": [
            {
              "sources": ["https://myanimelist.net/anime/1", "https://kitsu.app/anime/1"],
              "title": "Hero Tale",
              "type": "TV",
              "episodes": 12,
              "status": "FINISHED",
              "animeSeason": {"season": "FALL", "year": 2020},
              "picture": "https://cdn.myanimelist.net/images/anime/1.jpg",
              "duration": {"value": 24, "unit": "MINUTES"},
              "score": {"arithmeticMean": 8.25},
              "synonyms": ["Hero Story"],
              "studios": ["Studio A"],
              "tags": ["Action", "Fantasy"]
            },
            {
              "sources": ["https://anilist.co/anime/555"],
              "title": "Hero Tale Movie",
              "type": "MOVIE",
              "episodes": 1,
              "status": "ONGOING",
              "animeSeason": {"season": "SPRING", "year": 2021},
              "duration": {"value": 90, "unit": "MINUTES"},
              "score": {"arithmeticMean": 7.0},
              "tags": ["Action"]
            },
            {
              "sources": [],
              "title": "No Stable Id"
            }
          ]
        }
    """.trimIndent()

    private class FakeGitHubApi(
        private val release: String,
        private val database: String,
    ) : GitHubApi {
        var releaseCalls = 0
        var downloadCalls = 0

        override suspend fun latestRelease(): JsonElement {
            releaseCalls++
            return JsonParser.parseString(release)
        }

        override suspend fun downloadAsset(url: String, accept: String): ResponseBody {
            downloadCalls++
            return database.toResponseBody("application/json".toMediaType())
        }
    }

    private fun provider(api: FakeGitHubApi) = GitHubAnimeDatabaseProvider(api, Gson())

    @Test
    fun `release parsing reads tag and asset url`() {
        val release = GitHubDatabaseParser.parseRelease(releaseJson)
        assertEquals("2026-50", release.tagName)
        val asset = release.assets.single()
        assertEquals(GitHubAnimeDatabaseProvider.DATABASE_ASSET, asset.name)
        assertTrue(asset.browserDownloadUrl!!.startsWith("https://github.com/"))
    }

    @Test
    fun `release without tag name is rejected`() {
        assertThrows(JsonParseException::class.java) {
            GitHubDatabaseParser.parseRelease("""{"assets":[]}""")
        }
    }

    @Test
    fun `database streaming parser keeps compact fields and stable ids`() {
        val entries = GitHubDatabaseParser.parseDatabase(databaseJson)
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
    fun `provider is off by default and disabled provider receives no requests`() = runTest {
        val api = FakeGitHubApi(releaseJson, databaseJson)
        val provider = provider(api)
        assertFalse(provider.info.enabled)
        assertFalse(provider.info.defaultEnabled)
        assertEquals(CatalogProviderIds.GITHUB_ANIME_DATABASE, provider.info.id)

        val registry = AnimeMetadataProviderRegistry(listOf(provider))
        assertTrue(registry.defaultEnabledIds().isEmpty())
        assertTrue(registry.active(emptySet()).isEmpty())
        assertEquals(0, api.releaseCalls)
        assertEquals(0, api.downloadCalls)
    }

    @Test
    fun `enabled provider loads release, searches, paginates and maps details`() = runTest {
        val api = FakeGitHubApi(releaseJson, databaseJson)
        val provider = provider(api)

        val page1 = provider.search(
            query = "hero",
            page = 1,
            perPage = 1,
            genres = emptyList(),
            format = null,
            year = null,
            sort = CatalogSort.RELEVANCE,
        )
        assertEquals(1, page1.items.size)
        assertEquals("mal:1", page1.items.single().providerEntryId)
        assertEquals(83, page1.items.single().averageScore)
        assertTrue(page1.hasNextPage)
        assertEquals(1, api.releaseCalls)
        assertEquals(1, api.downloadCalls)

        val page2 = provider.search("hero", 2, 1, emptyList(), null, null, CatalogSort.RELEVANCE)
        assertEquals("anilist:555", page2.items.single().providerEntryId)
        assertFalse(page2.hasNextPage)
        assertEquals(1, api.downloadCalls)

        val movie = provider.search("hero", 1, 10, emptyList(), "MOVIE", 2021, CatalogSort.RELEVANCE)
        assertEquals("anilist:555", movie.items.single().providerEntryId)

        val byGenre = provider.search("", 1, 10, listOf("Fantasy"), null, null, CatalogSort.RELEVANCE)
        assertEquals(listOf("mal:1"), byGenre.items.map { it.providerEntryId })

        val detail = provider.details("mal:1")
        assertEquals(12, detail.episodes.size)
        assertEquals("Hero Story", detail.anime.alternativeTitles.single())
        assertTrue(detail.anime.externalLinks.isEmpty())
    }

    @Test
    fun `release without database asset fails with clear message`() = runTest {
        val api = FakeGitHubApi("""{"tag_name":"2026-50","assets":[]}""", databaseJson)
        val provider = provider(api)
        val error = runCatching {
            provider.search("hero", 1, 10, emptyList(), null, null, CatalogSort.RELEVANCE)
        }.exceptionOrNull()
        assertTrue(error is MetadataException)
        assertTrue(error!!.message!!.contains("no anime database asset"))
    }
}
