package dev.teamoroll.android.data.catalog

import com.google.gson.Gson
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.teamoroll.android.core.common.IoDispatcher
import dev.teamoroll.android.core.database.GitHubAnimeDao
import dev.teamoroll.android.core.database.TeAmoDatabase
import dev.teamoroll.android.core.network.GitHubApi
import dev.teamoroll.android.core.network.KitsuApi
import dev.teamoroll.android.core.network.TenraiApi
import dev.teamoroll.android.domain.catalog.AnimeMetadataProviderRegistry
import dev.teamoroll.android.domain.catalog.CatalogRepository
import kotlinx.coroutines.CoroutineDispatcher
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class CatalogModule {
    @Binds
    @Singleton
    abstract fun bindCatalogRepository(impl: CatalogRepositoryImpl): CatalogRepository

    companion object {
        @Provides
        @Singleton
        fun provideGson(): Gson = Gson()

        @Provides
        @Singleton
        fun provideTenraiProvider(api: TenraiApi, gson: Gson): TenraiProvider =
            TenraiProvider(api = api, gson = gson)

        @Provides
        @Singleton
        fun provideKitsuProvider(api: KitsuApi, gson: Gson): KitsuProvider =
            KitsuProvider(api = api, gson = gson)

        @Provides
        @Singleton
        fun provideGitHubAnimeIndex(
            database: TeAmoDatabase,
            dao: GitHubAnimeDao,
        ): GitHubAnimeIndex = RoomGitHubAnimeIndex(database = database, dao = dao)

        @Provides
        @Singleton
        fun provideGitHubProvider(
            api: GitHubApi,
            index: GitHubAnimeIndex,
            @IoDispatcher io: CoroutineDispatcher,
        ): GitHubAnimeDatabaseProvider =
            GitHubAnimeDatabaseProvider(api = api, index = index, io = io)

        /**
         * Metadata registry only. Competing tracker apps are intentionally absent
         * because their terms prohibit them. Jikan is not registered because the
         * public API was discontinued. The GitHub database provider is experimental
         * and off by default (defaultEnabled = false).
         */
        @Provides
        @Singleton
        fun provideMetadataProviderRegistry(
            tenrai: TenraiProvider,
            kitsu: KitsuProvider,
            github: GitHubAnimeDatabaseProvider,
        ): AnimeMetadataProviderRegistry = AnimeMetadataProviderRegistry(listOf(tenrai, kitsu, github))
    }
}
