package dev.teamoroll.android.domain.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CacheRulesTest {

    @Test
    fun exportScratchDirectoryIsNeverTreatedAsTemporaryCache() {
        assertFalse(CacheRules.isTemporaryCacheEntry(CacheRules.EXPORT_TEMP_DIR))
    }

    @Test
    fun imageCacheHasItsOwnCategory() {
        assertFalse(CacheRules.isTemporaryCacheEntry(CacheRules.IMAGE_CACHE_DIR))
        assertTrue(CacheRules.isTemporaryCacheEntry("http_cache"))
        assertTrue(CacheRules.isTemporaryCacheEntry("coil_tmp"))
    }

    @Test
    fun usageAlwaysContainsEveryCategoryOnceInStableOrder() {
        val normalized = CacheRules.normalizeUsage(
            listOf(
                CacheCategoryUsage(CacheCategory.METADATA, 500L),
                CacheCategoryUsage(CacheCategory.IMAGE, -10L),
            ),
        )
        assertEquals(CacheCategory.entries, normalized.map { it.category })
        assertEquals(0L, normalized.first { it.category == CacheCategory.IMAGE }.bytes)
        assertEquals(500L, normalized.first { it.category == CacheCategory.METADATA }.bytes)
        assertEquals(0L, normalized.first { it.category == CacheCategory.TEMPORARY }.bytes)
    }

    @Test
    fun duplicateCategoryEntriesAreMergedByFirstValue() {
        val normalized = CacheRules.normalizeUsage(
            listOf(
                CacheCategoryUsage(CacheCategory.IMAGE, 120L),
                CacheCategoryUsage(CacheCategory.IMAGE, 999L),
            ),
        )
        assertEquals(1, normalized.count { it.category == CacheCategory.IMAGE })
        assertEquals(120L, normalized.first { it.category == CacheCategory.IMAGE }.bytes)
    }

    @Test
    fun totalBytesSumsNonNegativeValues() {
        val usages = listOf(
            CacheCategoryUsage(CacheCategory.IMAGE, 100L),
            CacheCategoryUsage(CacheCategory.TEMPORARY, 200L),
            CacheCategoryUsage(CacheCategory.METADATA, -5L),
        )
        assertEquals(300L, CacheRules.totalBytes(usages))
    }

    @Test
    fun freedBytesNeverGoesNegative() {
        assertEquals(40L, CacheRules.freedBytes(100L, 60L))
        assertEquals(0L, CacheRules.freedBytes(60L, 100L))
    }

    @Test
    fun everyClearNeedsConfirmationWithKeptDataNote() {
        CacheCategory.entries.forEach { category ->
            assertTrue(CacheRules.requiresConfirmation(category))
            val message = CacheRules.confirmMessage(category)
            assertTrue(message.isNotBlank())
            assertTrue(message.contains(category.keptNote))
            assertTrue(CacheRules.confirmTitle(category).startsWith("Clear"))
        }
    }
}
