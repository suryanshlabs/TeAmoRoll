package dev.teamoroll.android.core.network

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.teamoroll.android.core.common.NetworkMonitor
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class FileTransferClient

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class TenraiClient

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class KitsuClient

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class GitHubClient

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    const val TENRAI_BASE_URL = "https://api.tenrai.org/v1/"
    const val KITSU_BASE_URL = "https://kitsu.io/api/edge/"
    const val GITHUB_BASE_URL = "https://api.github.com/"
    const val TENRAI_THROTTLE_MS = 500L
    const val KITSU_THROTTLE_MS = 1000L
    const val GITHUB_THROTTLE_MS = 1000L
    const val USER_AGENT = "TeAmoRoll/1.1 (personal Android app)"

    private fun baseClientBuilder(accept: String = "application/json"): OkHttpClient.Builder = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor(Interceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", USER_AGENT)
                .header("Accept", accept)
                .build()
            chain.proceed(request)
        })

    /** Shared client for metadata requests. Never used for file transfers. */
    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = baseClientBuilder().build()

    /** Unthrottled client for explicit user downloads only. */
    @Provides
    @Singleton
    @FileTransferClient
    fun provideFileTransferClient(): OkHttpClient = baseClientBuilder().build()

    /**
     * Tenrai allows 120 requests/minute and 4 requests/second. A 500 ms gap keeps
     * the app at or below 2 requests/second and 120 requests/minute.
     */
    @Provides
    @Singleton
    @TenraiClient
    fun provideTenraiClient(): OkHttpClient = baseClientBuilder()
        .addInterceptor(RequestThrottleInterceptor(TENRAI_THROTTLE_MS))
        .build()

    /** Kitsu publishes no rate limit; stay conservative at one request per second. */
    @Provides
    @Singleton
    @KitsuClient
    fun provideKitsuClient(): OkHttpClient = baseClientBuilder("application/vnd.api+json")
        .addInterceptor(RequestThrottleInterceptor(KITSU_THROTTLE_MS))
        .build()

    /** GitHub publishes 60 unauthenticated REST requests per hour; stay at one request per second. */
    @Provides
    @Singleton
    @GitHubClient
    fun provideGitHubClient(): OkHttpClient = baseClientBuilder("application/vnd.github+json")
        .addInterceptor(RequestThrottleInterceptor(GITHUB_THROTTLE_MS))
        .build()

    @Provides
    @Singleton
    fun provideTenraiApi(@TenraiClient client: OkHttpClient): TenraiApi = Retrofit.Builder()
        .baseUrl(TENRAI_BASE_URL)
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(TenraiApi::class.java)

    @Provides
    @Singleton
    fun provideKitsuApi(@KitsuClient client: OkHttpClient): KitsuApi = Retrofit.Builder()
        .baseUrl(KITSU_BASE_URL)
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(KitsuApi::class.java)

    @Provides
    @Singleton
    fun provideGitHubApi(@GitHubClient client: OkHttpClient): GitHubApi = Retrofit.Builder()
        .baseUrl(GITHUB_BASE_URL)
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(GitHubApi::class.java)

    @Provides
    @Singleton
    fun provideNetworkMonitor(@ApplicationContext context: Context): NetworkMonitor =
        AndroidNetworkMonitor(context)
}
