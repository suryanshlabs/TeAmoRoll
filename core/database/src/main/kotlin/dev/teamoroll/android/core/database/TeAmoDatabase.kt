package dev.teamoroll.android.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Database(
    entities = [
        AnimeEntity::class,
        AnimeAliasEntity::class,
        ProviderMappingEntity::class,
        AnimeRelationEntity::class,
        EpisodeEntity::class,
        PlaybackSourceEntity::class,
        WatchlistEntity::class,
        WatchProgressEntity::class,
        PlaybackHistoryEntity::class,
        DownloadEntity::class,
        UserPreferenceEntity::class,
        GitHubAnimeEntryEntity::class,
        GitHubAnimeMetaEntity::class,
        BrowserBookmarkEntity::class,
        BrowserHistoryEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class TeAmoDatabase : RoomDatabase() {
    abstract fun animeDao(): AnimeDao
    abstract fun libraryDao(): LibraryDao
    abstract fun downloadDao(): DownloadDao
    abstract fun preferenceDao(): PreferenceDao
    abstract fun githubAnimeDao(): GitHubAnimeDao
    abstract fun browserDao(): BrowserDao

    companion object {
        const val NAME = "teamoroll.db"

        /**
         * Version 2 adds the optional disk-backed GitHub anime index. The
         * migration only creates new tables, so existing library, progress,
         * download and preference rows are untouched.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `github_anime_entries` (" +
                        "`generation` INTEGER NOT NULL, `id` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                        "`titleLower` TEXT NOT NULL, `synonyms` TEXT NOT NULL, `searchText` TEXT NOT NULL, " +
                        "`type` TEXT, `episodes` INTEGER, `status` TEXT, `season` TEXT, `year` INTEGER, " +
                        "`pictureUrl` TEXT, `durationSeconds` INTEGER, `score` REAL, `tags` TEXT NOT NULL, " +
                        "`tagsSearch` TEXT NOT NULL, `studios` TEXT NOT NULL, PRIMARY KEY(`generation`, `id`))",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_github_anime_entries_generation_score` " +
                        "ON `github_anime_entries` (`generation`, `score`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_github_anime_entries_generation_year` " +
                        "ON `github_anime_entries` (`generation`, `year`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_github_anime_entries_generation_title_lower` " +
                        "ON `github_anime_entries` (`generation`, `titleLower`)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `github_anime_meta` (" +
                        "`key` TEXT NOT NULL, `releaseTag` TEXT, `publishedAt` TEXT, `etag` TEXT, " +
                        "`lastCheckedAt` INTEGER NOT NULL, `activeGeneration` INTEGER NOT NULL, " +
                        "`entryCount` INTEGER NOT NULL, `genres` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "`apiRemaining` INTEGER, `apiResetEpochSeconds` INTEGER, " +
                        "`apiBlockedUntilMs` INTEGER NOT NULL, `lastError` TEXT, PRIMARY KEY(`key`))",
                )
            }
        }

        /** Version 3 adds browser bookmarks and history. Only new tables are created. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `browser_bookmarks` (" +
                        "`url` TEXT NOT NULL, `title` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`url`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `browser_history` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `url` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, `visitedAt` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_browser_history_visitedAt` " +
                        "ON `browser_history` (`visitedAt`)",
                )
            }
        }

        /**
         * Register every schema migration here. Never enable destructive
         * migration in release builds; add a Migration object for each change.
         */
        val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3)
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): TeAmoDatabase =
        Room.databaseBuilder(context, TeAmoDatabase::class.java, TeAmoDatabase.NAME)
            .addMigrations(*TeAmoDatabase.ALL_MIGRATIONS)
            .build()

    @Provides
    fun provideAnimeDao(database: TeAmoDatabase): AnimeDao = database.animeDao()

    @Provides
    fun provideLibraryDao(database: TeAmoDatabase): LibraryDao = database.libraryDao()

    @Provides
    fun provideDownloadDao(database: TeAmoDatabase): DownloadDao = database.downloadDao()

    @Provides
    fun providePreferenceDao(database: TeAmoDatabase): PreferenceDao = database.preferenceDao()

    @Provides
    fun provideGitHubAnimeDao(database: TeAmoDatabase): GitHubAnimeDao = database.githubAnimeDao()

    @Provides
    fun provideBrowserDao(database: TeAmoDatabase): BrowserDao = database.browserDao()
}
