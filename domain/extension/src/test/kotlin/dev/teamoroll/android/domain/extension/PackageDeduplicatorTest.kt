package dev.teamoroll.android.domain.extension

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PackageDeduplicatorTest {

    private fun makePackage(
        name: String,
        versionCode: Long,
        repositoryId: String? = "repo-a",
        signingKeyHashes: Set<String> = setOf("abc123"),
        sha256: String? = "hash-$versionCode",
    ) = ExtensionPackage(
        packageName = name,
        versionName = "1.0.$versionCode",
        versionCode = versionCode,
        libVersion = 1.6,
        sourceClassNames = listOf("com.example.Source"),
        repositoryId = repositoryId,
        signingKeyHashes = signingKeyHashes,
        sha256 = sha256,
    )

    @Test
    fun `duplicate package names are reduced to one`() {
        val packages = listOf(
            makePackage("dev.example:ext", 1),
            makePackage("dev.example:ext", 2),
            makePackage("dev.other:ext", 5),
        )
        val result = PackageDeduplicator.unique(packages)
        assertEquals(setOf("dev.example:ext", "dev.other:ext"), result.map { it.packageName }.toSet())
    }

    @Test
    fun `highest version code wins within one identity`() {
        val packages = listOf(makePackage("dev.example:ext", 1), makePackage("dev.example:ext", 9))
        val result = PackageDeduplicator.resolve(packages)
        assertEquals(1, result.selected.size)
        assertEquals(9, result.selected.first().versionCode)
        assertTrue(result.rejected.isEmpty())
    }

    @Test
    fun `same package name from two repositories is rejected`() {
        val packages = listOf(
            makePackage("dev.example:ext", 1, repositoryId = "repo-a"),
            makePackage("dev.example:ext", 2, repositoryId = "repo-b"),
        )
        val result = PackageDeduplicator.resolve(packages)
        assertTrue(result.selected.isEmpty())
        assertEquals(2, result.rejected.size)
        assertTrue(result.rejected.all { it.reason == PackageRejectionReason.CONFLICTING_IDENTITY })
    }

    @Test
    fun `same package name with different signing certificates is rejected`() {
        val packages = listOf(
            makePackage("dev.example:ext", 1, signingKeyHashes = setOf("key-a")),
            makePackage("dev.example:ext", 2, signingKeyHashes = setOf("key-b")),
        )
        val result = PackageDeduplicator.resolve(packages)
        assertTrue(result.selected.isEmpty())
        assertTrue(result.rejected.all { it.reason == PackageRejectionReason.CONFLICTING_IDENTITY })
    }

    @Test
    fun `untrusted signer is rejected when trusted hashes are given`() {
        val packages = listOf(
            makePackage("dev.example:good", 1, signingKeyHashes = setOf("trusted-key")),
            makePackage("dev.example:bad", 1, signingKeyHashes = setOf("other-key")),
            makePackage("dev.example:unsigned", 1, signingKeyHashes = emptySet()),
        )
        val result = PackageDeduplicator.resolve(packages, trustedSignerHashes = setOf("trusted-key"))
        assertEquals(listOf("dev.example:good"), result.selected.map { it.packageName })
        assertEquals(2, result.rejected.count { it.reason == PackageRejectionReason.UNTRUSTED_SIGNER })
    }

    @Test
    fun `same version with different checksums is rejected`() {
        val packages = listOf(
            makePackage("dev.example:ext", 3, sha256 = "aaa"),
            makePackage("dev.example:ext", 3, sha256 = "bbb"),
        )
        val result = PackageDeduplicator.resolve(packages)
        assertTrue(result.selected.isEmpty())
        assertTrue(result.rejected.all { it.reason == PackageRejectionReason.INTEGRITY_CONFLICT })
    }

    @Test
    fun `invalid package is rejected`() {
        val result = PackageDeduplicator.resolve(listOf(makePackage(" ", 1)))
        assertTrue(result.selected.isEmpty())
        assertEquals(PackageRejectionReason.INVALID_PACKAGE, result.rejected.single().reason)
    }
}
