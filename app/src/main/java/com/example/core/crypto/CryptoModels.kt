// app/src/main/java/com/example/core/crypto/CryptoModels.kt
package com.example.core.crypto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

class IdentityKeyPair(
    val ed25519PublicKey: ByteArray,
    val ed25519SecretKey: ByteArray,
    val x25519PublicKey: ByteArray,
    val x25519SecretKey: ByteArray,
) {
    fun wipeSecrets() {
        ed25519SecretKey.fill(0)
        x25519SecretKey.fill(0)
    }
}

data class PeerPublicKeys(
    val code: String,
    val ed25519PublicKey: ByteArray,
    val x25519PublicKey: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PeerPublicKeys) return false
        return code == other.code &&
            ed25519PublicKey.contentEquals(other.ed25519PublicKey) &&
            x25519PublicKey.contentEquals(other.x25519PublicKey)
    }

    override fun hashCode(): Int {
        var result = code.hashCode()
        result = 31 * result + ed25519PublicKey.contentHashCode()
        result = 31 * result + x25519PublicKey.contentHashCode()
        return result
    }
}

data class EncryptedBlobPayload(
    val ciphertext: ByteArray,
    val keyBase64: String,
    val nonceBase64: String,
    val originalSizeBytes: Long,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EncryptedBlobPayload) return false
        return keyBase64 == other.keyBase64 &&
            nonceBase64 == other.nonceBase64 &&
            originalSizeBytes == other.originalSizeBytes &&
            ciphertext.contentEquals(other.ciphertext)
    }

    override fun hashCode(): Int {
        var result = ciphertext.contentHashCode()
        result = 31 * result + keyBase64.hashCode()
        result = 31 * result + nonceBase64.hashCode()
        result = 31 * result + originalSizeBytes.hashCode()
        return result
    }
}

@JsonClass(generateAdapter = true)
data class MessageEnvelope(
    @Json(name = "v") val version: Int = 1,
    @Json(name = "kind") val kind: String,
    @Json(name = "text") val text: String? = null,
    @Json(name = "blob_key") val blobKey: String? = null,
    @Json(name = "blob_nonce") val blobNonce: String? = null,
    @Json(name = "mime_type") val mimeType: String? = null,
    @Json(name = "file_name") val fileName: String? = null,
    @Json(name = "size_bytes") val sizeBytes: Long? = null,
    @Json(name = "duration_ms") val durationMs: Long? = null,
)

@JsonClass(generateAdapter = true)
data class WireCipherPayload(
    @Json(name = "v") val version: Int = 1,
    @Json(name = "sender_x25519") val senderX25519PublicKey: String,
    @Json(name = "nonce") val nonce: String,
    @Json(name = "ct") val ciphertext: String,
    @Json(name = "sig") val signature: String,
)

@JsonClass(generateAdapter = true)
data class IdentityBackupData(
    @Json(name = "code") val code: String,
    @Json(name = "auth_token") val authToken: String,
    @Json(name = "server_url") val serverUrl: String,
    @Json(name = "ed25519_public_key") val ed25519PublicKey: String,
    @Json(name = "ed25519_secret_key") val ed25519SecretKey: String,
    @Json(name = "x25519_public_key") val x25519PublicKey: String,
    @Json(name = "x25519_secret_key") val x25519SecretKey: String,
    @Json(name = "created_at") val createdAt: Long,
    @Json(name = "exported_at") val exportedAt: Long,
)

@JsonClass(generateAdapter = true)
data class EncryptedBackupPayload(
    @Json(name = "v") val version: Int = 1,
    @Json(name = "kdf") val kdf: String = "argon2id13",
    @Json(name = "ops") val opsLimit: Long,
    @Json(name = "mem") val memLimit: Long,
    @Json(name = "salt") val salt: String,
    @Json(name = "nonce") val nonce: String,
    @Json(name = "ct") val ciphertext: String,
)

data class StoredIdentity(
    val code: String,
    val authToken: String,
    val ed25519PublicKeyBase64: String,
    val ed25519SecretKeyBase64: String,
    val x25519PublicKeyBase64: String,
    val x25519SecretKeyBase64: String,
    val createdAt: Long,
) {
    fun toPeerPublicKeys(): PeerPublicKeys = PeerPublicKeys(
        code = code,
        ed25519PublicKey = android.util.Base64.decode(ed25519PublicKeyBase64, android.util.Base64.NO_WRAP),
        x25519PublicKey = android.util.Base64.decode(x25519PublicKeyBase64, android.util.Base64.NO_WRAP),
    )
}

sealed interface CryptoResult<out T> {
    data class Success<T>(val value: T) : CryptoResult<T>
    data class Failure(val reason: String, val cause: Throwable? = null) : CryptoResult<Nothing>
}
