package dev.teamoroll.android.domain.extension

/**
 * One extension entry in the store seeded from `repo.json`.
 *
 * [apkUrl] points at the extension APK. [category] comes from repo metadata so
 * the app never hardcodes which store entry belongs to which section.
 * [sha256] and [sizeBytes] are enforced on every store install.
 */
data class ExtensionStoreEntry(
    val pkg: String,
    val name: String,
    val apkUrl: String,
    val version: String,
    val versionCode: Long = 0L,
    val category: String = "all",
    val badgeLabel: String = "",
    val indexV2: String = "",
    val sha256: String = "",
    val sizeBytes: Long = 0L,
    val repositoryId: String = "",
)

/** Live state of one extension download/install. */
data class ExtensionInstallProgress(
    val packageName: String = "",
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val phase: String = "",
)
