package dev.teamoroll.android.domain.extension

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ExtensionPackageParserTest {

    private fun meta(vararg pairs: Pair<String, Any?>) = pairs.toMap()

    @Test
    fun `parses a valid extension package`() {
        val result = ExtensionPackageParser.parse(
            packageName = "dev.example:ext",
            versionName = "1.2.3",
            versionCode = 7,
            metaData = meta(
                "tachiyomix.name" to "Example",
                "tachiyomix.extensionLib" to 1.6,
                "tachiyomi.extension.class" to "com.example.Source",
            ),
        )
        assertNotNull(result)
        assertEquals("dev.example:ext", result!!.packageName)
        assertEquals(listOf("com.example.Source"), result.sourceClassNames)
        assertEquals(1.6, result.libVersion)
    }

    @Test
    fun `rejects missing version name`() {
        val result = ExtensionPackageParser.parse(
            packageName = "dev.example:ext",
            versionName = null,
            versionCode = 7,
            metaData = meta("tachiyomi.extension.class" to "com.example.Source"),
        )
        assertNull(result)
    }

    @Test
    fun `rejects empty source class list`() {
        val result = ExtensionPackageParser.parse(
            packageName = "dev.example:ext",
            versionName = "1.0.0",
            versionCode = 7,
            metaData = meta("tachiyomi.extension.class" to "  "),
        )
        assertNull(result)
    }

    @Test
    fun `rejects unsupported lib version`() {
        val result = ExtensionPackageParser.parse(
            packageName = "dev.example:ext",
            versionName = "1.0.0",
            versionCode = 7,
            metaData = meta("tachiyomi.extension.class" to "com.example.Source"),
        )
        assertNull(result)
    }

    @Test
    fun `parses metadata extracted from the built upstream-compatible test extension`() {
        val result = ExtensionPackageParser.parse(
            packageName = "dev.teamoroll.testextension",
            versionName = "1.6.0",
            versionCode = 1,
            metaData = meta(
                "tachiyomix.name" to "TeAmoRoll Test Extension",
                "tachiyomix.extensionLib" to 1.6f,
                "tachiyomi.extension.class" to "dev.teamoroll.testextension.TestSource",
            ),
        )
        assertNotNull(result)
        assertEquals("dev.teamoroll.testextension", result!!.packageName)
        assertEquals(listOf("dev.teamoroll.testextension.TestSource"), result.sourceClassNames)
        assertEquals(1.6, result.libVersion)
    }

    @Test
    fun `parses lib version from version name when meta data missing`() {
        val result = ExtensionPackageParser.parse(
            packageName = "dev.example:ext",
            versionName = "1.6.0",
            versionCode = 7,
            metaData = meta("tachiyomi.extension.class" to "com.example.Source"),
        )
        assertNotNull(result)
        assertEquals(1.6, result!!.libVersion)
    }
}
