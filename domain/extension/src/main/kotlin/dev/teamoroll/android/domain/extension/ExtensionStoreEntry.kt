package dev.teamoroll.android.domain.extension

/**
 * One extension entry in the store seeded from `repo.json`.
 *
 * [apkUrl] points at the extension APK. [category] comes from repo metadata so
 * the app never hardcodes which store entry belongs to which section.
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
    val repositoryId: String = "",
)
