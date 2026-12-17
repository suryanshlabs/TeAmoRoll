package dev.teamoroll.android.domain.extension

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallPlannerTest {

    private val planner = InstallPlanner()

    private fun makePackage(name: String, versionCode: Long) = ExtensionPackage(
        packageName = name,
        versionName = "1.0.$versionCode",
        versionCode = versionCode,
        libVersion = 1.6,
        sourceClassNames = listOf("com.example.Source"),
    )

    private fun source(id: String, categories: Set<ContentCategory>, packageId: String) =
        SourceEntry(id = id, name = id, categories = categories, extensionPackageId = packageId)

    @Test
    fun `category install only contains packages for that category`() {
        val packages = listOf(makePackage("dev.example:manga", 1), makePackage("dev.example:manhwa", 1))
        val sources = listOf(
            source("teamoroll.test", setOf(ContentCategory.MANGA), "dev.example:manga"),
            source("teamoroll.other", setOf(ContentCategory.MANHWA), "dev.example:manhwa"),
        )
        val planned = planner.planForCategory(ContentCategory.MANGA, packages, sources, emptySet(), mutableSetOf())
        assertEquals(listOf("dev.example:manga"), planned.map { it.packageName })
    }

    @Test
    fun `installed packages are skipped`() {
        val packages = listOf(makePackage("dev.example:manga", 1))
        val sources = listOf(source("teamoroll.test", setOf(ContentCategory.MANGA), "dev.example:manga"))
        val planned = planner.planForCategory(ContentCategory.MANGA, packages, sources, setOf("dev.example:manga"), mutableSetOf())
        assertTrue(planned.size == 0)
    }

    @Test
    fun `package providing sources in two categories is installed once`() {
        val packages = listOf(makePackage("dev.example:dual", 1))
        val sources = listOf(source("teamoroll.dual", setOf(ContentCategory.MANGA, ContentCategory.MANHWA), "dev.example:dual"))
        val inProgress = mutableSetOf<String>()
        val mangaPlan = planner.planForCategory(ContentCategory.MANGA, packages, sources, emptySet(), inProgress)
        assertTrue(mangaPlan.size == 1)
        val manhwaPlan = planner.planForCategory(ContentCategory.MANHWA, packages, sources, emptySet(), inProgress)
        assertTrue(manhwaPlan.size == 0)
    }

    @Test
    fun `source install only installs its own package`() {
        val packages = listOf(makePackage("dev.example:manga", 1), makePackage("dev.example:manhwa", 1))
        val sources = listOf(
            source("teamoroll.test", setOf(ContentCategory.MANGA), "dev.example:manga"),
            source("teamoroll.other", setOf(ContentCategory.MANHWA), "dev.example:manhwa"),
        )
        val planned = planner.planForSource(sources.first(), packages, emptySet(), mutableSetOf())
        assertEquals(listOf("dev.example:manga"), planned.map { it.packageName })
    }
}
