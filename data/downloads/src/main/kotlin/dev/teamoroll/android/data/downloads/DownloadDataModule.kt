package dev.teamoroll.android.data.downloads

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.teamoroll.android.domain.downloads.DownloadRepository
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DownloadDataModule {
    @Binds
    @Singleton
    abstract fun bindDownloadRepository(impl: DownloadRepositoryImpl): DownloadRepository
}
