package dev.teamoroll.android.domain.extension

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceCategoryResolverTest {

    @Test
    fun `declared categories win`() {
        assertEquals(
            setOf(ContentCategory.MANGA, ContentCategory.MANHWA),
            SourceCategoryResolver.categoriesOf(
                sourceId = "some.source",
                declaredCategories = setOf(ContentCategory.MANGA, ContentCategory.MANHWA),
            ),
        )
    }

    @Test
    fun `verified override is used when no categories are declared`() {
        val overrides = mapOf("verified.source" to setOf(ContentCategory.LIGHT_NOVEL))
        assertEquals(
            setOf(ContentCategory.LIGHT_NOVEL),
            SourceCategoryResolver.categoriesOf("verified.source", emptySet(), overrides),
        )
    }

    @Test
    fun `unknown source id has no categories even when the id looks descriptive`() {
        val declared = SourceCategoryResolver.categoriesOf("manga-manhwa-webtoon")
        assertTrue(declared.isEmpty())
        assertTrue(SourceCategoryResolver.isUnclassified("manga-manhwa-webtoon"))
    }

    @Test
    fun `blank source id has no categories`() {
        assertTrue(SourceCategoryResolver.categoriesOf("  ").isEmpty())
    }
}
