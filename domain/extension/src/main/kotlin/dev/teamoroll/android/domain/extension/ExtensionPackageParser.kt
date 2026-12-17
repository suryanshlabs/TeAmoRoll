package dev.teamoroll.android.domain.extension

/**
 * Parses an extension package from the application meta-data of a real
 * Mihon extension APK, following the upstream contract in
 * `ExtensionLoader` (mihonapp/mihon, `eu.kanade.tachiyomi.extension.util.ExtensionLoader`):
 *
 * - `tachiyomix.name` is the extension display name.
 * - `tachiyomix.extensionLib` is the extension lib version (default 1.4/1.6 support check).
 * - `tachiyomi.extension.class` is the `;`-separated list of source class names.
 *
 * A package is malformed (null is returned) when versionName is missing,
 * the source class list is empty, or the lib version is unsupported.
 */
object ExtensionPackageParser {

    const val META_NAME = "tachiyomix.name"
    const val META_EXTENSION_LIB = "tachiyomix.extensionLib"
    const val META_SOURCE_CLASS = "tachiyomi.extension.class"

    val SUPPORTED_LIB_VERSIONS = listOf(1.4, 1.6)

    fun parse(
        packageName: String,
        versionName: String?,
        versionCode: Long,
        metaData: Map<String, Any?>?,
    ): ExtensionPackage? {
        if (metaData == null) return null
        val safeVersionName = versionName?.takeIf { it.isNotBlank() } ?: return null
        val sourceClassesRaw = metaData[META_SOURCE_CLASS] as? String ?: return null
        val sourceClasses = sourceClassesRaw.split(";").map { it.trim() }.filter { it.isNotBlank() }
        if (sourceClasses.isEmpty()) return null
        val libVersion = when (val raw = metaData[META_EXTENSION_LIB]) {
            is Number -> raw.toDouble()
            else -> safeVersionName.substringBeforeLast('.').toDoubleOrNull()
        }
        if (libVersion == null || libVersion !in SUPPORTED_LIB_VERSIONS) return null
        return ExtensionPackage(
            packageName = packageName,
            versionName = safeVersionName,
            versionCode = versionCode,
            libVersion = libVersion,
            sourceClassNames = sourceClasses,
        )
    }
}
