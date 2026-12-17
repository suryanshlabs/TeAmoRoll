package dev.teamoroll.android.data.storage

import android.content.Context
import coil.Coil
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.teamoroll.android.core.common.IoDispatcher
import dev.teamoroll.android.core.database.AnimeDao
import dev.teamoroll.android.core.database.TeAmoDatabase
import dev.teamoroll.android.core.diagnostics.DiagnosticCategory
import dev.teamoroll.android.core.diagnostics.Diagnostics
import dev.teamoroll.android.domain.storage.CacheCategory
import dev.teamoroll.android.domain.storage.CacheCategoryUsage
import dev.teamoroll.android.domain.storage.CacheClearResult
import dev.teamoroll.android.domain.storage.CacheRepository
import dev.teamoroll.android.domain.storage.CacheRules
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Measures and clears the three Settings > Storage cache buckets.
 *
 * Downloads are never touched: exported files live in the user's SAF folder
 * (outside app cache) and managed offline downloads live in Media3 storage.
 * Library rows, watch progress and history are kept when metadata is cleared.
 */
@Singleton
class CacheRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val animeDao: AnimeDao,
    private val database: TeAmoDatabase,
    @IoDispatcher private val io: CoroutineDispatcher,
) : CacheRepository {

    override suspend fun usage(): Result<List<CacheCategoryUsage>> = withContext(io) {
        runCatching {
            CacheRules.normalizeUsage(
                CacheCategory.entries.map { category ->
                    CacheCategoryUsage(category, bytesFor(category))
                },
            )
        }.onFailure { error ->
            Diagnostics.error(
                category = DiagnosticCategory.STORAGE,
                component = "CacheRepositoryImpl",
                code = "CACHE_USAGE_FAILED",
                message = "Could not measure cache usage.",
                throwable = error,
            )
        }
    }

    override suspend fun clear(category: CacheCategory): Result<CacheClearResult> = withContext(io) {
        runCatching {
            val before = bytesFor(category)
            when (category) {
                CacheCategory.IMAGE -> {
                    runCatching {
                        val loader = Coil.imageLoader(context)
                        loader.memoryCache?.clear()
                        loader.diskCache?.clear()
                    }
                    File(context.cacheDir, CacheRules.IMAGE_CACHE_DIR).deleteRecursively()
                }

                CacheCategory.TEMPORARY -> {
                    context.cacheDir.listFiles().orEmpty()
                        .filter { CacheRules.isTemporaryCacheEntry(it.name) }
                        .forEach { entry -> entry.deleteRecursively() }
                }

                CacheCategory.METADATA -> {
                    animeDao.deleteUnreferencedAnime()
                    runCatching { database.openHelper.writableDatabase.execSQL("VACUUM") }
                }
            }
            val after = bytesFor(category)
            CacheClearResult(
                category = category,
                freedBytes = CacheRules.freedBytes(before, after),
                message = "${category.label} cleared. ${category.keptNote}",
            )
        }.onFailure { error ->
            Diagnostics.error(
                category = DiagnosticCategory.STORAGE,
                component = "CacheRepositoryImpl",
                code = "CACHE_CLEAR_FAILED",
                message = "Could not clear ${category.label.lowercase()} cache.",
                throwable = error,
            )
        }
    }

    private fun bytesFor(category: CacheCategory): Long = when (category) {
        CacheCategory.IMAGE -> sizeOf(File(context.cacheDir, CacheRules.IMAGE_CACHE_DIR))
        CacheCategory.TEMPORARY -> context.cacheDir.listFiles().orEmpty()
            .filter { CacheRules.isTemporaryCacheEntry(it.name) }
            .sumOf { sizeOf(it) }
        CacheCategory.METADATA -> databaseBytes()
    }

    private fun databaseBytes(): Long {
        val parent = context.getDatabasePath(TeAmoDatabase.NAME).parentFile ?: return 0L
        val prefix = TeAmoDatabase.NAME
        return parent.listFiles().orEmpty()
            .filter { it.name == prefix || it.name.startsWith("$prefix-") }
            .sumOf { it.length() }
    }

    private fun sizeOf(file: File): Long =
        if (!file.exists()) 0L else if (file.isDirectory) file.listFiles().orEmpty().sumOf { sizeOf(it) } else file.length()
}
