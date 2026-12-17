package dev.teamoroll.android.domain.extension

import org.junit.Assert.assertEquals
import org.junit.Test

class SourceCategoryResolverTest {

    @Test
    fun `known source id maps to its categories`() {
        assertEquals(setOf(ContentCategory.MANGA), SourceCategoryResolver.categoriesOf("teamoroll.test"))
    }

    @Test
    fun `unknown source id has no categories`() {
        assertEquals(emptySet<ContentCategory>(), SourceCategoryResolver.categoriesOf("unknown.source"))
    }
}
