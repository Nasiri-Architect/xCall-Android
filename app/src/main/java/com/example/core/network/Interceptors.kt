// app/src/main/java/com/example/core/network/Interceptors.kt
package com.example.core.network

import com.example.core.crypto.SecureIdentityStore
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Rewrites the placeholder Retrofit host to the user's currently configured RelayServer URL.
 */
@Singleton
class DynamicBaseUrlInterceptor @Inject constructor(
    private val identityStore: SecureIdentityStore,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val configuredUrl = ServerUrlValidator.toHttpUrl(identityStore.getServerBaseUrl())
            ?: return chain.proceed(original)

        val baseSegments = configuredUrl.encodedPathSegments.filter { it.isNotEmpty() }
        val newUrlBuilder = original.url.newBuilder()
            .scheme(configuredUrl.scheme)
            .host(configuredUrl.host)
            .port(configuredUrl.port)

        if (baseSegments.isNotEmpty()) {
            val combinedPath = buildString {
                baseSegments.forEach { segment ->
                    append('/')
                    append(segment)
                }
                append(original.url.encodedPath)
            }
            newUrlBuilder.encodedPath(combinedPath)
        }

        val updatedRequest = original.newBuilder()
            .url(newUrlBuilder.build())
            .build()
        return chain.proceed(updatedRequest)
    }
}

/**
 * Adds Authorization: Bearer <auth_token> to authenticated RelayServer requests.
 * Requests marked with the internal X-No-Auth header bypass authorization (e.g. /register, /health).
 */
@Singleton
class AuthInterceptor @Inject constructor(
    private val identityStore: SecureIdentityStore,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (original.header(HEADER_NO_AUTH) != null) {
            return chain.proceed(original.newBuilder().removeHeader(HEADER_NO_AUTH).build())
        }
        val token = identityStore.currentAuthToken()
        if (token.isNullOrBlank()) {
            return chain.proceed(original)
        }
        val authed = original.newBuilder()
            .header("Authorization", "Bearer $token")
            .build()
        return chain.proceed(authed)
    }

    companion object {
        const val HEADER_NO_AUTH = "X-HamAva-No-Auth"
    }
}
