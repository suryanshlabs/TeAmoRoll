package dev.teamoroll.android.domain.storage

/** Cache buckets that can be measured and cleared from Settings > Storage. */
enum class CacheCategory(val label: String, val description: String, val keptNote: String) {
    IMAGE(
        label = "Image cache",
        description = "Cached posters and banners loaded from metadata sources.",
        keptNote = "Downloads, library data and metadata are not touched.",
    ),
    TEMPORARY(
        label = "Temporary files",
        description = "Temporary app cache files. In-progress export scratch files are kept.",
        keptNote = "Active download scratch files and completed downloads are kept.",
    ),
    METADATA(
        label = "Metadata cache",
        description = "Cached anime details that are not in your library, history or downloads.",
        keptNote = "Library entries, watch progress, history and downloaded files are kept.",
    ),
}

data class CacheCategoryUsage(
    val category: CacheCategory,
    val bytes: Long,
)

data class CacheClearResult(
    val category: CacheCategory,
    val freedBytes: Long,
    val message: String,
)

interface CacheRepository {
    /** Measures every cache category. Returns a failure when storage cannot be read. */
    suspend fun usage(): Result<List<CacheCategoryUsage>>

    /** Clears one category. Downloads, library rows and progress are preserved. */
    suspend fun clear(category: CacheCategory): Result<CacheClearResult>
}

/** Pure cache rules shared by the implementation, UI and unit tests. */
object CacheRules {
    /** Partial export files live here; clearing temporary cache must not delete them. */
    const val EXPORT_TEMP_DIR = "export_tmp"

    /** Coil disk cache directory. Cleared by IMAGE, not by TEMPORARY. */
    const val IMAGE_CACHE_DIR = "image_cache"

    fun isTemporaryCacheEntry(name: String): Boolean =
        name != EXPORT_TEMP_DIR && name != IMAGE_CACHE_DIR

    /** Ensures every category appears once, in a stable order, with non-negative bytes. */
    fun normalizeUsage(usages: List<CacheCategoryUsage>): List<CacheCategoryUsage> =
        CacheCategory.entries.map { category ->
            val bytes = usages.firstOrNull { it.category == category }?.bytes ?: 0L
            CacheCategoryUsage(category, bytes.coerceAtLeast(0L))
        }

    fun totalBytes(usages: List<CacheCategoryUsage>): Long =
        usages.sumOf { it.bytes.coerceAtLeast(0L) }

    /** Destructive actions always need an explicit confirmation dialog. */
    fun requiresConfirmation(category: CacheCategory): Boolean = category in CacheCategory.entries

    fun confirmTitle(category: CacheCategory): String = "Clear ${category.label.lowercase()}?"

    fun confirmMessage(category: CacheCategory): String =
        "${category.description} ${category.keptNote}"

    /** Clamps a freed-byte measurement so the UI never shows a negative value. */
    fun freedBytes(before: Long, after: Long): Long = (before - after).coerceAtLeast(0L)
}
