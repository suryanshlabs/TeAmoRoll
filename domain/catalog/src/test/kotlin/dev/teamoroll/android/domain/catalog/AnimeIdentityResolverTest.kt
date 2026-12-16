package dev.teamoroll.android.domain.catalog

import dev.teamoroll.android.core.model.AnimeTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimeIdentityResolverTest {

    private fun remote(
        id: String,
        romaji: String,
        english: String? = null,
        synonyms: List<String> = emptyList(),
        year: Int? = null,
        format: String? = "TV",
    ) = ProviderAnime(
        providerEntryId = id,
        title = AnimeTitle(romaji = romaji, english = english),
        alternativeTitles = synonyms,
        seasonYear = year,
        format = format,
    )

    private fun candidate(
        id: Long,
        titles: List<String>,
        year: Int? = null,
        format: String? = "TV",
    ) = CanonicalCandidate(
        id = id,
        providerId = "tenrai",
        providerEntryId = id.toString(),
        titles = titles,
        normalizedTitles = titles.map(AnimeIdentityResolver::normalizeTitle).toSet(),
        year = year,
        format = format,
        episodeCount = null,
    )

    private fun existing(
        candidates: List<CanonicalCandidate> = emptyList(),
        mappings: Map<String, Long> = emptyMap(),
    ) = IdentityCandidateSet(mappings, candidates)

    private fun existingId(match: IdentityMatch): Long? = (match as? IdentityMatch.Existing)?.canonicalId

    @Test
    fun knownProviderMappingWinsFirst() {
        val match = AnimeIdentityResolver.resolve(
            providerId = "tenrai",
            remote = remote("200", "Completely Different Title"),
            existing = existing(
                candidates = listOf(candidate(1L, listOf("Completely Different Title"))),
                mappings = mapOf("tenrai:200" to 5L),
            ),
        )
        assertEquals(5L, existingId(match))
        assertEquals("provider-mapping", (match as IdentityMatch.Existing).reason)
    }

    @Test
    fun exactNormalizedTitleMergesSameFormatAndYear() {
        val match = AnimeIdentityResolver.resolve(
            providerId = "tenrai",
            remote = remote("2", "  Frieren: Beyond Journey's End! ", year = 2023),
            existing = existing(candidates = listOf(candidate(1L, listOf("Frieren: Beyond Journey's End"), year = 2023))),
        )
        assertEquals(1L, existingId(match))
        assertEquals("exact-title", (match as IdentityMatch.Existing).reason)
    }

    @Test
    fun sameTitleDifferentFormatIsNotMerged() {
        val match = AnimeIdentityResolver.resolve(
            providerId = "tenrai",
            remote = remote("2", "A Silent Voice", year = 2016, format = "MOVIE"),
            existing = existing(candidates = listOf(candidate(1L, listOf("A Silent Voice"), year = 2016, format = "TV"))),
        )
        assertEquals(IdentityMatch.New, match)
    }

    @Test
    fun remakeWithSameTitleButDifferentYearIsNotMerged() {
        val match = AnimeIdentityResolver.resolve(
            providerId = "tenrai",
            remote = remote("2", "Hunter x Hunter", year = 2011),
            existing = existing(candidates = listOf(candidate(1L, listOf("Hunter x Hunter"), year = 1999))),
        )
        assertEquals(IdentityMatch.New, match)
    }

    @Test
    fun differentSeasonIsNotMergedIntoFirstSeason() {
        val match = AnimeIdentityResolver.resolve(
            providerId = "tenrai",
            remote = remote("2", "Attack on Titan Season 2", english = "Attack on Titan Season 2", year = 2017),
            existing = existing(candidates = listOf(candidate(1L, listOf("Attack on Titan", "Shingeki no Kyojin"), year = 2013))),
        )
        assertEquals(IdentityMatch.New, match)
    }

    @Test
    fun firstSeasonWithSeasonSuffixMergesWhenYearAndFormatMatch() {
        val match = AnimeIdentityResolver.resolve(
            providerId = "tenrai",
            remote = remote("2", "Attack on Titan: Season 1", year = 2013),
            existing = existing(candidates = listOf(candidate(1L, listOf("Attack on Titan"), year = 2013))),
        )
        assertEquals(1L, existingId(match))
    }

    @Test
    fun alternativeTitleMatchesExistingAlias() {
        val match = AnimeIdentityResolver.resolve(
            providerId = "tenrai",
            remote = remote("2", "Kimetsu no Yaiba", synonyms = listOf("Demon Slayer"), year = 2019),
            existing = existing(candidates = listOf(candidate(1L, listOf("Demon Slayer: Kimetsu no Yaiba", "Demon Slayer"), year = 2019))),
        )
        assertEquals(1L, existingId(match))
    }

    @Test
    fun fuzzyTitleMatchesWithHighConfidence() {
        val match = AnimeIdentityResolver.resolve(
            providerId = "tenrai",
            remote = remote("2", "Shingeki no Kyojinn", year = 2013),
            existing = existing(candidates = listOf(candidate(1L, listOf("Shingeki no Kyojin"), year = 2013))),
        )
        assertEquals(1L, existingId(match))
        assertEquals("fuzzy-title", (match as IdentityMatch.Existing).reason)
    }

    @Test
    fun fuzzyMatchRejectsClearYearConflict() {
        val match = AnimeIdentityResolver.resolve(
            providerId = "tenrai",
            remote = remote("2", "Shingeki no Kyojinn", year = 2015),
            existing = existing(candidates = listOf(candidate(1L, listOf("Shingeki no Kyojin"), year = 2013))),
        )
        assertEquals(IdentityMatch.New, match)
    }

    @Test
    fun preferredCanonicalIdKeepsDetailsRowStable() {
        val match = AnimeIdentityResolver.resolve(
            providerId = "tenrai",
            remote = remote("2", "Some New Localised Title"),
            existing = existing(candidates = listOf(candidate(9L, listOf("Old Title")))),
            preferredCanonicalId = 9L,
        )
        assertEquals(9L, existingId(match))
    }

    @Test
    fun unrelatedTitlesDoNotMerge() {
        val match = AnimeIdentityResolver.resolve(
            providerId = "tenrai",
            remote = remote("2", "Death Note", year = 2006),
            existing = existing(candidates = listOf(candidate(1L, listOf("Fullmetal Alchemist"), year = 2006))),
        )
        assertEquals(IdentityMatch.New, match)
    }

    @Test
    fun normalizationHandlesPunctuationAndCase() {
        assertEquals("frieren beyond journeys end", AnimeIdentityResolver.normalizeTitle("Frieren: Beyond Journey's End!"))
        assertTrue(AnimeIdentityResolver.similarity("naruto", "naruto") > 0.99)
    }
}
