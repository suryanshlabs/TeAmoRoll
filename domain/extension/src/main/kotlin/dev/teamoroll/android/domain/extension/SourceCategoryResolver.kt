package dev.teamoroll.android.domain.extension

/**
 * Maps a source id to the content categories the source belongs to.
 * Ids that are not listed here are not shown in any category view.
 */
object SourceCategoryResolver {

    private val KNOWN: Map<String, Set<ContentCategory>> = mapOf(
        "teamoroll.test" to setOf(ContentCategory.MANGA),
    )

    fun categoriesOf(sourceId: String): Set<ContentCategory> =
        KNOWN[sourceId] ?: emptySet()
}
