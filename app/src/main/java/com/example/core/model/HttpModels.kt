// app/src/main/java/com/example/core/model/HttpModels.kt
package com.example.core.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import java.io.File

@JsonClass(generateAdapter = true)
data class ApiErrorResponse(
    @Json(name = "error") val error: String,
)

@JsonClass(generateAdapter = true)
data class HealthResponse(
    @Json(name = "status") val status: String,
)

@JsonClass(generateAdapter = true)
data class RegisterRequest(
    @Json(name = "ed25519_public_key") val ed25519PublicKey: String,
    @Json(name = "x25519_public_key") val x25519PublicKey: String,
)

@JsonClass(generateAdapter = true)
data class RegisterResponse(
    @Json(name = "code") val code: String,
    @Json(name = "auth_token") val authToken: String,
    @Json(name = "ed25519_public_key") val ed25519PublicKey: String,
    @Json(name = "x25519_public_key") val x25519PublicKey: String,
    @Json(name = "created_at") val createdAt: Long,
)

@JsonClass(generateAdapter = true)
data class UserKeysResponse(
    @Json(name = "code") val code: String,
    @Json(name = "ed25519_public_key") val ed25519PublicKey: String,
    @Json(name = "x25519_public_key") val x25519PublicKey: String,
    @Json(name = "created_at") val createdAt: Long,
)

@JsonClass(generateAdapter = true)
data class ContactCodeRequest(
    @Json(name = "code") val code: String,
    @Json(name = "sender_name") val senderName: String? = null,
    @Json(name = "sender_bio") val senderBio: String? = null,
)

@JsonClass(generateAdapter = true)
data class ContactActionResponse(
    @Json(name = "status") val status: String,
)

@JsonClass(generateAdapter = true)
data class ContactDto(
    @Json(name = "code") val code: String,
    @Json(name = "online") val online: Boolean,
    @Json(name = "last_seen") val lastSeen: Long,
    @Json(name = "accepted_at") val acceptedAt: Long,
)

@JsonClass(generateAdapter = true)
data class ContactsListResponse(
    @Json(name = "contacts") val contacts: List<ContactDto>,
)

@JsonClass(generateAdapter = true)
data class PendingContactRequestDto(
    @Json(name = "code") val code: String,
    @Json(name = "created_at") val createdAt: Long,
    @Json(name = "sender_name") val senderName: String? = null,
    @Json(name = "sender_bio") val senderBio: String? = null,
)

@JsonClass(generateAdapter = true)
data class ContactRequestsResponse(
    @Json(name = "incoming") val incoming: List<PendingContactRequestDto>,
    @Json(name = "outgoing") val outgoing: List<PendingContactRequestDto>,
)

@JsonClass(generateAdapter = true)
data class BlockedContactDto(
    @Json(name = "code") val code: String,
    @Json(name = "created_at") val createdAt: Long,
)

@JsonClass(generateAdapter = true)
data class BlockedContactsResponse(
    @Json(name = "blocked") val blocked: List<BlockedContactDto>,
)

@JsonClass(generateAdapter = true)
data class BlobUploadResponse(
    @Json(name = "blob_id") val blobId: String,
    @Json(name = "kind") val kind: String,
    @Json(name = "size_bytes") val sizeBytes: Long,
    @Json(name = "expires_at") val expiresAt: Long,
)

data class DownloadedBlob(
    val blobId: String,
    val localEncryptedFile: File,
    val kind: String?,
    val senderCode: String?,
    val contentLength: Long,
)

@JsonClass(generateAdapter = true)
data class TurnCredentialsResponse(
    @Json(name = "username") val username: String,
    @Json(name = "password") val password: String,
    @Json(name = "ttl") val ttl: Long,
    @Json(name = "expires_at") val expiresAt: Long,
    @Json(name = "urls") val urls: List<String>,
)
