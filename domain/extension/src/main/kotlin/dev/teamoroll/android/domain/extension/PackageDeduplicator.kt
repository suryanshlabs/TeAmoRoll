package dev.teamoroll.android.domain.extension

/**
 * Removes duplicate extension packages, keeping the highest version code.
 * One package (by package name) is kept only once.
 */
object PackageDeduplicator {

    fun unique(packages: List<ExtensionPackage>): List<ExtensionPackage> {
        val byName = LinkedHashMap<String, ExtensionPackage>()
        for (pkg in packages.sortedByDescending { it.versionCode }) {
            byName.putIfAbsent(pkg.packageName, pkg)
        }
        return byName.values.toList()
    }
}
