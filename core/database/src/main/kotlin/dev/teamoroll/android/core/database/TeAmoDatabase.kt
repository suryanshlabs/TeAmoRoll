package dev.teamoroll.android.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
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
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class TeAmoDatabase : RoomDatabase() {
    abstract fun animeDao(): AnimeDao
    abstract fun libraryDao(): LibraryDao
    abstract fun downloadDao(): DownloadDao
    abstract fun preferenceDao(): PreferenceDao

    companion object {
        const val NAME = "teamoroll.db"

        /**
         * Register every schema migration here. Version 1 is the first release.
         * Never enable destructive migration in release builds; add a Migration
         * object and a migration test for each schema change.
         */
        val ALL_MIGRATIONS: Array<Migration> = emptyArray()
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
}
