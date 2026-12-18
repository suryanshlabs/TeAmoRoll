package dev.teamoroll.android.data.extension

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.teamoroll.android.domain.extension.ExtensionCatalogRepository
import dev.teamoroll.android.domain.extension.ExtensionDataStore
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ExtensionDataModule {
    @Binds
    @Singleton
    abstract fun bindExtensionDataStore(impl: ExtensionDataStoreImpl): ExtensionDataStore

    @Binds
    @Singleton
    abstract fun bindExtensionCatalogRepository(impl: ExtensionCatalogRepositoryImpl): ExtensionCatalogRepository
}
