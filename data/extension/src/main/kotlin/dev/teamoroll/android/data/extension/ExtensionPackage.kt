package dev.teamoroll.android.data.extension

/** Mihon-compatible extension package data class. Persisted in DataStore. */
data class ExtensionPackage(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val libVersion: Double,
    val sourceClassNames: List<String>,
    val status: ExtensionStatus,
    val repositoryId: String?,
    val signingKeyHashes: Set<String>,
    val sha256: String?
)
