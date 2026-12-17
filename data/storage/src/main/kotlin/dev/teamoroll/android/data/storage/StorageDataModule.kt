package dev.teamoroll.android.data.storage

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.teamoroll.android.domain.storage.CacheRepository
import dev.teamoroll.android.domain.storage.SettingsRepository
import dev.teamoroll.android.domain.storage.StorageDirectoryRepository
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class StorageDataModule {
    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindStorageDirectoryRepository(impl: StorageDirectoryRepositoryImpl): StorageDirectoryRepository

    @Binds
    @Singleton
    abstract fun bindCacheRepository(impl: CacheRepositoryImpl): CacheRepository
}
