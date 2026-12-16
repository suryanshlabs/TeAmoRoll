package dev.teamoroll.android.data.catalog

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import dev.teamoroll.android.core.network.KitsuApi
import dev.teamoroll.android.core.network.TenraiApi
import dev.teamoroll.android.domain.catalog.MetadataException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ProviderMappingTest {

    private val gson = Gson()

    private fun json(text: String): JsonElement = JsonParser.parseString(text)

    private val tenraiSample = """
        {
          "data": {
            "mal_id": 52991,
            "title": "Sousou no Frieren",
            "title_english": "Frieren: Beyond Journey's End",
            "title_japanese": "葬送のフリーレン",
            "title_synonyms": ["Frieren"],
            "type": "TV",
            "episodes": 28,
            "status": "Finished Airing",
            "aired": {"from": "2023-09-29T00:00:00+00:00"},
            "duration": "24 min per ep",
            "score": 9.3,
            "synopsis": "<p>Elf mage <i>Frieren</i> travels.</p>",
            "images": {
              "webp": {"image_url": "https://cdn/small.webp", "large_image_url": "https://cdn/large.webp"},
              "jpg": {"image_url": "https://cdn/small.jpg", "large_image_url": "https://cdn/large.jpg"}
            },
            "genres": [{"name": "Adventure"}, {"name": "Drama"}],
            "studios": [{"name": "Madhouse"}],
            "season": "fall",
            "year": 2023,
            "streaming": [{"name": "Crunchyroll", "url": "https://www.crunchyroll.com/series/x"}],
            "relations": [
              {
                "relation": "Sequel",
                "entry": [
                  {"mal_id": 59970, "type": "anime", "name": "Sousou no Frieren 2nd Season", "media_type": "tv"},
                  {"mal_id": 123, "type": "manga", "name": "Sousou no Frieren Manga", "media_type": "manga"}
                ]
              }
            ]
          }
        }
    """.trimIndent()

    private fun tenraiProvider(detailsJson: String = tenraiSample) = TenraiProvider(
        api = object : TenraiApi {
            override suspend fun anime(query: Map<String, String>): JsonElement = json("""{"data": []}""")
            override suspend fun animeFull(id: String, query: Map<String, String>): JsonElement = json(detailsJson)
            override suspend fun topAnime(query: Map<String, String>): JsonElement = json("""{"data": []}""")
            override suspend fun seasonNow(query: Map<String, String>): JsonElement = json("""{"data": []}""")
            override suspend fun genres(query: Map<String, String>): JsonElement = json("""{"data": []}""")
        },
        gson = gson,
    )

    @Test
    fun tenraiListResponseParsesJikanCompatibleFields() {
        val response = gson.fromJson(tenraiSample, TenraiSingleResponse::class.java)
        val dto = response.data
        assertNotNull(dto)
        assertEquals(52991, dto!!.malId)
        assertEquals("Sousou no Frieren", dto.title)
        assertEquals("Frieren: Beyond Journey's End", dto.titleEnglish)
        assertEquals(28, dto.episodes)
        assertEquals(2023, dto.year)
        assertEquals("https://cdn/large.webp", dto.images?.webp?.largeImageUrl)
        assertEquals("Sequel", dto.relations?.first()?.relation)
        assertEquals(2, dto.relations?.first()?.entry?.size)
        assertEquals("tv", dto.relations?.first()?.entry?.first()?.mediaType)
    }

    @Test
    fun tenraiAnimeMappingNormalizesScoreDurationAndFields() {
        val dto = gson.fromJson(tenraiSample, TenraiSingleResponse::class.java).data!!
        val provider = tenraiProvider()
        val anime = provider.mapAnime(dto)!!
        assertEquals("52991", anime.providerEntryId)
        assertEquals("Sousou no Frieren", anime.title.romaji)
        assertEquals("Frieren: Beyond Journey's End", anime.title.english)
        assertEquals("葬送のフリーレン", anime.title.native)
        assertEquals(listOf("Frieren"), anime.alternativeTitles)
        assertEquals("Elf mage Frieren travels.", anime.synopsis)
        assertEquals("https://cdn/large.webp", anime.posterUrl)
        assertEquals(93, anime.averageScore)
        assertEquals(28, anime.episodeCount)
        assertEquals(24, anime.durationMinutes)
        assertEquals("TV", anime.format)
        assertEquals("FINISHED", anime.status)
        assertEquals(2023, anime.seasonYear)
        assertEquals("FALL", anime.season)
        assertEquals(listOf("Adventure", "Drama"), anime.genres)
        assertEquals(listOf("Madhouse"), anime.studios)
        assertTrue(anime.externalLinks.any { it.site == "Crunchyroll" && it.url.startsWith("https://www.crunchyroll.com") })
        assertNull(provider.mapAnime(TenraiAnimeDto(malId = 0, title = "Bad")) )
    }

    @Test
    fun tenraiDetailMappingKeepsAnimeRelationsAndSkipsManga() = runBlocking {
        val detail = tenraiProvider().details("52991")
        assertEquals("52991", detail.anime.providerEntryId)
        assertEquals(1, detail.relations.size)
        assertEquals("SEQUEL", detail.relations.first().relationType)
        assertEquals("59970", detail.relations.first().providerEntryId)
        assertEquals("TV", detail.relations.first().format)
        assertEquals(28, detail.episodes.size)
    }

    @Test
    fun tenraiRejectsInvalidProviderId() = runBlocking {
        try {
            tenraiProvider().details("abc")
            fail("invalid id should fail")
        } catch (e: MetadataException) {
            assertTrue(e.message!!.contains("not valid"))
        }
    }

    @Test
    fun tenraiFormatAndDurationHelpers() {
        assertEquals("TV_SHORT", TenraiProvider.normalizeFormat("tv short"))
        assertEquals("SPECIAL", TenraiProvider.normalizeFormat("TV Special"))
        assertEquals("MOVIE", TenraiProvider.normalizeFormat("film"))
        assertEquals("RELEASING", TenraiProvider.normalizeStatus("Currently Airing"))
        assertEquals("NOT_YET_RELEASED", TenraiProvider.normalizeStatus("Not yet aired"))
        assertEquals(130, TenraiProvider.parseDurationMinutes("2 hr 10 min"))
        assertEquals(120, TenraiProvider.parseDurationMinutes("2 hr"))
        assertEquals(24, TenraiProvider.parseDurationMinutes("24 min per ep"))
        assertNull(TenraiProvider.parseDurationMinutes("Unknown"))
        assertEquals("tv_special", TenraiProvider.apiFormat("TV_SHORT"))
        assertNull(TenraiProvider.apiFormat("UNKNOWN"))
    }

    private val kitsuSample = """
        {
          "data": [
            {
              "id": "46474",
              "attributes": {
                "canonicalTitle": "Sousou no Frieren",
                "titles": {"en_jp": "Sousou no Frieren", "en": "Frieren: Beyond Journey's End", "ja_jp": "葬送のフリーレン"},
                "abbreviatedTitles": ["Frieren"],
                "synopsis": "<p>Elf mage travels.</p>",
                "averageRating": "89.31",
                "subtype": "TV",
                "status": "finished",
                "episodeCount": 28,
                "episodeLength": 24,
                "startDate": "2023-09-29",
                "posterImage": {"large": "https://kitsu/poster.jpg"},
                "coverImage": {"large": "https://kitsu/cover.jpg"}
              },
              "relationships": {
                "categories": {"data": [{"id": "1", "type": "categories"}, {"id": "2", "type": "categories"}]}
              }
            }
          ],
          "included": [
            {"id": "1", "type": "categories", "attributes": {"title": "Adventure"}},
            {"id": "2", "type": "categories", "attributes": {"title": "Drama"}}
          ],
          "links": {"next": "https://kitsu.io/api/edge/anime?page[offset]=20"},
          "meta": {"count": 1}
        }
    """.trimIndent()

    private fun kitsuProvider() = KitsuProvider(
        api = object : KitsuApi {
            override suspend fun anime(query: Map<String, String>): JsonElement = json(kitsuSample)
            override suspend fun animeDetail(id: String, query: Map<String, String>): JsonElement = json("""{"data": null}""")
            override suspend fun genres(query: Map<String, String>): JsonElement = json("""{"data": []}""")
        },
        gson = gson,
    )

    @Test
    fun kitsuJsonApiMappingReadsTitlesImagesCategoriesAndPagination() = runBlocking {
        val response = gson.fromJson(kitsuSample, KitsuListResponse::class.java)
        assertEquals(2, response.included?.size)
        assertNotNull(response.links?.next)
        val provider = kitsuProvider()
        val page = provider.search("Frieren", 1, 20, emptyList(), null, null, dev.teamoroll.android.domain.catalog.CatalogSort.RELEVANCE)
        assertEquals(1, page.items.size)
        assertTrue(page.hasNextPage)
        val anime = page.items.first()
        assertEquals("46474", anime.providerEntryId)
        assertEquals("Sousou no Frieren", anime.title.romaji)
        assertEquals("Frieren: Beyond Journey's End", anime.title.english)
        assertEquals("葬送のフリーレン", anime.title.native)
        assertEquals("Elf mage travels.", anime.synopsis)
        assertEquals(89, anime.averageScore)
        assertEquals("TV", anime.format)
        assertEquals("FINISHED", anime.status)
        assertEquals(28, anime.episodeCount)
        assertEquals(24, anime.durationMinutes)
        assertEquals(2023, anime.seasonYear)
        assertEquals("https://kitsu/poster.jpg", anime.posterUrl)
        assertEquals("https://kitsu/cover.jpg", anime.bannerUrl)
        assertEquals(listOf("Adventure", "Drama"), anime.genres)
        assertTrue(anime.alternativeTitles.contains("Frieren"))
        assertTrue(anime.alternativeTitles.contains("Frieren: Beyond Journey's End"))
    }

    @Test
    fun kitsuSearchFiltersByUnsupportedServerSideFormatAndYearLocally() = runBlocking {
        val provider = kitsuProvider()
        val movieOnly = provider.search("Frieren", 1, 20, emptyList(), "MOVIE", null, dev.teamoroll.android.domain.catalog.CatalogSort.RELEVANCE)
        assertTrue(movieOnly.items.isEmpty())
        val wrongYear = provider.search("Frieren", 1, 20, emptyList(), null, 2024, dev.teamoroll.android.domain.catalog.CatalogSort.RELEVANCE)
        assertTrue(wrongYear.items.isEmpty())
        val matching = provider.search("Frieren", 1, 20, emptyList(), "TV", 2023, dev.teamoroll.android.domain.catalog.CatalogSort.RELEVANCE)
        assertEquals(1, matching.items.size)
    }

    @Test
    fun kitsuHelpers() {
        assertEquals("RELEASING", KitsuProvider.normalizeStatus("current"))
        assertEquals("NOT_YET_RELEASED", KitsuProvider.normalizeStatus("upcoming"))
        assertEquals("TV_SHORT", KitsuProvider.normalizeFormat("TV Short"))
        assertNull(KitsuProvider.normalizeFormat(null))
    }
}
