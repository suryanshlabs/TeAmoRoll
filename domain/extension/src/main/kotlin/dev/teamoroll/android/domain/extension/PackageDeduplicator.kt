package dev.teamoroll.android.domain.extension

/** Why a package variant was rejected instead of silently merged. */
enum class PackageRejectionReason {
    INVALID_PACKAGE,
    UNTRUSTED_SIGNER,
    CONFLICTING_IDENTITY,
    INTEGRITY_CONFLICT,
}

data class RejectedPackage(
    val packageInfo: ExtensionPackage,
    val reason: PackageRejectionReason,
    val detail: String,
)

data class DeduplicationResult(
    val selected: List<ExtensionPackage>,
    val rejected: List<RejectedPackage>,
)

/**
 * Resolves duplicate extension package variants safely.
 *
 * Rules:
 * - A package needs a non-blank package name and a non-negative version code.
 * - When [trustedSignerHashes] is not empty, a variant is accepted only when it
 *   declares at least one signing hash and every hash is trusted.
 * - Variants with the same package name but a different repository id or a
 *   different signing certificate set are conflicting identity variants. All of
 *   them are rejected instead of guessing which one is correct.
 * - Within one identity, the highest version code wins. If two variants of that
 *   version declare different SHA-256 values, all of them are rejected.
 * - [unique] returns only accepted packages; use [resolve] to inspect rejected
 *   variants and show a clear error in the UI.
 */
object PackageDeduplicator {

    fun resolve(
        packages: List<ExtensionPackage>,
        trustedSignerHashes: Set<String> = emptySet(),
    ): DeduplicationResult {
        val trusted = trustedSignerHashes.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        val rejected = mutableListOf<RejectedPackage>()
        val valid = mutableListOf<ExtensionPackage>()

        for (pkg in packages) {
            if (pkg.packageName.isBlank() || pkg.versionCode < 0) {
                rejected += RejectedPackage(pkg, PackageRejectionReason.INVALID_PACKAGE, "Package name or version code is invalid.")
                continue
            }
            if (trusted.isNotEmpty()) {
                val hashes = pkg.identity.signingKeyHashes
                if (hashes.isEmpty() || !hashes.all { it in trusted }) {
                    rejected += RejectedPackage(pkg, PackageRejectionReason.UNTRUSTED_SIGNER, "Signing certificate is not trusted.")
                    continue
                }
            }
            valid += pkg
        }

        val selected = mutableListOf<ExtensionPackage>()
        for ((packageName, variants) in valid.groupBy { it.packageName }) {
            val identities = variants.groupBy { it.identity }
            if (identities.size > 1) {
                variants.forEach { variant ->
                    rejected += RejectedPackage(
                        variant,
                        PackageRejectionReason.CONFLICTING_IDENTITY,
                        "Package $packageName appears with different repository or signing identities.",
                    )
                }
                continue
            }
            val byVersion = variants.sortedByDescending { it.versionCode }
            val topVersion = byVersion.first().versionCode
            val topVariants = byVersion.filter { it.versionCode == topVersion }
            val integrityHashes = topVariants
                .mapNotNull { it.sha256?.trim()?.lowercase()?.takeIf(String::isNotEmpty) }
                .distinct()
            if (integrityHashes.size > 1) {
                topVariants.forEach { variant ->
                    rejected += RejectedPackage(
                        variant,
                        PackageRejectionReason.INTEGRITY_CONFLICT,
                        "Package $packageName has different checksums for version $topVersion.",
                    )
                }
                continue
            }
            selected += topVariants.firstOrNull { !it.sha256.isNullOrBlank() } ?: topVariants.first()
        }

        return DeduplicationResult(selected = selected, rejected = rejected)
    }

    /** Accepted packages only, one per safe package identity. */
    fun unique(
        packages: List<ExtensionPackage>,
        trustedSignerHashes: Set<String> = emptySet(),
    ): List<ExtensionPackage> = resolve(packages, trustedSignerHashes).selected
}
