package dev.teamoroll.extension.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreSourceFactoryTest {

    private val sources = CoreSourceFactory().createSources()

    @Test
    fun everyRequiredCategoryHasAtLeastOneSource() {
        val categories = sources.map { source ->
            source.javaClass.getMethod("getCategory").invoke(source) as String
        }.toSet()
        listOf(
            "MANGA",
            "MANHWA",
            "MANHWA_18",
            "LIGHT_NOVEL",
            "ANIME_WEB",
            "ANIME_SCRAPER",
            "ANIME_API",
        ).forEach { required ->
            assertTrue("Missing source category $required", required in categories)
        }
    }

    @Test
    fun everySourceExposesIdentityAndCategory() {
        val ids = HashSet<Long>()
        sources.forEach { source ->
            val type = source.javaClass
            val id = type.getMethod("getId").invoke(source) as Long
            val name = type.getMethod("getName").invoke(source) as String
            val lang = type.getMethod("getLang").invoke(source) as String
            val category = type.getMethod("getCategory").invoke(source) as String
            val versionId = type.getMethod("getVersionId").invoke(source) as Int
            assertTrue("Duplicate source id $id", ids.add(id))
            assertTrue("Empty source name", name.isNotBlank())
            assertTrue("Empty language for $name", lang.isNotBlank())
            assertTrue("Empty category for $name", category.isNotBlank())
            assertTrue("Bad versionId for $name", versionId > 0)
        }
        assertEquals(sources.size, ids.size)
    }

    @Test
    fun entryPointClassMatchesManifestContract() {
        assertEquals("dev.teamoroll.extension.core.CoreSourceFactory", CoreSourceFactory::class.java.name)
    }
}
