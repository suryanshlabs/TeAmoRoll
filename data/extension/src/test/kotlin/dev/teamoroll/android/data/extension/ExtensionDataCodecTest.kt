package dev.teamoroll.android.data.extension

import dev.teamoroll.android.domain.extension.ContentCategory
import dev.teamoroll.android.domain.extension.ExtensionPackage
import dev.teamoroll.android.domain.extension.ExtensionRepository
import dev.teamoroll.android.domain.extension.ExtensionStatus
import dev.teamoroll.android.domain.extension.SourceEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtensionDataCodecTest {

    private val codec = ExtensionDataCodec()

    @Test
    fun `packages round trip with provenance and signing identity`() {
        val input = listOf(
            ExtensionPackage(
                packageName = "dev.example:ext",
                versionName = "1.2.3",
                versionCode = 7,
                libVersion = 1.6,
                sourceClassNames = listOf("com.example.Source"),
                status = ExtensionStatus.INSTALLED,
                repositoryId = "repo-a",
                signingKeyHashes = setOf("abc123"),
                sha256 = "deadbeef",
            ),
        )
        val decoded = codec.decodePackages(codec.encodePackages(input))
        assertEquals(input, decoded)
    }

    @Test
    fun `source entries round trip categories`() {
        val input = listOf(
            SourceEntry(
                id = "src",
                name = "Source",
                categories = setOf(ContentCategory.MANGA, ContentCategory.LIGHT_NOVEL),
                extensionPackageId = "dev.example:ext",
            ),
        )
        val decoded = codec.decodeSourceEntries(codec.encodeSourceEntries(input))
        assertEquals(input, decoded)
    }

    @Test
    fun `repositories round trip signing hashes`() {
        val input = listOf(
            ExtensionRepository(id = "repo", url = "https://example.org/index.json", signingKeyHashes = setOf("abc")),
        )
        assertEquals(input, codec.decodeRepositories(codec.encodeRepositories(input)))
    }

    @Test
    fun `missing fields and unknown enum values do not crash`() {
        val json = """
            [
              {"packageName":"dev.a:one","versionName":"1.0.0","versionCode":2,"sourceClassNames":["A"],"categories":["UNKNOWN"]},
              {"packageName":"dev.a:two","versionName":"1.0.0","sourceClassNames":["A"]},
              {"packageName":" dev.a:three ","versionName":"1.0.0","versionCode":3,"sourceClassNames":["A"],"status":"WEIRD"},
              null
            ]
        """.trimIndent()
        val packages = codec.decodePackages(json)
        assertEquals(2, packages.size)
        assertEquals(ExtensionStatus.AVAILABLE, packages[0].status)
        assertEquals(ExtensionStatus.AVAILABLE, packages[1].status)
        assertEquals("dev.a:three", packages[1].packageName)

        val entriesJson = """
            [
              {"id":"s1","name":"S1","extensionPackageId":"p","categories":["MANGA","BOGUS"]},
              {"id":"s2","name":"S2"},
              {"id":"s3","name":"S3","extensionPackageId":"p"}
            ]
        """.trimIndent()
        val entries = codec.decodeSourceEntries(entriesJson)
        assertEquals(2, entries.size)
        assertEquals(setOf(ContentCategory.MANGA), entries[0].categories)
        assertTrue(entries[1].categories.isEmpty())
    }

    @Test
    fun `malformed top level value raises corruption error`() {
        assertThrows(ExtensionDataCorruptionException::class.java) {
            codec.decodePackages("{not json")
        }
        assertThrows(ExtensionDataCorruptionException::class.java) {
            codec.decodeRepositories("{\"not\":\"an array\"}")
        }
    }

    @Test
    fun `blank stored value is an empty list`() {
        assertTrue(codec.decodePackages(null).isEmpty())
        assertTrue(codec.decodePackages("").isEmpty())
        assertTrue(codec.decodeSourceEntries("   ").isEmpty())
    }
}
