// app/src/main/java/com/example/di/NetworkModule.kt
package com.example.di

import com.example.BuildConfig
import com.example.core.crypto.SecureIdentityStore
import com.example.core.network.AuthInterceptor
import com.example.core.network.DynamicBaseUrlInterceptor
import com.example.core.network.RelayApiService
import com.example.core.network.ServerUrlValidator
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.CertificatePinner
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    private const val PLACEHOLDER_BASE_URL = "https://kaalk.ir:18443/"

    @Provides
    @Singleton
    fun provideMoshi(): Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    @Provides
    @Singleton
    fun provideOkHttpClient(
        dynamicBaseUrlInterceptor: DynamicBaseUrlInterceptor,
        authInterceptor: AuthInterceptor,
        identityStore: SecureIdentityStore,
    ): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor(dynamicBaseUrlInterceptor)
            .addInterceptor(authInterceptor)

        // Optional user-configured SPKI pinning; Let's Encrypt system trust is used by default.
        val optionalPin = identityStore.getOptionalCertPin()
        val configuredUrl = ServerUrlValidator.toHttpUrl(identityStore.getServerBaseUrl())
        if (optionalPin != null && configuredUrl != null && ServerUrlValidator.isValidOptionalPin(optionalPin)) {
            builder.certificatePinner(
                CertificatePinner.Builder()
                    .add(configuredUrl.host, optionalPin)
                    .build(),
            )
        }

        if (BuildConfig.DEBUG) {
            val logging = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
                redactHeader("Authorization")
            }
            builder.addInterceptor(logging)
        }

        return builder.build()
    }

    @Provides
    @Singleton
    @Named("websocket")
    fun provideWebSocketOkHttpClient(
        baseClient: OkHttpClient,
    ): OkHttpClient = baseClient.newBuilder()
        .pingInterval(25, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    @Provides
    @Singleton
    @Named("blob")
    fun provideBlobOkHttpClient(
        baseClient: OkHttpClient,
    ): OkHttpClient = baseClient.newBuilder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(300, TimeUnit.SECONDS)
        .writeTimeout(300, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    @Provides
    @Singleton
    fun provideRetrofit(
        okHttpClient: OkHttpClient,
        moshi: Moshi,
    ): Retrofit = Retrofit.Builder()
        .baseUrl(PLACEHOLDER_BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()

    @Provides
    @Singleton
    fun provideRelayApiService(retrofit: Retrofit): RelayApiService =
        retrofit.create(RelayApiService::class.java)
}
