package dev.teamoroll.android.domain.extension

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallPlannerTest {

    private val planner = InstallPlanner()

    private fun makePackage(
        name: String,
        versionCode: Long,
        repositoryId: String? = "repo-a",
        signingKeyHashes: Set<String> = setOf("key-a"),
    ) = ExtensionPackage(
        packageName = name,
        versionName = "1.0.$versionCode",
        versionCode = versionCode,
        libVersion = 1.6,
        sourceClassNames = listOf("com.example.Source"),
        repositoryId = repositoryId,
        signingKeyHashes = signingKeyHashes,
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
        assertTrue(planned.isEmpty())
    }

    @Test
    fun `package providing sources in two categories is installed once`() {
        val packages = listOf(makePackage("dev.example:dual", 1))
        val sources = listOf(source("teamoroll.dual", setOf(ContentCategory.MANGA, ContentCategory.MANHWA), "dev.example:dual"))
        val inProgress = mutableSetOf<String>()
        val mangaPlan = planner.planForCategory(ContentCategory.MANGA, packages, sources, emptySet(), inProgress)
        assertEquals(1, mangaPlan.size)
        val manhwaPlan = planner.planForCategory(ContentCategory.MANHWA, packages, sources, emptySet(), inProgress)
        assertTrue(manhwaPlan.isEmpty())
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

    @Test
    fun `preview counts unique packages not source entries`() {
        val packages = listOf(makePackage("dev.example:shared", 1), makePackage("dev.example:shared", 2))
        val sources = listOf(
            source("s1", setOf(ContentCategory.MANGA), "dev.example:shared"),
            source("s2", setOf(ContentCategory.MANGA), "dev.example:shared"),
            source("s3", setOf(ContentCategory.MANGA), "dev.example:shared"),
        )
        val preview = planner.previewForCategory(ContentCategory.MANGA, packages, sources, emptySet())
        assertEquals(1, preview.uniquePackageCount)
        assertEquals(1, preview.toInstallCount)
    }

    @Test
    fun `failed install is released and can be retried`() {
        val packages = listOf(makePackage("dev.example:manga", 1))
        val sources = listOf(source("s1", setOf(ContentCategory.MANGA), "dev.example:manga"))
        val inProgress = mutableSetOf<String>()
        val installed = mutableSetOf<String>()
        val first = planner.planForCategory(ContentCategory.MANGA, packages, sources, installed, inProgress)
        assertEquals(1, first.size)
        planner.finish("dev.example:manga", success = false, inProgress = inProgress, installed = installed)
        assertTrue(inProgress.isEmpty())
        assertTrue(installed.isEmpty())
        val retry = planner.planForCategory(ContentCategory.MANGA, packages, sources, installed, inProgress)
        assertEquals(1, retry.size)
        planner.finish("dev.example:manga", success = true, inProgress = inProgress, installed = installed)
        assertTrue(inProgress.isEmpty())
        assertTrue("dev.example:manga" in installed)
    }

    @Test
    fun `cancelled plan releases its packages`() {
        val packages = listOf(makePackage("dev.example:manga", 1))
        val sources = listOf(source("s1", setOf(ContentCategory.MANGA), "dev.example:manga"))
        val inProgress = mutableSetOf<String>()
        val planned = planner.planForCategory(ContentCategory.MANGA, packages, sources, emptySet(), inProgress)
        assertEquals(1, planned.size)
        planner.cancel(planned, inProgress)
        assertTrue(inProgress.isEmpty())
        val retry = planner.planForCategory(ContentCategory.MANGA, packages, sources, emptySet(), inProgress)
        assertEquals(1, retry.size)
    }

    @Test
    fun `conflicting package variants never enter a plan`() {
        val packages = listOf(
            makePackage("dev.example:dup", 1, repositoryId = "repo-a"),
            makePackage("dev.example:dup", 2, repositoryId = "repo-b"),
        )
        val sources = listOf(source("s1", setOf(ContentCategory.MANGA), "dev.example:dup"))
        val planned = planner.planForCategory(ContentCategory.MANGA, packages, sources, emptySet(), mutableSetOf())
        assertTrue(planned.isEmpty())
    }
}
