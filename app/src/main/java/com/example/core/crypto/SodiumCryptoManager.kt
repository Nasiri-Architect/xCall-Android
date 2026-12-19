// app/src/main/java/com/example/core/crypto/SodiumCryptoManager.kt
package com.example.core.crypto

import android.util.Base64
import com.goterl.lazysodium.LazySodiumAndroid
import com.goterl.lazysodium.SodiumAndroid
import com.goterl.lazysodium.interfaces.AEAD
import com.goterl.lazysodium.interfaces.Box
import com.goterl.lazysodium.interfaces.PwHash
import com.goterl.lazysodium.interfaces.Sign
import com.squareup.moshi.Moshi
import com.sun.jna.NativeLong
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton

/**
 * End-to-end encryption engine backed exclusively by lazysodium-android (libsodium).
 *
 * Key formats match RelayServer v1.1.0 exactly:
 * - Ed25519 public key: 32 raw bytes (Base64)
 * - X25519 public key: 32 raw bytes (Base64)
 *
 * Message encryption uses X25519 ECDH + BLAKE2b KDF + XChaCha20-Poly1305-IETF AEAD
 * bound to message metadata via Associated Data (AD), plus an Ed25519 detached signature.
 */
@Singleton
class SodiumCryptoManager @Inject constructor(
    private val moshi: Moshi,
) {
    private val sodium: LazySodiumAndroid by lazy {
        LazySodiumAndroid(SodiumAndroid(), StandardCharsets.UTF_8)
    }

    private val envelopeAdapter by lazy { moshi.adapter(MessageEnvelope::class.java) }
    private val wirePayloadAdapter by lazy { moshi.adapter(WireCipherPayload::class.java) }
    private val backupDataAdapter by lazy { moshi.adapter(IdentityBackupData::class.java) }
    private val encryptedBackupAdapter by lazy { moshi.adapter(EncryptedBackupPayload::class.java) }

    fun generateIdentityKeys(): IdentityKeyPair {
        val edPub = ByteArray(Sign.ED25519_PUBLICKEYBYTES)
        val edSec = ByteArray(Sign.ED25519_SECRETKEYBYTES)
        check(sodium.cryptoSignKeypair(edPub, edSec)) { "Ed25519 key generation failed" }

        val xPub = ByteArray(Box.PUBLICKEYBYTES)
        val xSec = ByteArray(Box.SECRETKEYBYTES)
        check(sodium.cryptoBoxKeypair(xPub, xSec)) { "X25519 key generation failed" }

        return IdentityKeyPair(
            ed25519PublicKey = edPub,
            ed25519SecretKey = edSec,
            x25519PublicKey = xPub,
            x25519SecretKey = xSec,
        )
    }

    fun encodeBase64(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.NO_WRAP)

    fun decodeBase64(value: String): ByteArray =
        Base64.decode(value, Base64.NO_WRAP)

    fun encryptMessageEnvelope(
        senderIdentity: StoredIdentity,
        senderCode: String,
        recipientCode: String,
        recipientPublicKeys: PeerPublicKeys,
        envelope: MessageEnvelope,
        blobId: String?,
    ): CryptoResult<String> {
        var myX25519Secret: ByteArray? = null
        var myEd25519Secret: ByteArray? = null
        var sharedKey: ByteArray? = null
        return try {
            val myX25519Pub = decodeBase64(senderIdentity.x25519PublicKeyBase64)
            myX25519Secret = decodeBase64(senderIdentity.x25519SecretKeyBase64)
            myEd25519Secret = decodeBase64(senderIdentity.ed25519SecretKeyBase64)

            sharedKey = deriveSharedAeadKey(
                myX25519Secret = myX25519Secret,
                myX25519Public = myX25519Pub,
                peerX25519Public = recipientPublicKeys.x25519PublicKey,
            )

            val plainBytes = envelopeAdapter.toJson(envelope).toByteArray(StandardCharsets.UTF_8)
            val nonce = randomBytes(AEAD.XCHACHA20POLY1305_IETF_NPUBBYTES)
            val associatedData = buildAssociatedData(
                senderCode = senderCode,
                recipientCode = recipientCode,
                kind = envelope.kind,
                blobId = blobId,
            )

            val ciphertext = aeadEncrypt(plainBytes, sharedKey, nonce, associatedData)
            val nonceB64 = encodeBase64(nonce)
            val ctB64 = encodeBase64(ciphertext)
            val sigInput = buildSignatureInput(
                senderCode = senderCode,
                recipientCode = recipientCode,
                kind = envelope.kind,
                blobId = blobId,
                nonceB64 = nonceB64,
                ciphertextB64 = ctB64,
            )
            val signature = signDetached(sigInput, myEd25519Secret)

            val wirePayload = WireCipherPayload(
                version = 1,
                senderX25519PublicKey = senderIdentity.x25519PublicKeyBase64,
                nonce = nonceB64,
                ciphertext = ctB64,
                signature = encodeBase64(signature),
            )
            val wireBase64 = encodeBase64(
                wirePayloadAdapter.toJson(wirePayload).toByteArray(StandardCharsets.UTF_8),
            )

            if (wireBase64.toByteArray(StandardCharsets.UTF_8).size > MAX_CIPHERTEXT_WIRE_BYTES) {
                CryptoResult.Failure("ciphertext_exceeds_64kb_limit")
            } else {
                CryptoResult.Success(wireBase64)
            }
        } catch (t: Throwable) {
            CryptoResult.Failure(t.message ?: "message_encryption_failed", t)
        } finally {
            myX25519Secret?.fill(0)
            myEd25519Secret?.fill(0)
            sharedKey?.fill(0)
        }
    }

    fun decryptMessageEnvelope(
        recipientIdentity: StoredIdentity,
        senderCode: String,
        recipientCode: String,
        senderPublicKeys: PeerPublicKeys,
        kind: String,
        blobId: String?,
        wireCiphertextBase64: String,
    ): CryptoResult<MessageEnvelope> {
        var myX25519Secret: ByteArray? = null
        var sharedKey: ByteArray? = null
        return try {
            val wireJson = String(decodeBase64(wireCiphertextBase64), StandardCharsets.UTF_8)
            val wirePayload = wirePayloadAdapter.fromJson(wireJson)
                ?: return CryptoResult.Failure("invalid_wire_payload")

            if (wirePayload.version != 1) {
                return CryptoResult.Failure("unsupported_wire_version")
            }

            val senderX25519FromWire = decodeBase64(wirePayload.senderX25519PublicKey)
            if (!senderX25519FromWire.contentEquals(senderPublicKeys.x25519PublicKey)) {
                return CryptoResult.Failure("sender_key_mismatch")
            }

            val signatureBytes = decodeBase64(wirePayload.signature)
            val sigInput = buildSignatureInput(
                senderCode = senderCode,
                recipientCode = recipientCode,
                kind = kind,
                blobId = blobId,
                nonceB64 = wirePayload.nonce,
                ciphertextB64 = wirePayload.ciphertext,
            )
            if (!verifyDetached(sigInput, signatureBytes, senderPublicKeys.ed25519PublicKey)) {
                return CryptoResult.Failure("invalid_sender_signature")
            }

            val myX25519Pub = decodeBase64(recipientIdentity.x25519PublicKeyBase64)
            myX25519Secret = decodeBase64(recipientIdentity.x25519SecretKeyBase64)
            sharedKey = deriveSharedAeadKey(
                myX25519Secret = myX25519Secret,
                myX25519Public = myX25519Pub,
                peerX25519Public = senderPublicKeys.x25519PublicKey,
            )

            val nonce = decodeBase64(wirePayload.nonce)
            val ciphertext = decodeBase64(wirePayload.ciphertext)
            val associatedData = buildAssociatedData(
                senderCode = senderCode,
                recipientCode = recipientCode,
                kind = kind,
                blobId = blobId,
            )

            val plaintextBytes = aeadDecrypt(ciphertext, sharedKey, nonce, associatedData)
            val envelope = envelopeAdapter.fromJson(String(plaintextBytes, StandardCharsets.UTF_8))
                ?: return CryptoResult.Failure("invalid_message_envelope")

            if (envelope.kind != kind) {
                return CryptoResult.Failure("envelope_kind_mismatch")
            }
            CryptoResult.Success(envelope)
        } catch (t: Throwable) {
            CryptoResult.Failure(t.message ?: "message_decryption_failed", t)
        } finally {
            myX25519Secret?.fill(0)
            sharedKey?.fill(0)
        }
    }

    fun encryptBlobBytes(plaintext: ByteArray): CryptoResult<EncryptedBlobPayload> {
        if (plaintext.isEmpty()) return CryptoResult.Failure("empty_blob")
        if (plaintext.size > MAX_BLOB_PLAINTEXT_BYTES) return CryptoResult.Failure("blob_too_large")

        var key: ByteArray? = null
        return try {
            key = randomBytes(AEAD.XCHACHA20POLY1305_IETF_KEYBYTES)
            val nonce = randomBytes(AEAD.XCHACHA20POLY1305_IETF_NPUBBYTES)
            val ciphertext = aeadEncrypt(
                plaintext = plaintext,
                key = key,
                nonce = nonce,
                associatedData = BLOB_AD_HEADER,
            )
            CryptoResult.Success(
                EncryptedBlobPayload(
                    ciphertext = ciphertext,
                    keyBase64 = encodeBase64(key),
                    nonceBase64 = encodeBase64(nonce),
                    originalSizeBytes = plaintext.size.toLong(),
                ),
            )
        } catch (t: Throwable) {
            CryptoResult.Failure(t.message ?: "blob_encryption_failed", t)
        } finally {
            key?.fill(0)
        }
    }

    fun decryptBlobBytes(
        ciphertext: ByteArray,
        keyBase64: String,
        nonceBase64: String,
    ): CryptoResult<ByteArray> {
        var key: ByteArray? = null
        return try {
            key = decodeBase64(keyBase64)
            val nonce = decodeBase64(nonceBase64)
            val plaintext = aeadDecrypt(
                ciphertext = ciphertext,
                key = key,
                nonce = nonce,
                associatedData = BLOB_AD_HEADER,
            )
            CryptoResult.Success(plaintext)
        } catch (t: Throwable) {
            CryptoResult.Failure(t.message ?: "blob_decryption_failed", t)
        } finally {
            key?.fill(0)
        }
    }

    fun exportEncryptedBackup(data: IdentityBackupData, password: String): CryptoResult<String> {
        if (password.length < MIN_BACKUP_PASSWORD_LENGTH) {
            return CryptoResult.Failure("password_too_short")
        }
        var passwordBytes: ByteArray? = null
        var derivedKey: ByteArray? = null
        return try {
            passwordBytes = password.toByteArray(StandardCharsets.UTF_8)
            val salt = randomBytes(PwHash.SALTBYTES)
            derivedKey = ByteArray(AEAD.XCHACHA20POLY1305_IETF_KEYBYTES)
            val opsLimit = PwHash.OPSLIMIT_INTERACTIVE
            val memLimit = PwHash.MEMLIMIT_INTERACTIVE

            val ok = sodium.cryptoPwHash(
                derivedKey,
                derivedKey.size,
                passwordBytes,
                passwordBytes.size,
                salt,
                opsLimit,
                memLimit,
                PwHash.Alg.PWHASH_ALG_ARGON2ID13,
            )
            if (!ok) return CryptoResult.Failure("kdf_failed")

            val nonce = randomBytes(AEAD.XCHACHA20POLY1305_IETF_NPUBBYTES)
            val plaintext = backupDataAdapter.toJson(data).toByteArray(StandardCharsets.UTF_8)
            val ciphertext = aeadEncrypt(
                plaintext = plaintext,
                key = derivedKey,
                nonce = nonce,
                associatedData = BACKUP_AD_HEADER,
            )
            val payload = EncryptedBackupPayload(
                version = 1,
                kdf = "argon2id13",
                opsLimit = opsLimit,
                memLimit = memLimit.toLong(),
                salt = encodeBase64(salt),
                nonce = encodeBase64(nonce),
                ciphertext = encodeBase64(ciphertext),
            )
            CryptoResult.Success(encryptedBackupAdapter.toJson(payload))
        } catch (t: Throwable) {
            CryptoResult.Failure(t.message ?: "backup_export_failed", t)
        } finally {
            passwordBytes?.fill(0)
            derivedKey?.fill(0)
        }
    }

    fun importEncryptedBackup(json: String, password: String): CryptoResult<IdentityBackupData> {
        var passwordBytes: ByteArray? = null
        var derivedKey: ByteArray? = null
        return try {
            val payload = encryptedBackupAdapter.fromJson(json)
                ?: return CryptoResult.Failure("invalid_backup_format")
            if (payload.version != 1 || payload.kdf != "argon2id13") {
                return CryptoResult.Failure("unsupported_backup_format")
            }

            passwordBytes = password.toByteArray(StandardCharsets.UTF_8)
            val salt = decodeBase64(payload.salt)
            val nonce = decodeBase64(payload.nonce)
            val ciphertext = decodeBase64(payload.ciphertext)
            derivedKey = ByteArray(AEAD.XCHACHA20POLY1305_IETF_KEYBYTES)

            val ok = sodium.cryptoPwHash(
                derivedKey,
                derivedKey.size,
                passwordBytes,
                passwordBytes.size,
                salt,
                payload.opsLimit,
                NativeLong(payload.memLimit),
                PwHash.Alg.PWHASH_ALG_ARGON2ID13,
            )
            if (!ok) return CryptoResult.Failure("kdf_failed")

            val plaintext = aeadDecrypt(
                ciphertext = ciphertext,
                key = derivedKey,
                nonce = nonce,
                associatedData = BACKUP_AD_HEADER,
            )
            val backupData = backupDataAdapter.fromJson(String(plaintext, StandardCharsets.UTF_8))
                ?: return CryptoResult.Failure("invalid_backup_data")
            CryptoResult.Success(backupData)
        } catch (t: Throwable) {
            CryptoResult.Failure(t.message ?: "backup_decrypt_failed", t)
        } finally {
            passwordBytes?.fill(0)
            derivedKey?.fill(0)
        }
    }

    private fun deriveSharedAeadKey(
        myX25519Secret: ByteArray,
        myX25519Public: ByteArray,
        peerX25519Public: ByteArray,
    ): ByteArray {
        val rawShared = ByteArray(Box.SECRETKEYBYTES)
        check(sodium.cryptoScalarMult(rawShared, myX25519Secret, peerX25519Public)) {
            "X25519 scalar multiplication failed"
        }
        val (firstPub, secondPub) = if (compareBytesLex(myX25519Public, peerX25519Public) <= 0) {
            myX25519Public to peerX25519Public
        } else {
            peerX25519Public to myX25519Public
        }
        val input = ByteArray(rawShared.size + firstPub.size + secondPub.size).apply {
            System.arraycopy(rawShared, 0, this, 0, rawShared.size)
            System.arraycopy(firstPub, 0, this, rawShared.size, firstPub.size)
            System.arraycopy(secondPub, 0, this, rawShared.size + firstPub.size, secondPub.size)
        }
        val outKey = ByteArray(AEAD.XCHACHA20POLY1305_IETF_KEYBYTES)
        check(
            sodium.cryptoGenericHash(
                outKey,
                outKey.size,
                input,
                input.size.toLong(),
                KDF_DOMAIN_KEY,
                KDF_DOMAIN_KEY.size,
            ),
        ) { "BLAKE2b key derivation failed" }
        rawShared.fill(0)
        input.fill(0)
        return outKey
    }

    private fun aeadEncrypt(
        plaintext: ByteArray,
        key: ByteArray,
        nonce: ByteArray,
        associatedData: ByteArray,
    ): ByteArray {
        require(key.size == AEAD.XCHACHA20POLY1305_IETF_KEYBYTES) { "Invalid AEAD key size" }
        require(nonce.size == AEAD.XCHACHA20POLY1305_IETF_NPUBBYTES) { "Invalid AEAD nonce size" }
        val ciphertext = ByteArray(plaintext.size + AEAD.XCHACHA20POLY1305_IETF_ABYTES)
        val cipherLen = longArrayOf(0L)
        val ok = sodium.cryptoAeadXChaCha20Poly1305IetfEncrypt(
            ciphertext,
            cipherLen,
            plaintext,
            plaintext.size.toLong(),
            associatedData,
            associatedData.size.toLong(),
            null,
            nonce,
            key,
        )
        check(ok) { "XChaCha20-Poly1305 encryption failed" }
        val finalLen = cipherLen[0].toInt()
        return if (finalLen == ciphertext.size) ciphertext else ciphertext.copyOf(finalLen)
    }

    private fun aeadDecrypt(
        ciphertext: ByteArray,
        key: ByteArray,
        nonce: ByteArray,
        associatedData: ByteArray,
    ): ByteArray {
        require(key.size == AEAD.XCHACHA20POLY1305_IETF_KEYBYTES) { "Invalid AEAD key size" }
        require(nonce.size == AEAD.XCHACHA20POLY1305_IETF_NPUBBYTES) { "Invalid AEAD nonce size" }
        require(ciphertext.size >= AEAD.XCHACHA20POLY1305_IETF_ABYTES) { "Ciphertext too short" }
        val plaintext = ByteArray(ciphertext.size - AEAD.XCHACHA20POLY1305_IETF_ABYTES)
        val plainLen = longArrayOf(0L)
        val ok = sodium.cryptoAeadXChaCha20Poly1305IetfDecrypt(
            plaintext,
            plainLen,
            null,
            ciphertext,
            ciphertext.size.toLong(),
            associatedData,
            associatedData.size.toLong(),
            nonce,
            key,
        )
        check(ok) { "XChaCha20-Poly1305 authentication failed" }
        val finalLen = plainLen[0].toInt()
        return if (finalLen == plaintext.size) plaintext else plaintext.copyOf(finalLen)
    }

    private fun signDetached(message: ByteArray, ed25519SecretKey: ByteArray): ByteArray {
        val signature = ByteArray(Sign.ED25519_BYTES)
        check(sodium.cryptoSignDetached(signature, message, message.size.toLong(), ed25519SecretKey)) {
            "Ed25519 signing failed"
        }
        return signature
    }

    private fun verifyDetached(
        message: ByteArray,
        signature: ByteArray,
        ed25519PublicKey: ByteArray,
    ): Boolean {
        if (signature.size != Sign.ED25519_BYTES) return false
        return sodium.cryptoSignVerifyDetached(signature, message, message.size, ed25519PublicKey)
    }

    private fun randomBytes(size: Int): ByteArray = sodium.randomBytesBuf(size)

    private fun buildAssociatedData(
        senderCode: String,
        recipientCode: String,
        kind: String,
        blobId: String?,
    ): ByteArray = "hamava:v1|$senderCode|$recipientCode|$kind|${blobId.orEmpty()}"
        .toByteArray(StandardCharsets.UTF_8)

    private fun buildSignatureInput(
        senderCode: String,
        recipientCode: String,
        kind: String,
        blobId: String?,
        nonceB64: String,
        ciphertextB64: String,
    ): ByteArray = "hamava:sig:v1|$senderCode|$recipientCode|$kind|${blobId.orEmpty()}|$nonceB64|$ciphertextB64"
        .toByteArray(StandardCharsets.UTF_8)

    private fun compareBytesLex(a: ByteArray, b: ByteArray): Int {
        val min = minOf(a.size, b.size)
        for (i in 0 until min) {
            val diff = (a[i].toInt() and 0xFF) - (b[i].toInt() and 0xFF)
            if (diff != 0) return diff
        }
        return a.size - b.size
    }

    companion object {
        const val MAX_CIPHERTEXT_WIRE_BYTES = 64 * 1024
        const val MAX_BLOB_PLAINTEXT_BYTES = (20 * 1024 * 1024) - AEAD.XCHACHA20POLY1305_IETF_ABYTES
        const val MIN_BACKUP_PASSWORD_LENGTH = 8

        private val KDF_DOMAIN_KEY = "hamava-msg-kdf-v1".toByteArray(StandardCharsets.UTF_8)
        private val BLOB_AD_HEADER = "hamava:blob:v1".toByteArray(StandardCharsets.UTF_8)
        private val BACKUP_AD_HEADER = "hamava:backup:v1".toByteArray(StandardCharsets.UTF_8)
    }
}
