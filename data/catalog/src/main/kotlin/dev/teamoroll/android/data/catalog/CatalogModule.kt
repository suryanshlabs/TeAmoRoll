package dev.teamoroll.android.data.catalog

import com.google.gson.Gson
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.teamoroll.android.core.network.GitHubApi
import dev.teamoroll.android.core.network.KitsuApi
import dev.teamoroll.android.core.network.TenraiApi
import dev.teamoroll.android.domain.catalog.AnimeMetadataProviderRegistry
import dev.teamoroll.android.domain.catalog.CatalogRepository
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
        fun provideGitHubProvider(api: GitHubApi, gson: Gson): GitHubAnimeDatabaseProvider =
            GitHubAnimeDatabaseProvider(api = api, gson = gson)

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
