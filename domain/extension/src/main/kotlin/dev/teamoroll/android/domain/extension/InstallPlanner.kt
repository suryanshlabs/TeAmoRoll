package dev.teamoroll.android.domain.extension

/**
 * Builds install plans. Rules:
 * - Duplicate packages are removed by package name (highest version code wins).
 * - An install plan for a category only contains packages that provide at
 *   least one source of that category.
 * - Installed packages are skipped.
 * - Packages already being installed (inProgress) are skipped, so
 *   concurrent plans never start the same package twice.
 */
class InstallPlanner {

    /**
     * Packages that would be installed for [category] but are not installed
     * yet. Packages are added to [inProgress] so concurrent plans for other
     * categories do not install the same package again.
     */
    fun planForCategory(
        category: ContentCategory,
        packages: List<ExtensionPackage>,
        sourceEntries: List<SourceEntry>,
        installed: Set<String>,
        inProgress: MutableSet<String>,
    ): List<ExtensionPackage> {
        val unique = PackageDeduplicator.unique(packages)
        val relevantIds = sourceEntries.filter { it.inCategory(category) }
            .map { it.extensionPackageId }
            .toSet()
        val candidates = unique.filter { it.packageName in relevantIds }
        val planned = candidates.filter { it.packageName !in installed && it.packageName !in inProgress }
        planned.forEach { inProgress.add(it.packageName) }
        return planned
    }

    /**
     * Installs the package of [source] if it is not installed yet.
     */
    fun planForSource(
        source: SourceEntry,
        packages: List<ExtensionPackage>,
        installed: Set<String>,
        inProgress: MutableSet<String>,
    ): List<ExtensionPackage> {
        val unique = PackageDeduplicator.unique(packages)
        val targetId = source.extensionPackageId
        val candidates = unique.filter { it.packageName == targetId }
        val planned = candidates.filter { it.packageName !in installed && it.packageName !in inProgress }
        planned.forEach { inProgress.add(it.packageName) }
        return planned
    }

    /**
     * All categories of [source], used to check which categories the
     * source currently appears in.
     */
    fun categoriesOf(source: SourceEntry): Set<ContentCategory> = source.categories
}
