// app/src/main/java/com/example/core/data/repository/ContactsRepository.kt
package com.example.core.data.repository

import com.example.core.crypto.PeerPublicKeys
import com.example.core.crypto.SodiumCryptoManager
import com.example.core.data.db.ContactDao
import com.example.core.data.db.ContactEntity
import com.example.core.data.db.ContactRequestDao
import com.example.core.data.db.ContactRequestEntity
import com.example.core.data.prefs.AppPreferences
import com.example.core.model.ContactActionResponse
import com.example.core.model.ContactCodeRequest
import com.example.core.model.PresenceContactPayload
import com.example.core.model.UserCode
import com.example.core.network.ApiResult
import com.example.core.network.RelayApiService
import com.example.core.network.safeApiCall
import com.example.core.util.AvatarStorageHelper
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Syncs contacts, requests, blocks, presence, and peer public keys with RelayServer v1.1.0.
 * Contact local aliases are stored exclusively in Room and NEVER transmitted to the server.
 */
@Singleton
class ContactsRepository @Inject constructor(
    private val apiService: RelayApiService,
    private val contactDao: ContactDao,
    private val requestDao: ContactRequestDao,
    private val cryptoManager: SodiumCryptoManager,
    private val appPreferences: AppPreferences,
    private val moshi: Moshi,
) {
    fun observeAcceptedContacts(): Flow<List<ContactEntity>> = contactDao.observeAcceptedContacts()
    fun observeBlockedContacts(): Flow<List<ContactEntity>> = contactDao.observeBlockedContacts()
    fun observeAllContacts(): Flow<List<ContactEntity>> = contactDao.observeAllContacts()
    fun observeContact(code: String): Flow<ContactEntity?> = contactDao.observeByCode(code)
    fun observeIncomingRequests(): Flow<List<ContactRequestEntity>> = requestDao.observeIncoming()
    fun observeOutgoingRequests(): Flow<List<ContactRequestEntity>> = requestDao.observeOutgoing()

    suspend fun getContact(code: String): ContactEntity? = contactDao.getByCode(code)

    suspend fun setLocalAlias(code: String, alias: String?) {
        val cleanAlias = alias?.trim()?.takeIf { it.isNotEmpty() }
        val existing = contactDao.getByCode(code)
        if (existing != null) {
            contactDao.updateLocalAlias(code, cleanAlias)
        } else {
            contactDao.upsert(ContactEntity(code = code, localAlias = cleanAlias))
        }
    }

    suspend fun updateRemoteProfile(code: String, remoteName: String?, remoteBio: String?) {
        val cleanName = remoteName?.trim()?.take(120)?.takeIf { it.isNotEmpty() }
        val cleanBio = remoteBio?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
        val existing = contactDao.getByCode(code)
        if (existing != null) {
            val resolvedRemoteName = cleanName ?: existing.remoteName
            contactDao.updateRemoteProfile(code, resolvedRemoteName, cleanBio ?: existing.remoteBio)
            if (existing.localAlias.isNullOrBlank() && !resolvedRemoteName.isNullOrBlank()) {
                contactDao.updateLocalAlias(code, resolvedRemoteName)
            }
        } else {
            contactDao.upsert(
                ContactEntity(
                    code = code,
                    localAlias = cleanName,
                    remoteName = cleanName,
                    remoteBio = cleanBio,
                ),
            )
        }
    }

    suspend fun updateRemoteAvatar(code: String, newAvatarPath: String?, deleteOldIfReplaced: Boolean = true) {
        val cleanPath = newAvatarPath?.takeIf { it.isNotBlank() }
        val existing = contactDao.getByCode(code)
        val oldPath = existing?.remoteAvatarPath
        if (deleteOldIfReplaced && !oldPath.isNullOrBlank() && oldPath != cleanPath) {
            AvatarStorageHelper.deleteAvatar(oldPath)
        }
        if (existing != null) {
            contactDao.updateRemoteAvatar(code, cleanPath)
        } else {
            contactDao.upsert(
                ContactEntity(code = code, remoteAvatarPath = cleanPath),
            )
        }
    }

    suspend fun refreshContactsAndRequests(): ApiResult<Unit> = withContext(Dispatchers.IO) {
        val contactsRes = safeApiCall(moshi) { apiService.getContacts() }
        val blockedRes = safeApiCall(moshi) { apiService.getBlockedContacts() }
        val requestsRes = safeApiCall(moshi) { apiService.getContactRequests() }

        if (contactsRes is ApiResult.Success) {
            val merged = contactsRes.data.contacts.map { dto ->
                val canonical = UserCode.normalize(dto.code).ifEmpty { dto.code.trim().uppercase() }
                val existing = contactDao.getByCode(canonical)
                ContactEntity(
                    code = canonical,
                    localAlias = existing?.localAlias,
                    isOnline = dto.online,
                    lastSeen = dto.lastSeen,
                    acceptedAt = dto.acceptedAt,
                    isBlocked = false,
                    ed25519PublicKey = existing?.ed25519PublicKey,
                    x25519PublicKey = existing?.x25519PublicKey,
                    keysUpdatedAt = existing?.keysUpdatedAt ?: 0L,
                    remoteName = existing?.remoteName,
                    remoteBio = existing?.remoteBio,
                    remoteAvatarPath = existing?.remoteAvatarPath,
                )
            }
            contactDao.upsertAll(merged)
        }

        if (blockedRes is ApiResult.Success) {
            val blockedEntities = blockedRes.data.blocked.map { dto ->
                val canonical = UserCode.normalize(dto.code).ifEmpty { dto.code.trim().uppercase() }
                val existing = contactDao.getByCode(canonical)
                (existing ?: ContactEntity(code = canonical)).copy(
                    isBlocked = true,
                    isOnline = false,
                )
            }
            contactDao.upsertAll(blockedEntities)
        }

        if (requestsRes is ApiResult.Success) {
            val existingIncoming = mutableMapOf<String, ContactRequestEntity>()
            requestsRes.data.incoming.forEach { dto ->
                val canonical = UserCode.normalize(dto.code).ifEmpty { dto.code.trim().uppercase() }
                requestDao.getByCode(canonical)?.let { existingIncoming[canonical] = it }
            }
            requestDao.clearByDirection(DIRECTION_INCOMING)
            requestDao.clearByDirection(DIRECTION_OUTGOING)
            val incoming = requestsRes.data.incoming.map { dto ->
                val canonical = UserCode.normalize(dto.code).ifEmpty { dto.code.trim().uppercase() }
                val prev = existingIncoming[canonical]
                ContactRequestEntity(
                    code = canonical,
                    direction = DIRECTION_INCOMING,
                    createdAt = dto.createdAt,
                    senderName = dto.senderName?.takeIf { it.isNotBlank() } ?: prev?.senderName,
                    senderBio = dto.senderBio?.takeIf { it.isNotBlank() } ?: prev?.senderBio,
                    senderAvatarPath = prev?.senderAvatarPath,
                )
            }
            val outgoing = requestsRes.data.outgoing.map { dto ->
                val canonical = UserCode.normalize(dto.code).ifEmpty { dto.code.trim().uppercase() }
                ContactRequestEntity(
                    code = canonical,
                    direction = DIRECTION_OUTGOING,
                    createdAt = dto.createdAt,
                    senderName = dto.senderName?.takeIf { it.isNotBlank() },
                    senderBio = dto.senderBio?.takeIf { it.isNotBlank() },
                )
            }
            requestDao.upsertAll(incoming + outgoing)
        }

        when {
            contactsRes is ApiResult.HttpError -> contactsRes
            contactsRes is ApiResult.NetworkError -> contactsRes
            requestsRes is ApiResult.HttpError -> requestsRes
            requestsRes is ApiResult.NetworkError -> requestsRes
            else -> ApiResult.Success(Unit, 200)
        }
    }

    suspend fun sendContactRequest(rawCode: String): ApiResult<ContactActionResponse> =
        withContext(Dispatchers.IO) {
            val code = UserCode.normalize(rawCode)
            if (!UserCode.isValid(code)) {
                return@withContext ApiResult.HttpError(400, "invalid_code")
            }
            val settings = runCatching { appPreferences.settingsFlow.first() }.getOrNull()
            val myName = settings?.fullName?.trim()?.take(120)?.takeIf { it.isNotEmpty() }
            val myBio = settings?.bio?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
            val initialResult = safeApiCall(moshi) {
                apiService.requestContact(
                    ContactCodeRequest(
                        code = code,
                        senderName = myName,
                        senderBio = myBio,
                    ),
                )
            }
            val shouldFallbackCodeOnly =
                initialResult is ApiResult.HttpError &&
                    (myName != null || myBio != null) &&
                    (
                        initialResult.errorCode in STRICT_JSON_ERROR_CODES ||
                            (initialResult.statusCode == 400 || initialResult.statusCode == 422) &&
                            initialResult.errorCode in GENERIC_BAD_REQUEST_CODES
                        )
            val result = if (shouldFallbackCodeOnly) {
                // Compatibility fallback for RelayServer v1.1.0 before it accepts sender_name/sender_bio.
                // Once RelayServer is updated to allow those optional fields, the first call succeeds.
                safeApiCall(moshi) {
                    apiService.requestContact(ContactCodeRequest(code = code))
                }
            } else {
                initialResult
            }
            if (result is ApiResult.Success) {
                if (result.data.status == "already_contacts") {
                    refreshContactsAndRequests()
                } else {
                    requestDao.upsert(
                        ContactRequestEntity(code, DIRECTION_OUTGOING, System.currentTimeMillis()),
                    )
                }
            }
            result
        }

    suspend fun acceptContactRequest(code: String): ApiResult<ContactActionResponse> =
        withContext(Dispatchers.IO) {
            val reqBeforeAccept = requestDao.getByCode(code)
            val result = safeApiCall(moshi) { apiService.acceptContact(ContactCodeRequest(code)) }
            if (result is ApiResult.Success) {
                requestDao.deleteByCode(code)
                if (reqBeforeAccept?.senderName != null || reqBeforeAccept?.senderBio != null) {
                    updateRemoteProfile(code, reqBeforeAccept.senderName, reqBeforeAccept.senderBio)
                }
                if (!reqBeforeAccept?.senderAvatarPath.isNullOrBlank()) {
                    updateRemoteAvatar(code, reqBeforeAccept?.senderAvatarPath, deleteOldIfReplaced = false)
                }
                refreshContactsAndRequests()
                fetchAndCachePeerKeys(code)
            }
            result
        }

    suspend fun rejectContactRequest(code: String): ApiResult<ContactActionResponse> =
        withContext(Dispatchers.IO) {
            val result = safeApiCall(moshi) { apiService.rejectContact(ContactCodeRequest(code)) }
            if (result is ApiResult.Success) {
                requestDao.deleteByCode(code)
            }
            result
        }

    suspend fun deleteContact(code: String): ApiResult<ContactActionResponse> =
        withContext(Dispatchers.IO) {
            val existingAvatar = contactDao.getByCode(code)?.remoteAvatarPath
            val result = safeApiCall(moshi) { apiService.deleteContact(code) }
            if (result is ApiResult.Success) {
                AvatarStorageHelper.deleteAvatar(existingAvatar)
                contactDao.deleteByCode(code)
            }
            result
        }

    suspend fun blockContact(code: String): ApiResult<ContactActionResponse> =
        withContext(Dispatchers.IO) {
            val result = safeApiCall(moshi) { apiService.blockContact(ContactCodeRequest(code)) }
            if (result is ApiResult.Success) {
                val existing = contactDao.getByCode(code)
                contactDao.upsert(
                    (existing ?: ContactEntity(code = code)).copy(isBlocked = true, isOnline = false),
                )
                requestDao.deleteByCode(code)
            }
            result
        }

    suspend fun unblockContact(code: String): ApiResult<ContactActionResponse> =
        withContext(Dispatchers.IO) {
            val result = safeApiCall(moshi) { apiService.unblockContact(code) }
            if (result is ApiResult.Success) {
                contactDao.updateBlocked(code, false)
                refreshContactsAndRequests()
            }
            result
        }

    suspend fun applyPresenceSnapshot(contacts: List<PresenceContactPayload>) {
        contacts.forEach { payload ->
            val canonical = UserCode.normalize(payload.code).ifEmpty { payload.code.trim().uppercase() }
            val existing = contactDao.getByCode(canonical)
            if (existing != null) {
                contactDao.updatePresence(canonical, payload.online, payload.lastSeen)
            } else {
                contactDao.upsert(
                    ContactEntity(
                        code = canonical,
                        isOnline = payload.online,
                        lastSeen = payload.lastSeen,
                    ),
                )
            }
        }
    }

    suspend fun applyPresenceUpdate(code: String, online: Boolean, ts: Long) {
        val canonical = UserCode.normalize(code).ifEmpty { code.trim().uppercase() }
        val existing = contactDao.getByCode(canonical)
        val lastSeen = if (online) existing?.lastSeen ?: ts else ts
        if (existing != null) {
            contactDao.updatePresence(canonical, online, lastSeen)
        } else {
            contactDao.upsert(ContactEntity(code = canonical, isOnline = online, lastSeen = lastSeen))
        }
    }

    suspend fun handleIncomingContactRequest(
        from: String,
        ts: Long,
        senderName: String? = null,
        senderBio: String? = null,
    ) {
        val canonical = UserCode.normalize(from).ifEmpty { from.trim().uppercase() }
        val existing = requestDao.getByCode(canonical)
        requestDao.upsert(
            ContactRequestEntity(
                code = canonical,
                direction = DIRECTION_INCOMING,
                createdAt = ts,
                senderName = senderName?.trim()?.takeIf { it.isNotEmpty() } ?: existing?.senderName,
                senderBio = senderBio?.trim()?.takeIf { it.isNotEmpty() } ?: existing?.senderBio,
                senderAvatarPath = existing?.senderAvatarPath,
            ),
        )
    }

    suspend fun handleContactAccepted(code: String, online: Boolean, ts: Long) {
        val canonical = UserCode.normalize(code).ifEmpty { code.trim().uppercase() }
        requestDao.deleteByCode(canonical)
        val existing = contactDao.getByCode(canonical)
        contactDao.upsert(
            (existing ?: ContactEntity(code = canonical)).copy(
                isOnline = online,
                acceptedAt = ts,
                isBlocked = false,
            ),
        )
        fetchAndCachePeerKeys(canonical)
    }

    suspend fun getOrFetchPeerPublicKeys(code: String): ApiResult<PeerPublicKeys> =
        withContext(Dispatchers.IO) {
            val cached = contactDao.getByCode(code)
            if (cached?.ed25519PublicKey != null && cached.x25519PublicKey != null) {
                return@withContext ApiResult.Success(
                    PeerPublicKeys(
                        code = code,
                        ed25519PublicKey = cryptoManager.decodeBase64(cached.ed25519PublicKey),
                        x25519PublicKey = cryptoManager.decodeBase64(cached.x25519PublicKey),
                    ),
                    200,
                )
            }
            fetchAndCachePeerKeys(code)
        }

    suspend fun fetchAndCachePeerKeys(code: String): ApiResult<PeerPublicKeys> =
        withContext(Dispatchers.IO) {
            when (val result = safeApiCall(moshi) { apiService.getUserKeys(code) }) {
                is ApiResult.Success -> {
                    val data = result.data
                    val existing = contactDao.getByCode(code)
                    if (existing != null) {
                        contactDao.updatePublicKeys(
                            code = code,
                            ed25519Pub = data.ed25519PublicKey,
                            x25519Pub = data.x25519PublicKey,
                            updatedAt = System.currentTimeMillis(),
                        )
                    } else {
                        contactDao.upsert(
                            ContactEntity(
                                code = code,
                                ed25519PublicKey = data.ed25519PublicKey,
                                x25519PublicKey = data.x25519PublicKey,
                                keysUpdatedAt = System.currentTimeMillis(),
                            ),
                        )
                    }
                    ApiResult.Success(
                        PeerPublicKeys(
                            code = data.code,
                            ed25519PublicKey = cryptoManager.decodeBase64(data.ed25519PublicKey),
                            x25519PublicKey = cryptoManager.decodeBase64(data.x25519PublicKey),
                        ),
                        result.statusCode,
                    )
                }
                is ApiResult.HttpError -> result
                is ApiResult.NetworkError -> result
            }
        }

    companion object {
        const val DIRECTION_INCOMING = "incoming"
        const val DIRECTION_OUTGOING = "outgoing"
        private val STRICT_JSON_ERROR_CODES = setOf(
            "invalid_json",
            "unknown_field",
            "invalid_body",
            "bad_request",
        )
        private val GENERIC_BAD_REQUEST_CODES = setOf("http_400", "http_422")
    }
}
