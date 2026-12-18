package dev.teamoroll.android.domain.extension

/** Preview shown before "Install All" is confirmed. */
data class InstallPreview(
    val category: ContentCategory,
    /** Safe, deduplicated packages that provide at least one source of this category. */
    val uniquePackages: List<ExtensionPackage>,
    val installedPackageNames: Set<String>,
    val rejectedPackages: List<RejectedPackage>,
) {
    /** Packages that still need installation (one entry per unique package). */
    val toInstall: List<ExtensionPackage>
        get() = uniquePackages.filter { it.packageName !in installedPackageNames }

    val uniquePackageCount: Int get() = uniquePackages.size
    val toInstallCount: Int get() = toInstall.size
}

/**
 * Builds install plans. Rules:
 * - Duplicate packages are resolved with [PackageDeduplicator]. Conflicting or
 *   untrusted variants never enter a plan.
 * - An install plan for a category only contains packages that provide at
 *   least one source of that category.
 * - Installed packages are skipped.
 * - Packages already being installed (inProgress) are skipped, so
 *   concurrent plans never start the same package twice.
 * - A failed or cancelled install must call [release], [finish] or [cancel] so
 *   the package can be retried later.
 */
class InstallPlanner {

    /**
     * Preview for "Install All". It does not mark anything in progress.
     * [uniquePackageCount] is the number of unique packages after
     * deduplication, not the number of source entries.
     */
    fun previewForCategory(
        category: ContentCategory,
        packages: List<ExtensionPackage>,
        sourceEntries: List<SourceEntry>,
        installed: Set<String>,
        trustedSignerHashes: Set<String> = emptySet(),
    ): InstallPreview {
        val result = PackageDeduplicator.resolve(packages, trustedSignerHashes)
        val relevantIds = sourceEntries
            .filter { it.inCategory(category) }
            .map { it.extensionPackageId }
            .toSet()
        val unique = result.selected.filter { it.packageName in relevantIds }
        return InstallPreview(
            category = category,
            uniquePackages = unique,
            installedPackageNames = installed intersect unique.map { it.packageName }.toSet(),
            rejectedPackages = result.rejected,
        )
    }

    /**
     * Packages that would be installed for [category] but are not installed
     * yet. Packages are added to [inProgress] so concurrent plans for other
     * categories do not install the same package again.
     */
    @Synchronized
    fun planForCategory(
        category: ContentCategory,
        packages: List<ExtensionPackage>,
        sourceEntries: List<SourceEntry>,
        installed: Set<String>,
        inProgress: MutableSet<String>,
        trustedSignerHashes: Set<String> = emptySet(),
    ): List<ExtensionPackage> {
        val preview = previewForCategory(category, packages, sourceEntries, installed, trustedSignerHashes)
        val planned = preview.toInstall.filter { it.packageName !in inProgress }
        planned.forEach { inProgress.add(it.packageName) }
        return planned
    }

    /**
     * Installs the package of [source] if it is not installed yet.
     */
    @Synchronized
    fun planForSource(
        source: SourceEntry,
        packages: List<ExtensionPackage>,
        installed: Set<String>,
        inProgress: MutableSet<String>,
        trustedSignerHashes: Set<String> = emptySet(),
    ): List<ExtensionPackage> {
        val unique = PackageDeduplicator.unique(packages, trustedSignerHashes)
        val targetId = source.extensionPackageId
        val candidates = unique.filter { it.packageName == targetId }
        val planned = candidates.filter { it.packageName !in installed && it.packageName !in inProgress }
        planned.forEach { inProgress.add(it.packageName) }
        return planned
    }

    /**
     * Releases one package after success or failure. A successful install is
     * added to [installed] when that set is given; a failed install is not.
     */
    fun finish(
        packageName: String,
        success: Boolean,
        inProgress: MutableSet<String>,
        installed: MutableSet<String>? = null,
    ) {
        inProgress.remove(packageName)
        if (success) installed?.add(packageName)
    }

    /** Releases a failed package so a later plan can retry it. */
    fun release(packageName: String, inProgress: MutableSet<String>) {
        inProgress.remove(packageName)
    }

    /** Releases every planned package when a job is cancelled. */
    fun cancel(planned: Collection<ExtensionPackage>, inProgress: MutableSet<String>) {
        planned.forEach { inProgress.remove(it.packageName) }
    }

    /**
     * All categories of [source], used to check which categories the
     * source currently appears in.
     */
    fun categoriesOf(source: SourceEntry): Set<ContentCategory> = source.categories
}
