package dev.teamoroll.android.data.playback

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.teamoroll.android.domain.playback.PlaybackProvider
import dev.teamoroll.android.domain.playback.AuthorizedPlaybackProviderRegistry
import dev.teamoroll.android.domain.playback.PlaybackSessionManager
import dev.teamoroll.android.domain.playback.PlaybackSourceRepository
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class PlaybackModule {
    @Binds
    @Singleton
    abstract fun bindPlaybackSourceRepository(impl: PlaybackSourceRepositoryImpl): PlaybackSourceRepository

    companion object {
        /**
         * Register authorised in-app streaming adapters here (setOf(...)).
         * The set is intentionally empty: TeAmoRoll does not include any
         * licensed streaming integration yet, and unofficial scraping is not
         * permitted. Official external links from metadata are opened outside
         * the app instead.
         */
        @Provides
        @Singleton
        fun provideAuthorizedPlaybackProviderRegistry(): AuthorizedPlaybackProviderRegistry =
            AuthorizedPlaybackProviderRegistry(emptySet<PlaybackProvider>())

        @Provides
        @Singleton
        fun providePlaybackSessionManager(
            sourceRepository: PlaybackSourceRepository,
            registry: AuthorizedPlaybackProviderRegistry,
        ): PlaybackSessionManager = PlaybackSessionManager(sourceRepository, registry)
    }
}
