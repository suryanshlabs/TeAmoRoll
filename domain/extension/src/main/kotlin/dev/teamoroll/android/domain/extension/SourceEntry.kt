package dev.teamoroll.android.domain.extension

/**
 * A source instance exposed by a loaded extension package.
 *
 * [categories] is the set of content categories the source appears in.
 * One source can appear in several category views.
 */
data class SourceEntry(
    val id: String,
    val name: String,
    val categories: Set<ContentCategory>,
    val extensionPackageId: String,
    val lang: String = "",
    val versionId: Int = 0,
    val baseUrl: String = "",
    val extensionVersion: String = "",
)

/** True when the source appears in the given category. */
fun SourceEntry.inCategory(category: ContentCategory): Boolean = category in categories
