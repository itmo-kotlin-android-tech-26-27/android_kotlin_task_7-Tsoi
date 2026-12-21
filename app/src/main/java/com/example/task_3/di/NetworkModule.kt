package com.example.task_3.di

import android.content.Context
import coil3.ImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.example.task_3.data.network.LocationApi
import com.example.task_3.data.network.LocationConfig
import com.example.task_3.data.network.PhotonLocationRepository
import com.example.task_3.domain.LocationRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

@Qualifier @Retention(AnnotationRetention.BINARY) annotation class LocationBaseUrl

@EntryPoint
@InstallIn(SingletonComponent::class)
interface MapImageLoaderEntryPoint {
    fun mapImageLoader(): ImageLoader
}

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    private const val CONNECT_TIMEOUT_SECONDS = 10L
    private const val REQUEST_TIMEOUT_SECONDS = 20L
    private const val TILE_CACHE_BYTES = 25L * 1024 * 1024
    private const val TILE_CACHE_DIRECTORY = "map-http-cache"

    @Provides
    @Singleton
    @LocationBaseUrl
    fun provideLocationBaseUrl(): String = LocationConfig.BASE_URL

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                chain.proceed(
                    chain
                        .request()
                        .newBuilder()
                        .header("User-Agent", LocationConfig.USER_AGENT)
                        .header("Accept-Language", "ru")
                        .build()
                )
            }
            .build()

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient, @LocationBaseUrl baseUrl: String): Retrofit =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(locationJson.asConverterFactory("application/json".toMediaType()))
            .build()

    @Provides
    @Singleton
    fun provideLocationApi(retrofit: Retrofit): LocationApi =
        retrofit.create(LocationApi::class.java)

    @Provides
    @Singleton
    fun provideLocationRepository(repository: PhotonLocationRepository): LocationRepository =
        repository

    @Provides
    @Singleton
    fun provideMapImageLoader(
        @ApplicationContext context: Context,
        client: OkHttpClient,
    ): ImageLoader {
        val tileClient =
            client
                .newBuilder()
                .cache(Cache(File(context.cacheDir, TILE_CACHE_DIRECTORY), TILE_CACHE_BYTES))
                .build()
        return ImageLoader.Builder(context)
            // OkHttp owns HTTP freshness, validators and persistence for OSM tiles.
            // Coil's default disk cache does not honour Cache-Control headers.
            .memoryCache(null)
            .diskCache(null)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { tileClient })) }
            .build()
    }
}

private val locationJson = Json { ignoreUnknownKeys = true }
