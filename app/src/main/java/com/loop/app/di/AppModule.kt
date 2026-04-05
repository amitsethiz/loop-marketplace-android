package com.loop.app.di

import com.loop.app.BuildConfig
import com.loop.app.data.network.IpAddressService
import com.loop.app.data.network.PostMetadataInterceptor
import com.loop.app.data.preferences.DataStoreSettingsRepository
import com.loop.app.data.repository.InMemoryPhoneVerificationRepository
import com.loop.app.data.repository.SupabaseAuthRepository
import com.loop.app.data.repository.SupabaseMarketplaceRepository
import com.loop.app.domain.repository.AuthRepository
import com.loop.app.domain.repository.MarketplaceRepository
import com.loop.app.domain.repository.PhoneVerificationRepository
import com.loop.app.domain.repository.SettingsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.gotrue.Auth
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.storage.Storage
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideOkHttpClient(interceptor: PostMetadataInterceptor): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        return OkHttpClient.Builder()
            .addInterceptor(interceptor)
            .addInterceptor(logging)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient): Retrofit = Retrofit.Builder()
        .baseUrl("https://api.ipify.org/")
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    @Provides
    @Singleton
    fun provideIpAddressService(retrofit: Retrofit): IpAddressService =
        retrofit.create(IpAddressService::class.java)

    @Provides
    @Singleton
    fun provideSupabaseClient(): SupabaseClient? {
        val url = BuildConfig.SUPABASE_URL.trim()
        val anonKey = BuildConfig.SUPABASE_ANON_KEY.trim()
        if (url.isBlank() || anonKey.isBlank()) return null
        return createSupabaseClient(
            supabaseUrl = url,
            supabaseKey = anonKey
        ) {
            install(Auth)
            install(Postgrest)   // Shared listings database
            install(Realtime)    // Real-time message delivery
            install(Storage)     // Image uploads
        }
    }

    @Provides
    @Singleton
    fun provideAuthRepository(client: SupabaseClient?): AuthRepository =
        SupabaseAuthRepository(
            client = client,
            authTestMode = BuildConfig.AUTH_TEST_MODE
        )

    /** Uses the full Supabase backend for shared listings + real-time chat. */
    @Provides
    @Singleton
    fun provideMarketplaceRepository(
        repository: SupabaseMarketplaceRepository
    ): MarketplaceRepository = repository

    @Provides
    @Singleton
    fun provideSettingsRepository(repository: DataStoreSettingsRepository): SettingsRepository = repository

    @Provides
    @Singleton
    fun providePhoneVerificationRepository(
        repository: InMemoryPhoneVerificationRepository
    ): PhoneVerificationRepository = repository
}