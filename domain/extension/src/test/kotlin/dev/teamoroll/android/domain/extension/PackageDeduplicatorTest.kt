package dev.teamoroll.android.domain.extension

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PackageDeduplicatorTest {

    private fun makePackage(name: String, versionCode: Long) = ExtensionPackage(
        packageName = name,
        versionName = "1.0.$versionCode",
        versionCode = versionCode,
        libVersion = 1.6,
        sourceClassNames = listOf("com.example.Source"),
    )

    @Test
    fun `duplicate package names are reduced to one`() {
        val packages = listOf(makePackage("dev.example:ext", 1), makePackage("dev.example:ext", 2), makePackage("dev.other:ext", 5))
        val result = PackageDeduplicator.unique(packages)
        assertEquals(setOf("dev.example:ext", "dev.other:ext"), result.map { it.packageName }.toSet())
    }

    @Test
    fun `highest version code wins`() {
        val packages = listOf(makePackage("dev.example:ext", 1), makePackage("dev.example:ext", 9))
        val result = PackageDeduplicator.unique(packages)
        assertTrue(result.size == 1)
        assertEquals(9, result.first().versionCode)
    }
}
