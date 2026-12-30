package com.quietbit.purefiles.di

import android.content.Context
import androidx.room.Room
import com.quietbit.purefiles.data.archive.ArchiveRepositoryImpl
import com.quietbit.purefiles.data.billing.BillingRepositoryImpl
import com.quietbit.purefiles.data.filesystem.FileRepositoryImpl
import com.quietbit.purefiles.data.local.FavoriteFileDao
import com.quietbit.purefiles.data.local.NetworkProfileDao
import com.quietbit.purefiles.data.local.PureFilesDatabase
import com.quietbit.purefiles.data.local.RecentFileDao
import com.quietbit.purefiles.data.local.SettingsRepositoryImpl
import com.quietbit.purefiles.data.network.LanServerRepositoryImpl
import com.quietbit.purefiles.data.network.RemoteShareRepositoryImpl
import com.quietbit.purefiles.domain.repository.ArchiveRepository
import com.quietbit.purefiles.domain.repository.BillingRepository
import com.quietbit.purefiles.domain.repository.FileRepository
import com.quietbit.purefiles.domain.repository.LanServerRepository
import com.quietbit.purefiles.domain.repository.RemoteShareRepository
import com.quietbit.purefiles.domain.repository.SettingsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryBindingsModule {

    @Binds
    @Singleton
    abstract fun bindFileRepository(impl: FileRepositoryImpl): FileRepository

    @Binds
    @Singleton
    abstract fun bindArchiveRepository(impl: ArchiveRepositoryImpl): ArchiveRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindLanServerRepository(impl: LanServerRepositoryImpl): LanServerRepository

    @Binds
    @Singleton
    abstract fun bindRemoteShareRepository(impl: RemoteShareRepositoryImpl): RemoteShareRepository

    @Binds
    @Singleton
    abstract fun bindBillingRepository(impl: BillingRepositoryImpl): BillingRepository
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseAndNetworkModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): PureFilesDatabase {
        return Room.databaseBuilder(
            context,
            PureFilesDatabase::class.java,
            "purefiles.db"
        ).fallbackToDestructiveMigration().build()
    }

    @Provides
    fun provideFavoriteDao(db: PureFilesDatabase): FavoriteFileDao = db.favoriteFileDao()

    @Provides
    fun provideRecentDao(db: PureFilesDatabase): RecentFileDao = db.recentFileDao()

    @Provides
    fun provideNetworkProfileDao(db: PureFilesDatabase): NetworkProfileDao = db.networkProfileDao()

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        return OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}
