package dev.teamoroll.android.domain.extension

/**
 * Status of an extension package.
 */
enum class ExtensionStatus {
    AVAILABLE,
    INSTALLED,
    PENDING,
    NOT_LOADED,
    UNTRUSTED,
}

/**
 * Stable identity of an extension package. The package name alone is not
 * enough: two repositories can publish the same package name with a different
 * signing key, and those must never be merged.
 */
data class PackageIdentity(
    val packageName: String,
    val repositoryId: String?,
    val signingKeyHashes: Set<String>,
)

/**
 * An extension APK package, as reported by the Mihon extension loader
 * (application meta-data: package name, version, lib version and the
 * source classes it declares).
 *
 * [repositoryId], [signingKeyHashes] and [sha256] are optional provenance
 * fields. When present they take part in deduplication and trust checks.
 */
data class ExtensionPackage(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val libVersion: Double?,
    val sourceClassNames: List<String>,
    val status: ExtensionStatus = ExtensionStatus.AVAILABLE,
    val repositoryId: String? = null,
    val signingKeyHashes: Set<String> = emptySet(),
    val sha256: String? = null,
) {
    val identity: PackageIdentity
        get() = PackageIdentity(
            packageName = packageName,
            repositoryId = repositoryId?.trim()?.takeIf { it.isNotEmpty() },
            signingKeyHashes = signingKeyHashes.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet(),
        )
}
