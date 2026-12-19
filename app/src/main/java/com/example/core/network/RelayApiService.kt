// app/src/main/java/com/example/core/network/RelayApiService.kt
package com.example.core.network

import com.example.core.model.BlockedContactsResponse
import com.example.core.model.ContactActionResponse
import com.example.core.model.ContactCodeRequest
import com.example.core.model.ContactRequestsResponse
import com.example.core.model.ContactsListResponse
import com.example.core.model.HealthResponse
import com.example.core.model.RegisterRequest
import com.example.core.model.RegisterResponse
import com.example.core.model.TurnCredentialsResponse
import com.example.core.model.UserKeysResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * Exact Retrofit interface matching RelayServer v1.1.0 REST specification.
 * Binary blob upload/download endpoints (/blobs) are handled by BlobTransferClient.
 */
interface RelayApiService {

    @Headers("${AuthInterceptor.HEADER_NO_AUTH}: true")
    @GET("health")
    suspend fun getHealth(): Response<HealthResponse>

    @Headers("${AuthInterceptor.HEADER_NO_AUTH}: true")
    @POST("register")
    suspend fun register(@Body request: RegisterRequest): Response<RegisterResponse>

    @GET("users/{code}/keys")
    suspend fun getUserKeys(@Path("code") code: String): Response<UserKeysResponse>

    @POST("contacts/request")
    suspend fun requestContact(@Body request: ContactCodeRequest): Response<ContactActionResponse>

    @GET("contacts")
    suspend fun getContacts(): Response<ContactsListResponse>

    @GET("contacts/requests")
    suspend fun getContactRequests(): Response<ContactRequestsResponse>

    @POST("contacts/accept")
    suspend fun acceptContact(@Body request: ContactCodeRequest): Response<ContactActionResponse>

    @POST("contacts/reject")
    suspend fun rejectContact(@Body request: ContactCodeRequest): Response<ContactActionResponse>

    @DELETE("contacts/{code}")
    suspend fun deleteContact(@Path("code") code: String): Response<ContactActionResponse>

    @POST("contacts/block")
    suspend fun blockContact(@Body request: ContactCodeRequest): Response<ContactActionResponse>

    @DELETE("contacts/block/{code}")
    suspend fun unblockContact(@Path("code") code: String): Response<ContactActionResponse>

    @GET("contacts/blocked")
    suspend fun getBlockedContacts(): Response<BlockedContactsResponse>

    @GET("turn-credentials")
    suspend fun getTurnCredentials(): Response<TurnCredentialsResponse>
}
