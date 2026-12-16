package dev.teamoroll.android.domain.catalog

import dev.teamoroll.android.core.model.AnimeTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogAggregatorTest {

    private val tenrai = ProviderInfo(
        id = CatalogProviderIds.TENRAI,
        displayName = "Tenrai",
        attribution = "Tenrai attribution",
        enabled = true,
        defaultEnabled = true,
    )
    private val kitsu = ProviderInfo(
        id = CatalogProviderIds.KITSU,
        displayName = "Kitsu",
        attribution = "Kitsu attribution",
        enabled = true,
        defaultEnabled = true,
    )

    private fun remote(
        id: String,
        romaji: String,
        english: String? = null,
        year: Int? = 2023,
        format: String? = "TV",
        episodes: Int? = null,
        score: Int? = null,
        synopsis: String = "",
        genres: List<String> = emptyList(),
        poster: String? = null,
        alt: List<String> = emptyList(),
    ) = ProviderAnime(
        providerEntryId = id,
        title = AnimeTitle(romaji = romaji, english = english),
        alternativeTitles = alt,
        seasonYear = year,
        format = format,
        episodeCount = episodes,
        averageScore = score,
        synopsis = synopsis,
        genres = genres,
        posterUrl = poster,
    )

    private fun outcome(provider: ProviderInfo, items: List<ProviderAnime>, hasNext: Boolean = false): ProviderSearchOutcome =
        ProviderSearchOutcome(
            provider = provider,
            result = Result.success(ProviderPage(items = items, page = 1, hasNextPage = hasNext)),
        )

    private fun failure(provider: ProviderInfo, message: String): ProviderSearchOutcome =
        ProviderSearchOutcome(provider = provider, result = Result.failure(MetadataException(message)))

    @Test
    fun tenraiOnlyReturnsOneHitWithOneSource() {
        val merged = CatalogAggregator.merge(
            listOf(outcome(tenrai, listOf(remote("52991", "Sousou no Frieren")))),
            1,
        )
        assertEquals(1, merged.hits.size)
        assertEquals(1, merged.hits.first().sources.size)
        assertEquals("tenrai", merged.hits.first().sources.first().providerId)
        assertTrue(merged.failedProviders.isEmpty())
    }

    @Test
    fun kitsuOnlyReturnsOneHitWithOneSource() {
        val merged = CatalogAggregator.merge(
            listOf(outcome(kitsu, listOf(remote("46474", "Sousou no Frieren")))),
            1,
        )
        assertEquals(1, merged.hits.size)
        assertEquals("kitsu", merged.hits.first().primary.id)
        assertEquals(1, merged.hits.first().sources.size)
    }

    @Test
    fun sameAnimeFromBothProvidersIsMergedAndKeepsBothSources() {
        val merged = CatalogAggregator.merge(
            listOf(
                outcome(
                    tenrai,
                    listOf(
                        remote(
                            "52991",
                            "Sousou no Frieren",
                            english = "Frieren: Beyond Journey's End",
                            episodes = 28,
                            score = 92,
                            synopsis = "Elf mage travels.",
                            genres = listOf("Adventure", "Drama"),
                            poster = "https://img.tenrai/x.jpg",
                        ),
                    ),
                ),
                outcome(
                    kitsu,
                    listOf(
                        remote(
                            "46474",
                            "Sousou no Frieren",
                            english = "Frieren: Beyond Journey's End",
                            episodes = 28,
                            score = 89,
                            synopsis = "Kitsu synopsis",
                            genres = listOf("Fantasy", "Drama"),
                        ),
                    ),
                ),
            ),
            1,
        )
        assertEquals(1, merged.hits.size)
        val hit = merged.hits.first()
        assertEquals("tenrai", hit.primary.id)
        assertEquals("52991", hit.anime.providerEntryId)
        assertEquals(2, hit.sources.size)
        assertEquals(setOf("tenrai", "kitsu"), hit.sources.map { it.providerId }.toSet())
        assertEquals(2, hit.providerEntries.size)
        assertEquals("Elf mage travels.", hit.anime.synopsis)
        assertEquals(92, hit.anime.averageScore)
        assertEquals(listOf("Adventure", "Drama", "Fantasy"), hit.anime.genres)
        assertEquals("https://img.tenrai/x.jpg", hit.anime.posterUrl)
        assertEquals(listOf("Tenrai attribution", "Kitsu attribution"), hit.sources.map { it.attribution })
    }

    @Test
    fun differentAnimeStaySeparate() {
        val merged = CatalogAggregator.merge(
            listOf(
                outcome(tenrai, listOf(remote("1", "Cowboy Bebop"))),
                outcome(kitsu, listOf(remote("2", "Trigun"))),
            ),
            1,
        )
        assertEquals(2, merged.hits.size)
        assertEquals(listOf(1, 1), merged.hits.map { it.sources.size })
    }

    @Test
    fun remakeWithSameTitleButDifferentYearIsNotMerged() {
        val merged = CatalogAggregator.merge(
            listOf(
                outcome(tenrai, listOf(remote("100", "Fruits Basket", year = 2001))),
                outcome(kitsu, listOf(remote("200", "Fruits Basket", year = 2019))),
            ),
            1,
        )
        assertEquals(2, merged.hits.size)
    }

    @Test
    fun movieAndTvWithSameTitleAreNotMerged() {
        val merged = CatalogAggregator.merge(
            listOf(
                outcome(tenrai, listOf(remote("100", "A Silent Voice", year = 2016, format = "MOVIE"))),
                outcome(kitsu, listOf(remote("200", "A Silent Voice", year = 2016, format = "TV"))),
            ),
            1,
        )
        assertEquals(2, merged.hits.size)
    }

    @Test
    fun independentSeasonsWithDifferentTitlesAreNotMergedIntoBase() {
        val merged = CatalogAggregator.merge(
            listOf(
                outcome(tenrai, listOf(remote("100", "Attack on Titan", year = 2013, episodes = 25))),
                outcome(kitsu, listOf(remote("200", "Attack on Titan Season 2", year = 2017, episodes = 12))),
                outcome(kitsu, listOf(remote("201", "Attack on Titan Season 3", year = 2018, episodes = 22))),
            ),
            1,
        )
        // Season 2 and Season 3 both have Kitsu as provider so they stay in the same
        // provider section; they have different years and titles, so they stay separate.
        assertEquals(3, merged.hits.size)
    }

    @Test
    fun englishAliasFromOneProviderMatchesPrimaryTitleFromOther() {
        val merged = CatalogAggregator.merge(
            listOf(
                outcome(tenrai, listOf(remote("52991", "Sousou no Frieren", english = "Frieren: Beyond Journey's End"))),
                outcome(kitsu, listOf(remote("46474", "Frieren: Beyond Journey's End", english = null))),
            ),
            1,
        )
        assertEquals(1, merged.hits.size)
        assertEquals(2, merged.hits.first().sources.size)
    }

    @Test
    fun alternativeTitleMatches() {
        val merged = CatalogAggregator.merge(
            listOf(
                outcome(tenrai, listOf(remote("10", "Kimetsu no Yaiba", year = 2019, alt = listOf("Demon Slayer")))),
                outcome(kitsu, listOf(remote("20", "Demon Slayer", year = 2019))),
            ),
            1,
        )
        // "Demon Slayer" is an alternative title on the Tenrai record, so the same
        // year/format record from Kitsu resolves as an alternative-title match.
        assertEquals(1, merged.hits.size)
        assertEquals(2, merged.hits.first().sources.size)
    }

    @Test
    fun oneProviderFailureStillReturnsPartialResultsAndReportsFailure() {
        val merged = CatalogAggregator.merge(
            listOf(
                outcome(tenrai, listOf(remote("1", "Cowboy Bebop")), hasNext = true),
                failure(kitsu, "Kitsu returned HTTP 503."),
            ),
            1,
        )
        assertEquals(1, merged.hits.size)
        assertEquals(listOf("tenrai"), merged.succeededProviderIds)
        assertEquals(setOf("kitsu"), merged.failedProviders.keys)
        assertEquals("Kitsu returned HTTP 503.", merged.failedProviders["kitsu"])
        assertTrue(merged.hasNextPage)
    }

    @Test
    fun allProvidersFailingReturnsNoHitsAndNoSuccess() {
        val merged = CatalogAggregator.merge(
            listOf(
                failure(tenrai, "Tenrai timed out"),
                failure(kitsu, "Kitsu timed out"),
            ),
            1,
        )
        assertTrue(merged.hits.isEmpty())
        assertTrue(merged.succeededProviderIds.isEmpty())
        assertEquals(2, merged.failedProviders.size)
        assertFalse(merged.hasNextPage)
    }

    @Test
    fun providerOrderIsPreservedAndFirstProviderIsPrimary() {
        val merged = CatalogAggregator.merge(
            listOf(
                outcome(tenrai, listOf(remote("1", "Trigun"))),
                outcome(kitsu, listOf(remote("2", "Cowboy Bebop"))),
            ),
            1,
        )
        assertEquals(listOf("tenrai", "kitsu"), merged.succeededProviderIds)
        assertEquals("tenrai", merged.hits[0].primary.id)
        assertEquals("kitsu", merged.hits[1].primary.id)
        assertEquals(listOf("tenrai", "kitsu"), merged.sourcesForTest())
    }

    private fun AggregatedSearchPage.sourcesForTest(): List<String> =
        hits.flatMap { hit -> hit.sources.map { it.providerId } }

    @Test
    fun metadataMergeDoesNotOverwriteExistingFieldsWithBlankValues() {
        val base = remote(
            "1",
            "Title",
            english = "English",
            episodes = 24,
            score = 80,
            synopsis = "Base synopsis",
            genres = listOf("Action"),
            poster = "https://img/base.jpg",
        )
        val incoming = remote(
            "2",
            "Title",
            english = null,
            episodes = null,
            score = null,
            synopsis = "",
            genres = listOf("Action", "Drama"),
            poster = null,
        )
        val merged = CatalogAggregator.mergeProviderAnime(base, incoming)
        assertEquals("English", merged.title.english)
        assertEquals(24, merged.episodeCount)
        assertEquals(80, merged.averageScore)
        assertEquals("Base synopsis", merged.synopsis)
        assertEquals("https://img/base.jpg", merged.posterUrl)
        assertEquals(listOf("Action", "Drama"), merged.genres)
    }

    @Test
    fun singleSourceSearchStillReportsProviderPagePagination() {
        val merged = CatalogAggregator.merge(
            listOf(outcome(tenrai, listOf(remote("1", "Cowboy Bebop")), hasNext = false)),
            1,
        )
        assertEquals(1, merged.page)
        assertFalse(merged.hasNextPage)
    }
}
