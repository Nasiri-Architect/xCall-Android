// app/src/main/java/com/example/core/crypto/SecureIdentityStore.kt
package com.example.core.crypto

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists user identity keys, auth_token, and server settings locally.
 * Private keys and auth_token are individually encrypted via KeystoreWrapper (AES-256-GCM).
 * The SharedPreferences XML file is excluded from Android Auto Backup and cloud transfer.
 */
@Singleton
class SecureIdentityStore @Inject constructor(
    @ApplicationContext context: Context,
    private val keystoreWrapper: KeystoreWrapper,
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _identityFlow = MutableStateFlow(loadIdentityOrNull())
    val identityFlow: StateFlow<StoredIdentity?> = _identityFlow.asStateFlow()

    private val _serverBaseUrlFlow = MutableStateFlow(getServerBaseUrl())
    val serverBaseUrlFlow: StateFlow<String> = _serverBaseUrlFlow.asStateFlow()

    private val _certPinFlow = MutableStateFlow(getOptionalCertPin())
    val certPinFlow: StateFlow<String?> = _certPinFlow.asStateFlow()

    fun isRegistered(): Boolean = _identityFlow.value != null

    fun currentIdentity(): StoredIdentity? = _identityFlow.value

    fun currentAuthToken(): String? = _identityFlow.value?.authToken

    fun saveIdentity(identity: StoredIdentity) {
        val encToken = encryptString(identity.authToken)
        val encEdSec = encryptString(identity.ed25519SecretKeyBase64)
        val encXSec = encryptString(identity.x25519SecretKeyBase64)

        prefs.edit()
            .putString(KEY_CODE, identity.code)
            .putString(KEY_ENC_AUTH_TOKEN, encToken)
            .putString(KEY_ED25519_PUB, identity.ed25519PublicKeyBase64)
            .putString(KEY_ENC_ED25519_SEC, encEdSec)
            .putString(KEY_X25519_PUB, identity.x25519PublicKeyBase64)
            .putString(KEY_ENC_X25519_SEC, encXSec)
            .putLong(KEY_CREATED_AT, identity.createdAt)
            .commit()

        _identityFlow.value = identity
    }

    fun clearIdentity() {
        prefs.edit()
            .remove(KEY_CODE)
            .remove(KEY_ENC_AUTH_TOKEN)
            .remove(KEY_ED25519_PUB)
            .remove(KEY_ENC_ED25519_SEC)
            .remove(KEY_X25519_PUB)
            .remove(KEY_ENC_X25519_SEC)
            .remove(KEY_CREATED_AT)
            .commit()

        _identityFlow.value = null
    }

    fun getServerBaseUrl(): String {
        val raw = prefs.getString(KEY_SERVER_BASE_URL, null)
        return raw?.takeIf { it.isNotBlank() } ?: DEFAULT_SERVER_BASE_URL
    }

    fun setServerBaseUrl(url: String) {
        val normalized = url.trim().trimEnd('/')
        prefs.edit().putString(KEY_SERVER_BASE_URL, normalized).commit()
        _serverBaseUrlFlow.value = normalized
    }

    fun getOptionalCertPin(): String? =
        prefs.getString(KEY_OPTIONAL_CERT_PIN, null)?.takeIf { it.isNotBlank() }

    fun setOptionalCertPin(pin: String?) {
        val clean = pin?.trim()?.takeIf { it.isNotEmpty() }
        prefs.edit().apply {
            if (clean == null) remove(KEY_OPTIONAL_CERT_PIN)
            else putString(KEY_OPTIONAL_CERT_PIN, clean)
        }.commit()
        _certPinFlow.value = clean
    }

    private fun loadIdentityOrNull(): StoredIdentity? {
        return try {
            val code = prefs.getString(KEY_CODE, null) ?: return null
            val encToken = prefs.getString(KEY_ENC_AUTH_TOKEN, null) ?: return null
            val edPub = prefs.getString(KEY_ED25519_PUB, null) ?: return null
            val encEdSec = prefs.getString(KEY_ENC_ED25519_SEC, null) ?: return null
            val xPub = prefs.getString(KEY_X25519_PUB, null) ?: return null
            val encXSec = prefs.getString(KEY_ENC_X25519_SEC, null) ?: return null
            val createdAt = prefs.getLong(KEY_CREATED_AT, 0L)

            StoredIdentity(
                code = code,
                authToken = decryptString(encToken),
                ed25519PublicKeyBase64 = edPub,
                ed25519SecretKeyBase64 = decryptString(encEdSec),
                x25519PublicKeyBase64 = xPub,
                x25519SecretKeyBase64 = decryptString(encXSec),
                createdAt = createdAt,
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun encryptString(plaintext: String): String {
        val wrapped = keystoreWrapper.encrypt(plaintext.toByteArray(StandardCharsets.UTF_8))
        return Base64.encodeToString(wrapped, Base64.NO_WRAP)
    }

    private fun decryptString(encoded: String): String {
        val wrapped = Base64.decode(encoded, Base64.NO_WRAP)
        val plain = keystoreWrapper.decrypt(wrapped)
        return String(plain, StandardCharsets.UTF_8)
    }

    companion object {
        const val DEFAULT_SERVER_BASE_URL = "https://kaalk.ir:18443"
        private const val PREFS_NAME = "hamava_secure_identity"

        private const val KEY_CODE = "user_code"
        private const val KEY_ENC_AUTH_TOKEN = "enc_auth_token"
        private const val KEY_ED25519_PUB = "ed25519_pub"
        private const val KEY_ENC_ED25519_SEC = "enc_ed25519_sec"
        private const val KEY_X25519_PUB = "x25519_pub"
        private const val KEY_ENC_X25519_SEC = "enc_x25519_sec"
        private const val KEY_CREATED_AT = "created_at"
        private const val KEY_SERVER_BASE_URL = "server_base_url"
        private const val KEY_OPTIONAL_CERT_PIN = "optional_cert_pin"
    }
}
