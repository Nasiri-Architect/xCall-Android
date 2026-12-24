// app/src/main/java/com/example/core/data/repository/IdentityRepository.kt
package com.example.core.data.repository

import android.content.Context
import android.util.Base64
import com.example.core.crypto.CryptoResult
import com.example.core.crypto.IdentityBackupData
import com.example.core.crypto.SecureIdentityStore
import com.example.core.crypto.SodiumCryptoManager
import com.example.core.crypto.StoredIdentity
import com.example.core.data.prefs.AppPreferences
import com.example.core.model.HealthResponse
import com.example.core.model.RegisterRequest
import com.example.core.model.RegisterResponse
import com.example.core.model.UserCode
import com.example.core.network.ApiResult
import com.example.core.network.RelayApiService
import com.example.core.network.ServerUrlValidator
import com.example.core.network.safeApiCall
import com.example.core.util.AvatarStorageHelper
import com.squareup.moshi.Moshi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class IdentityRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val apiService: RelayApiService,
    private val identityStore: SecureIdentityStore,
    private val cryptoManager: SodiumCryptoManager,
    private val appPreferences: AppPreferences,
    private val moshi: Moshi,
) {
    val identityFlow: StateFlow<StoredIdentity?> = identityStore.identityFlow
    val serverBaseUrlFlow: StateFlow<String> = identityStore.serverBaseUrlFlow
    val certPinFlow: StateFlow<String?> = identityStore.certPinFlow

    fun isRegistered(): Boolean = identityStore.isRegistered()
    fun currentIdentity(): StoredIdentity? = identityStore.currentIdentity()
    fun getServerBaseUrl(): String = identityStore.getServerBaseUrl()

    fun updateServerBaseUrl(rawUrl: String): Boolean {
        val normalized = ServerUrlValidator.normalizeHttpsBaseUrl(rawUrl) ?: return false
        identityStore.setServerBaseUrl(normalized)
        return true
    }

    fun updateOptionalCertPin(rawPin: String): Boolean {
        if (!ServerUrlValidator.isValidOptionalPin(rawPin)) return false
        identityStore.setOptionalCertPin(rawPin.trim().ifEmpty { null })
        return true
    }

    suspend fun checkServerHealth(): ApiResult<HealthResponse> = withContext(Dispatchers.IO) {
        safeApiCall(moshi) { apiService.getHealth() }
    }

    suspend fun registerNewIdentity(serverUrlOverride: String? = null): ApiResult<RegisterResponse> =
        withContext(Dispatchers.IO) {
            if (!serverUrlOverride.isNullOrBlank()) {
                val normalized = ServerUrlValidator.normalizeHttpsBaseUrl(serverUrlOverride)
                    ?: return@withContext ApiResult.HttpError(400, "invalid_server_url")
                identityStore.setServerBaseUrl(normalized)
            }

            val keyPair = cryptoManager.generateIdentityKeys()
            try {
                val edPubB64 = cryptoManager.encodeBase64(keyPair.ed25519PublicKey)
                val xPubB64 = cryptoManager.encodeBase64(keyPair.x25519PublicKey)
                val request = RegisterRequest(
                    ed25519PublicKey = edPubB64,
                    x25519PublicKey = xPubB64,
                )
                when (val result = safeApiCall(moshi) { apiService.register(request) }) {
                    is ApiResult.Success -> {
                        val response = result.data
                        val canonicalCode = UserCode.normalize(response.code)
                            .ifEmpty { response.code.trim().uppercase() }
                        val stored = StoredIdentity(
                            code = canonicalCode,
                            authToken = response.authToken,
                            ed25519PublicKeyBase64 = edPubB64,
                            ed25519SecretKeyBase64 = cryptoManager.encodeBase64(keyPair.ed25519SecretKey),
                            x25519PublicKeyBase64 = xPubB64,
                            x25519SecretKeyBase64 = cryptoManager.encodeBase64(keyPair.x25519SecretKey),
                            createdAt = response.createdAt,
                        )
                        identityStore.saveIdentity(stored)
                        result
                    }
                    is ApiResult.HttpError -> result
                    is ApiResult.NetworkError -> result
                }
            } finally {
                keyPair.wipeSecrets()
            }
        }

    suspend fun exportEncryptedBackupBinary(password: String): CryptoResult<ByteArray> =
        withContext(Dispatchers.Default) {
            val identity = identityStore.currentIdentity()
                ?: return@withContext CryptoResult.Failure("not_registered")
            val settings = runCatching { appPreferences.settingsFlow.first() }.getOrNull()
            val data = IdentityBackupData(
                code = identity.code,
                authToken = identity.authToken,
                serverUrl = identityStore.getServerBaseUrl(),
                ed25519PublicKey = identity.ed25519PublicKeyBase64,
                ed25519SecretKey = identity.ed25519SecretKeyBase64,
                x25519PublicKey = identity.x25519PublicKeyBase64,
                x25519SecretKey = identity.x25519SecretKeyBase64,
                createdAt = identity.createdAt,
                exportedAt = System.currentTimeMillis(),
                firstName = settings?.firstName?.takeIf { it.isNotBlank() },
                lastName = settings?.lastName?.takeIf { it.isNotBlank() },
                bio = settings?.bio?.takeIf { it.isNotBlank() },
                avatarBase64 = AvatarStorageHelper.readAvatarBase64(settings?.avatarPath),
            )
            cryptoManager.exportEncryptedBackupBinary(data, password)
        }

    suspend fun importEncryptedBackupBytes(rawBytes: ByteArray, password: String): CryptoResult<StoredIdentity> =
        withContext(Dispatchers.Default) {
            when (val result = cryptoManager.importEncryptedBackupBytes(rawBytes, password)) {
                is CryptoResult.Success -> applyRestoredBackupData(result.value)
                is CryptoResult.Failure -> result
            }
        }

    suspend fun exportEncryptedBackup(password: String): CryptoResult<String> =
        withContext(Dispatchers.Default) {
            val identity = identityStore.currentIdentity()
                ?: return@withContext CryptoResult.Failure("not_registered")
            val settings = runCatching { appPreferences.settingsFlow.first() }.getOrNull()
            val data = IdentityBackupData(
                code = identity.code,
                authToken = identity.authToken,
                serverUrl = identityStore.getServerBaseUrl(),
                ed25519PublicKey = identity.ed25519PublicKeyBase64,
                ed25519SecretKey = identity.ed25519SecretKeyBase64,
                x25519PublicKey = identity.x25519PublicKeyBase64,
                x25519SecretKey = identity.x25519SecretKeyBase64,
                createdAt = identity.createdAt,
                exportedAt = System.currentTimeMillis(),
                firstName = settings?.firstName?.takeIf { it.isNotBlank() },
                lastName = settings?.lastName?.takeIf { it.isNotBlank() },
                bio = settings?.bio?.takeIf { it.isNotBlank() },
                avatarBase64 = AvatarStorageHelper.readAvatarBase64(settings?.avatarPath),
            )
            cryptoManager.exportEncryptedBackup(data, password)
        }

    suspend fun importEncryptedBackup(json: String, password: String): CryptoResult<StoredIdentity> =
        withContext(Dispatchers.Default) {
            when (val result = cryptoManager.importEncryptedBackup(json, password)) {
                is CryptoResult.Success -> applyRestoredBackupData(result.value)
                is CryptoResult.Failure -> result
            }
        }

    private suspend fun applyRestoredBackupData(data: IdentityBackupData): CryptoResult<StoredIdentity> {
        if (!UserCode.isValid(data.code) || data.authToken.isBlank()) {
            return CryptoResult.Failure("invalid_backup_data")
        }
        ServerUrlValidator.normalizeHttpsBaseUrl(data.serverUrl)?.let {
            identityStore.setServerBaseUrl(it)
        }
        val restored = StoredIdentity(
            code = UserCode.normalize(data.code),
            authToken = data.authToken,
            ed25519PublicKeyBase64 = data.ed25519PublicKey,
            ed25519SecretKeyBase64 = data.ed25519SecretKey,
            x25519PublicKeyBase64 = data.x25519PublicKey,
            x25519SecretKeyBase64 = data.x25519SecretKey,
            createdAt = data.createdAt,
        )
        identityStore.saveIdentity(restored)
        if (!data.firstName.isNullOrBlank() || !data.lastName.isNullOrBlank() || !data.bio.isNullOrBlank()) {
            appPreferences.updateProfile(
                firstName = data.firstName.orEmpty(),
                lastName = data.lastName.orEmpty(),
                bio = data.bio.orEmpty(),
            )
        }
        val b64 = data.avatarBase64
        if (!b64.isNullOrBlank()) {
            val rawAvatar = runCatching { Base64.decode(b64, Base64.NO_WRAP) }.getOrNull()
            if (rawAvatar != null && rawAvatar.isNotEmpty()) {
                val oldPath = runCatching { appPreferences.settingsFlow.first().avatarPath }.getOrNull()
                val saved = AvatarStorageHelper.saveAvatarBytes(
                    context = context,
                    bytes = rawAvatar,
                    prefix = AvatarStorageHelper.myAvatarPrefix(),
                ).getOrNull()
                if (saved != null) {
                    appPreferences.setAvatarPath(saved.absolutePath)
                    if (!oldPath.isNullOrBlank() && oldPath != saved.absolutePath) {
                        AvatarStorageHelper.deleteAvatar(oldPath)
                    }
                }
            }
        }
        return CryptoResult.Success(restored)
    }
}
