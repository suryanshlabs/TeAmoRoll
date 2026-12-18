package dev.teamoroll.android.domain.extension

/**
 * Resolves content categories from genuine declared capabilities only.
 *
 * Rules:
 * - Categories declared by the loaded extension/source win.
 * - Otherwise a verified, explicitly configured override for the exact source
 *   id is used.
 * - Unknown or ambiguous sources stay unclassified (empty set). The resolver
 *   never guesses a category from a source name, class name or title.
 */
object SourceCategoryResolver {

    fun categoriesOf(
        sourceId: String,
        declaredCategories: Set<ContentCategory> = emptySet(),
        verifiedOverrides: Map<String, Set<ContentCategory>> = emptyMap(),
    ): Set<ContentCategory> {
        val id = sourceId.trim()
        if (id.isEmpty()) return emptySet()
        if (declaredCategories.isNotEmpty()) return declaredCategories.toSet()
        return verifiedOverrides[id]?.toSet() ?: emptySet()
    }

    fun categoriesOf(sourceId: String): Set<ContentCategory> = categoriesOf(sourceId, emptySet(), emptyMap())

    /** True when the source has no reliable category and must not be listed. */
    fun isUnclassified(sourceId: String, declaredCategories: Set<ContentCategory> = emptySet()): Boolean =
        categoriesOf(sourceId, declaredCategories).isEmpty()
}
