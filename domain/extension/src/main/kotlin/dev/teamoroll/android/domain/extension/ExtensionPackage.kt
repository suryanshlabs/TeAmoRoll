package dev.teamoroll.android.domain.extension

/**
 * Status of an extension package.
 */
enum class ExtensionStatus {
    AVAILABLE,
    INSTALLED,
    PENDING,
    NOT_LOADED,
}

/**
 * An extension APK package, as reported by the Mihon extension loader
 * (application meta-data: package name, version, lib version and the
 * source classes it declares).
 */
data class ExtensionPackage(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val libVersion: Double?,
    val sourceClassNames: List<String>,
    val status: ExtensionStatus = ExtensionStatus.AVAILABLE,
)
