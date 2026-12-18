package dev.teamoroll.android.data.extension

/** Source entry metadata following Mihon conventions. Stored in DataStore alongside installed packages. */
data class SourceEntry(
    val id: String,
    val name: String,
    val extensionPackageId: String,
    val category: String,
    val badgeLabel: String?,
    val signingKey: String?,
    val isLegacy: Boolean
)
