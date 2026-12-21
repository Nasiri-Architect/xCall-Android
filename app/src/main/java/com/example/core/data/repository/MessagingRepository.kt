// app/src/main/java/com/example/core/data/repository/MessagingRepository.kt
package com.example.core.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.core.crypto.CryptoResult
import com.example.core.crypto.MessageEnvelope
import com.example.core.crypto.SecureIdentityStore
import com.example.core.crypto.SodiumCryptoManager
import com.example.core.data.db.MessageDao
import com.example.core.data.db.MessageEntity
import com.example.core.data.db.OutboxDao
import com.example.core.data.db.PendingEventAckEntity
import com.example.core.data.db.PendingOutboxEntity
import com.example.core.data.prefs.AppPreferences
import com.example.core.model.WsClientFrame
import com.example.core.model.WsServerFrame
import com.example.core.network.ApiResult
import com.example.core.network.BlobTransferClient
import com.example.core.service.WebSocketSession
import com.example.core.util.AvatarStorageHelper
import com.example.core.util.MediaStorageHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SendMessageResult {
    data class Queued(val clientMsgId: String, val localId: Long) : SendMessageResult
    data class SentToSocket(val clientMsgId: String, val localId: Long) : SendMessageResult
    data class Failed(val errorCode: String) : SendMessageResult
}

sealed interface IncomingMessageOutcome {
    data object Ignored : IncomingMessageOutcome
    data class SavedChatMessage(val message: MessageEntity) : IncomingMessageOutcome
    data class ControlEnvelope(
        val senderCode: String,
        val envelope: MessageEnvelope,
        val blobId: String?,
        val ts: Long,
    ) : IncomingMessageOutcome
}

@Singleton
class MessagingRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val messageDao: MessageDao,
    private val outboxDao: OutboxDao,
    private val contactsRepository: ContactsRepository,
    private val identityStore: SecureIdentityStore,
    private val cryptoManager: SodiumCryptoManager,
    private val blobTransferClient: BlobTransferClient,
    private val wsSession: WebSocketSession,
    private val appPreferences: AppPreferences,
) {
    private val decryptedMediaDir: File by lazy {
        File(context.filesDir, DECRYPTED_MEDIA_DIR).apply { mkdirs() }
    }

    @Volatile
    var activeChatPeer: String? = null

    private val _uploadProgressByLocalId = MutableStateFlow<Map<Long, Float>>(emptyMap())
    val uploadProgressByLocalId: StateFlow<Map<Long, Float>> = _uploadProgressByLocalId.asStateFlow()

    fun observeConversation(peerCode: String): Flow<List<MessageEntity>> =
        messageDao.observeConversation(peerCode)

    fun observeVoiceMessages(): Flow<List<MessageEntity>> =
        messageDao.observeVoiceMessages()

    fun observeLastMessagesPerPeer(): Flow<List<MessageEntity>> =
        messageDao.observeLastMessagesPerPeer()

    fun observeTotalUnreadCount(): Flow<Int> = messageDao.observeTotalUnreadCount()

    fun observeUnreadCountsPerPeer(): Flow<Map<String, Int>> = flow {
        messageDao.observeUnreadCountsPerPeer().collect { rows ->
            emit(rows.associate { it.peerCode to it.unreadCount })
        }
    }

    suspend fun getUnreadCountForPeer(peerCode: String): Int =
        runCatching { messageDao.observeUnreadCountForPeer(peerCode).first() }.getOrDefault(1)

    fun observePendingOutboxCount(): Flow<Int> = outboxDao.observePendingCount()

    suspend fun markConversationRead(peerCode: String) {
        messageDao.markConversationRead(peerCode)
    }

    suspend fun deleteConversation(peerCode: String) = withContext(Dispatchers.IO) {
        val list = messageDao.observeConversation(peerCode).first()
        list.forEach { msg ->
            MediaStorageHelper.secureDeleteFile(msg.localFilePath)
            MediaStorageHelper.secureDeleteFile(msg.localEncryptedBlobPath)
        }
        messageDao.deleteConversation(peerCode)
    }

    suspend fun deleteMessageCompletely(localId: Long, forEveryone: Boolean) = withContext(Dispatchers.IO) {
        val msg = messageDao.getByLocalId(localId) ?: return@withContext
        MediaStorageHelper.secureDeleteFile(msg.localFilePath)
        MediaStorageHelper.secureDeleteFile(msg.localEncryptedBlobPath)
        messageDao.deleteByLocalId(localId)
        outboxDao.removeMessage(msg.clientMsgId)

        if (forEveryone && msg.direction == MessageEntity.DIR_OUTGOING) {
            val targetId = msg.serverMsgId ?: msg.clientMsgId
            val control = MessageEnvelope(
                version = 1,
                kind = MessageEntity.KIND_TEXT,
                action = MessageEnvelope.ACTION_DELETE,
                targetMsgId = targetId,
            )
            runCatching {
                sendControlEnvelope(msg.peerCode, control, MessageEntity.KIND_TEXT, null)
            }
        }
    }

    suspend fun editMessage(localId: Long, newText: String): Result<Unit> = withContext(Dispatchers.IO) {
        val clean = newText.trim()
        if (clean.isEmpty()) return@withContext Result.failure(IllegalArgumentException("empty_message"))
        val msg = messageDao.getByLocalId(localId)
            ?: return@withContext Result.failure(IllegalStateException("message_not_found"))
        val now = System.currentTimeMillis()
        messageDao.updateEditedText(localId, clean, now)

        val targetId = msg.serverMsgId ?: msg.clientMsgId
        val control = MessageEnvelope(
            version = 1,
            kind = MessageEntity.KIND_TEXT,
            text = clean,
            action = MessageEnvelope.ACTION_EDIT,
            targetMsgId = targetId,
            editedAt = now,
        )
        sendControlEnvelope(msg.peerCode, control, MessageEntity.KIND_TEXT, null)
        Result.success(Unit)
    }

    suspend fun sendControlEnvelope(
        recipientCode: String,
        envelope: MessageEnvelope,
        wireKind: String,
        blobId: String?,
    ): Boolean = withContext(Dispatchers.IO) {
        val identity = identityStore.currentIdentity() ?: return@withContext false
        val peerKeys = when (val res = contactsRepository.getOrFetchPeerPublicKeys(recipientCode)) {
            is ApiResult.Success -> res.data
            else -> return@withContext false
        }
        val ciphertext = when (
            val enc = cryptoManager.encryptMessageEnvelope(
                senderIdentity = identity,
                senderCode = identity.code,
                recipientCode = recipientCode,
                recipientPublicKeys = peerKeys,
                envelope = envelope,
                blobId = blobId,
            )
        ) {
            is CryptoResult.Success -> enc.value
            is CryptoResult.Failure -> return@withContext false
        }

        val clientMsgId = generateClientMsgId()
        val now = System.currentTimeMillis()
        outboxDao.enqueueMessage(
            PendingOutboxEntity(
                clientMsgId = clientMsgId,
                recipientCode = recipientCode,
                kind = wireKind,
                ciphertext = ciphertext,
                blobId = blobId,
                createdAt = now,
                updatedAt = now,
            ),
        )
        wsSession.send(
            WsClientFrame.MessageSend(
                clientMsgId = clientMsgId,
                to = recipientCode,
                kind = wireKind,
                ciphertext = ciphertext,
                blobId = blobId,
            ),
        )
    }

    suspend fun sendTextMessage(recipientCode: String, text: String): SendMessageResult =
        withContext(Dispatchers.IO) {
            val cleanText = text.trim()
            if (cleanText.isEmpty()) return@withContext SendMessageResult.Failed("empty_message")

            val identity = identityStore.currentIdentity()
                ?: return@withContext SendMessageResult.Failed("not_registered")

            val peerKeysResult = contactsRepository.getOrFetchPeerPublicKeys(recipientCode)
            val peerKeys = when (peerKeysResult) {
                is ApiResult.Success -> peerKeysResult.data
                is ApiResult.HttpError -> return@withContext SendMessageResult.Failed(peerKeysResult.errorCode)
                is ApiResult.NetworkError -> return@withContext SendMessageResult.Failed("peer_keys_unavailable")
            }

            val envelope = MessageEnvelope(
                version = 1,
                kind = MessageEntity.KIND_TEXT,
                text = cleanText,
            )

            val encryptedResult = cryptoManager.encryptMessageEnvelope(
                senderIdentity = identity,
                senderCode = identity.code,
                recipientCode = recipientCode,
                recipientPublicKeys = peerKeys,
                envelope = envelope,
                blobId = null,
            )
            val ciphertext = when (encryptedResult) {
                is CryptoResult.Success -> encryptedResult.value
                is CryptoResult.Failure -> return@withContext SendMessageResult.Failed(encryptedResult.reason)
            }

            val now = System.currentTimeMillis()
            val clientMsgId = generateClientMsgId()

            val localId = messageDao.insert(
                MessageEntity(
                    clientMsgId = clientMsgId,
                    peerCode = recipientCode,
                    direction = MessageEntity.DIR_OUTGOING,
                    kind = MessageEntity.KIND_TEXT,
                    status = MessageEntity.STATUS_QUEUED,
                    text = cleanText,
                    timestamp = now,
                    isRead = true,
                ),
            )

            outboxDao.enqueueMessage(
                PendingOutboxEntity(
                    clientMsgId = clientMsgId,
                    recipientCode = recipientCode,
                    kind = MessageEntity.KIND_TEXT,
                    ciphertext = ciphertext,
                    blobId = null,
                    createdAt = now,
                    updatedAt = now,
                ),
            )

            val sent = wsSession.send(
                WsClientFrame.MessageSend(
                    clientMsgId = clientMsgId,
                    to = recipientCode,
                    kind = MessageEntity.KIND_TEXT,
                    ciphertext = ciphertext,
                ),
            )
            if (sent) {
                SendMessageResult.SentToSocket(clientMsgId, localId)
            } else {
                SendMessageResult.Queued(clientMsgId, localId)
            }
        }

    suspend fun sendVoiceMessage(
        recipientCode: String,
        oggFile: File,
        durationMs: Long,
        caption: String? = null,
    ): SendMessageResult = withContext(Dispatchers.IO) {
        if (!oggFile.exists() || oggFile.length() == 0L) {
            return@withContext SendMessageResult.Failed("empty_voice_file")
        }
        val storedLocalCopy = File(decryptedMediaDir, "voice_${System.currentTimeMillis()}.ogg")
        oggFile.copyTo(storedLocalCopy, overwrite = true)

        uploadAndSendBlobMessage(
            recipientCode = recipientCode,
            kind = MessageEntity.KIND_VOICE,
            blobKind = BlobTransferClient.BlobKind.VOICE,
            mimeType = "audio/ogg; codecs=opus",
            fileName = storedLocalCopy.name,
            durationMs = durationMs,
            caption = caption,
            localPreviewFile = storedLocalCopy,
        )
    }

    suspend fun sendFileOrImageFromUri(
        recipientCode: String,
        uri: Uri,
        caption: String? = null,
    ): SendMessageResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val rawMime = resolver.getType(uri)
        val fileName = resolveDisplayName(uri) ?: "file_${System.currentTimeMillis()}"
        val mimeType = MediaStorageHelper.resolveMimeType(fileName, rawMime).let {
            if (it == "*/*") "application/octet-stream" else it
        }

        val safeExt = fileName.substringAfterLast('.', "").take(8)
        val localName = if (safeExt.isNotEmpty()) {
            "media_${System.currentTimeMillis()}.$safeExt"
        } else {
            "media_${System.currentTimeMillis()}"
        }
        val storedLocalCopy = File(decryptedMediaDir, localName)

        val copiedBytes = try {
            resolver.openInputStream(uri)?.use { input ->
                var total = 0L
                val buffer = ByteArray(64 * 1024)
                storedLocalCopy.outputStream().use { out ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read.toLong()
                        if (total > SodiumCryptoManager.MAX_BLOB_PLAINTEXT_BYTES) {
                            storedLocalCopy.delete()
                            return@withContext SendMessageResult.Failed("blob_too_large")
                        }
                        out.write(buffer, 0, read)
                    }
                    out.flush()
                }
                total
            } ?: return@withContext SendMessageResult.Failed("cannot_open_file")
        } catch (_: Throwable) {
            storedLocalCopy.delete()
            return@withContext SendMessageResult.Failed("cannot_read_file")
        }

        if (copiedBytes <= 0L) {
            storedLocalCopy.delete()
            return@withContext SendMessageResult.Failed("empty_blob")
        }

        uploadAndSendBlobMessage(
            recipientCode = recipientCode,
            kind = MessageEntity.KIND_FILE,
            blobKind = BlobTransferClient.BlobKind.FILE,
            mimeType = mimeType,
            fileName = fileName,
            durationMs = null,
            caption = caption,
            localPreviewFile = storedLocalCopy,
        )
    }

    /**
     * Inserts the media message immediately into the chat so the user sees the image/file
     * with a live Telegram/WhatsApp-style donut upload progress indicator while encrypting & uploading.
     */
    private suspend fun uploadAndSendBlobMessage(
        recipientCode: String,
        kind: String,
        blobKind: BlobTransferClient.BlobKind,
        mimeType: String,
        fileName: String,
        durationMs: Long?,
        caption: String?,
        localPreviewFile: File,
    ): SendMessageResult {
        val identity = identityStore.currentIdentity()
            ?: return SendMessageResult.Failed("not_registered")

        val now = System.currentTimeMillis()
        val clientMsgId = generateClientMsgId()
        val cleanCaption = caption?.trim()?.takeIf { it.isNotEmpty() }
        val fileSizeBytes = localPreviewFile.length()

        val localId = messageDao.insert(
            MessageEntity(
                clientMsgId = clientMsgId,
                peerCode = recipientCode,
                direction = MessageEntity.DIR_OUTGOING,
                kind = kind,
                status = MessageEntity.STATUS_QUEUED,
                text = cleanCaption,
                mimeType = mimeType,
                fileName = fileName,
                sizeBytes = fileSizeBytes,
                durationMs = durationMs,
                localFilePath = localPreviewFile.absolutePath,
                blobState = MessageEntity.BLOB_PENDING_UPLOAD,
                timestamp = now,
                isRead = true,
            ),
        )
        setUploadProgress(localId, 0.02f)

        val peerKeys = when (val result = contactsRepository.getOrFetchPeerPublicKeys(recipientCode)) {
            is ApiResult.Success -> result.data
            is ApiResult.HttpError -> {
                clearUploadProgress(localId)
                messageDao.updateStatus(clientMsgId, MessageEntity.STATUS_FAILED, result.errorCode)
                return SendMessageResult.Failed(result.errorCode)
            }
            is ApiResult.NetworkError -> {
                clearUploadProgress(localId)
                messageDao.updateStatus(clientMsgId, MessageEntity.STATUS_FAILED, "peer_keys_unavailable")
                return SendMessageResult.Failed("peer_keys_unavailable")
            }
        }

        val tempEncryptedFile = File(context.cacheDir, "upload_${clientMsgId}.enc")
        val encryptedBlob = when (val result = cryptoManager.encryptBlobFile(localPreviewFile, tempEncryptedFile)) {
            is CryptoResult.Success -> result.value
            is CryptoResult.Failure -> {
                tempEncryptedFile.delete()
                clearUploadProgress(localId)
                messageDao.updateStatus(clientMsgId, MessageEntity.STATUS_FAILED, result.reason)
                return SendMessageResult.Failed(result.reason)
            }
        }

        val uploadResponse = try {
            when (
                val uploadResult = blobTransferClient.uploadEncryptedBlobFile(
                    recipientCode = recipientCode,
                    kind = blobKind,
                    encryptedFile = tempEncryptedFile,
                    onProgress = { written, total ->
                        val fraction = if (total > 0L) (written.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 1f
                        setUploadProgress(localId, fraction.coerceIn(0.03f, 0.99f))
                    },
                )
            ) {
                is ApiResult.Success -> uploadResult.data
                is ApiResult.HttpError -> {
                    clearUploadProgress(localId)
                    messageDao.updateStatus(clientMsgId, MessageEntity.STATUS_FAILED, uploadResult.errorCode)
                    return SendMessageResult.Failed(uploadResult.errorCode)
                }
                is ApiResult.NetworkError -> {
                    clearUploadProgress(localId)
                    messageDao.updateStatus(clientMsgId, MessageEntity.STATUS_FAILED, "blob_upload_network_error")
                    return SendMessageResult.Failed("blob_upload_network_error")
                }
            }
        } finally {
            runCatching { tempEncryptedFile.delete() }
        }

        val envelope = MessageEnvelope(
            version = 1,
            kind = kind,
            text = cleanCaption,
            blobKey = encryptedBlob.keyBase64,
            blobNonce = encryptedBlob.nonceBase64,
            mimeType = mimeType,
            fileName = fileName,
            sizeBytes = encryptedBlob.originalSizeBytes,
            durationMs = durationMs,
        )

        val ciphertext = when (
            val encResult = cryptoManager.encryptMessageEnvelope(
                senderIdentity = identity,
                senderCode = identity.code,
                recipientCode = recipientCode,
                recipientPublicKeys = peerKeys,
                envelope = envelope,
                blobId = uploadResponse.blobId,
            )
        ) {
            is CryptoResult.Success -> encResult.value
            is CryptoResult.Failure -> {
                clearUploadProgress(localId)
                messageDao.updateStatus(clientMsgId, MessageEntity.STATUS_FAILED, encResult.reason)
                return SendMessageResult.Failed(encResult.reason)
            }
        }

        messageDao.updateBlobPaths(
            localId = localId,
            encryptedPath = null,
            decryptedPath = localPreviewFile.absolutePath,
            blobState = MessageEntity.BLOB_UPLOADED,
            errorCode = null,
        )
        clearUploadProgress(localId)

        outboxDao.enqueueMessage(
            PendingOutboxEntity(
                clientMsgId = clientMsgId,
                recipientCode = recipientCode,
                kind = kind,
                ciphertext = ciphertext,
                blobId = uploadResponse.blobId,
                createdAt = now,
                updatedAt = now,
            ),
        )

        val sent = wsSession.send(
            WsClientFrame.MessageSend(
                clientMsgId = clientMsgId,
                to = recipientCode,
                kind = kind,
                ciphertext = ciphertext,
                blobId = uploadResponse.blobId,
            ),
        )
        return if (sent) {
            SendMessageResult.SentToSocket(clientMsgId, localId)
        } else {
            SendMessageResult.Queued(clientMsgId, localId)
        }
    }

    suspend fun handleIncomingMessage(frame: WsServerFrame.MessageReceive): IncomingMessageOutcome =
        withContext(Dispatchers.IO) {
            val identity = identityStore.currentIdentity() ?: return@withContext IncomingMessageOutcome.Ignored

            val existing = messageDao.getByServerMsgId(frame.msgId)
            if (existing != null) {
                sendOrQueueMessageAck(frame.msgId)
                return@withContext IncomingMessageOutcome.Ignored
            }

            val peerKeysResult = contactsRepository.getOrFetchPeerPublicKeys(frame.from)
            val envelopeResult = when (peerKeysResult) {
                is ApiResult.Success -> cryptoManager.decryptMessageEnvelope(
                    recipientIdentity = identity,
                    senderCode = frame.from,
                    recipientCode = identity.code,
                    senderPublicKeys = peerKeysResult.data,
                    kind = frame.kind,
                    blobId = frame.blobId,
                    wireCiphertextBase64 = frame.ciphertext,
                )
                is ApiResult.HttpError -> CryptoResult.Failure("peer_keys_${peerKeysResult.errorCode}")
                is ApiResult.NetworkError -> CryptoResult.Failure("peer_keys_unavailable")
            }

            if (envelopeResult is CryptoResult.Success) {
                val env = envelopeResult.value
                val action = env.action
                if (!action.isNullOrBlank()) {
                    sendOrQueueMessageAck(frame.msgId)
                    when (action) {
                        MessageEnvelope.ACTION_EDIT -> {
                            val target = env.targetMsgId
                            val newText = env.text
                            if (!target.isNullOrBlank() && !newText.isNullOrBlank()) {
                                messageDao.updateEditedTextByWireId(
                                    targetId = target,
                                    newText = newText,
                                    editedAt = env.editedAt ?: System.currentTimeMillis(),
                                )
                            }
                            return@withContext IncomingMessageOutcome.Ignored
                        }
                        MessageEnvelope.ACTION_DELETE -> {
                            val target = env.targetMsgId
                            if (!target.isNullOrBlank()) {
                                messageDao.getByAnyWireId(target)?.let { old ->
                                    MediaStorageHelper.secureDeleteFile(old.localFilePath)
                                    MediaStorageHelper.secureDeleteFile(old.localEncryptedBlobPath)
                                    messageDao.deleteByLocalId(old.localId)
                                }
                            }
                            return@withContext IncomingMessageOutcome.Ignored
                        }
                        MessageEnvelope.ACTION_PROFILE_SHARE -> {
                            contactsRepository.updateRemoteProfile(
                                code = frame.from,
                                remoteName = env.profileName,
                                remoteBio = env.profileBio,
                            )
                            handleIncomingProfileAvatar(frame, env)
                            return@withContext IncomingMessageOutcome.Ignored
                        }
                        else -> {
                            return@withContext IncomingMessageOutcome.ControlEnvelope(
                                senderCode = frame.from,
                                envelope = env,
                                blobId = frame.blobId,
                                ts = frame.ts,
                            )
                        }
                    }
                }
            }

            val isViewingSender = activeChatPeer == frame.from
            val messageEntity = when (envelopeResult) {
                is CryptoResult.Success -> {
                    val env = envelopeResult.value
                    MessageEntity(
                        clientMsgId = "in-${frame.msgId}",
                        serverMsgId = frame.msgId,
                        peerCode = frame.from,
                        direction = MessageEntity.DIR_INCOMING,
                        kind = frame.kind,
                        status = MessageEntity.STATUS_DELIVERED,
                        text = env.text,
                        blobId = frame.blobId,
                        blobKey = env.blobKey,
                        blobNonce = env.blobNonce,
                        mimeType = env.mimeType,
                        fileName = env.fileName,
                        sizeBytes = env.sizeBytes,
                        durationMs = env.durationMs,
                        blobState = if (!frame.blobId.isNullOrBlank()) {
                            MessageEntity.BLOB_PENDING_DOWNLOAD
                        } else {
                            MessageEntity.BLOB_NONE
                        },
                        timestamp = if (frame.ts > 0L) frame.ts else System.currentTimeMillis(),
                        isRead = isViewingSender,
                    )
                }
                is CryptoResult.Failure -> {
                    MessageEntity(
                        clientMsgId = "in-${frame.msgId}",
                        serverMsgId = frame.msgId,
                        peerCode = frame.from,
                        direction = MessageEntity.DIR_INCOMING,
                        kind = frame.kind,
                        status = MessageEntity.STATUS_FAILED,
                        blobId = frame.blobId,
                        blobState = MessageEntity.BLOB_NONE,
                        errorCode = envelopeResult.reason,
                        timestamp = if (frame.ts > 0L) frame.ts else System.currentTimeMillis(),
                        isRead = isViewingSender,
                    )
                }
            }

            val insertedId = messageDao.insert(messageEntity)
            sendOrQueueMessageAck(frame.msgId)

            val saved = messageEntity.copy(localId = insertedId)
            val autoDownloadVoice = runCatching { appPreferences.settingsFlow.first().autoDownloadVoice }
                .getOrDefault(true)
            val isImage = MediaStorageHelper.isImageMedia(saved.mimeType, saved.fileName)
            if ((autoDownloadVoice && saved.kind == MessageEntity.KIND_VOICE || isImage) &&
                saved.blobId != null &&
                saved.blobKey != null &&
                saved.blobNonce != null
            ) {
                downloadAndDecryptBlob(saved.localId)
            }
            IncomingMessageOutcome.SavedChatMessage(saved)
        }

    suspend fun downloadAndDecryptBlob(localId: Long): CryptoResult<File> = withContext(Dispatchers.IO) {
        val message = messageDao.getByLocalId(localId)
            ?: return@withContext CryptoResult.Failure("message_not_found")

        val existingDecrypted = message.localFilePath?.let { File(it) }
        if (existingDecrypted != null && existingDecrypted.exists() && existingDecrypted.length() > 0L) {
            return@withContext CryptoResult.Success(existingDecrypted)
        }

        val blobId = message.blobId ?: return@withContext CryptoResult.Failure("missing_blob_id")
        val blobKey = message.blobKey ?: return@withContext CryptoResult.Failure("missing_blob_key")
        val blobNonce = message.blobNonce ?: return@withContext CryptoResult.Failure("missing_blob_nonce")

        val encryptedFile: File = message.localEncryptedBlobPath
            ?.let { File(it) }
            ?.takeIf { it.exists() && it.length() > 0L }
            ?: run {
                when (val dl = blobTransferClient.downloadEncryptedBlobToDisk(blobId)) {
                    is ApiResult.Success -> {
                        val file = dl.data.localEncryptedFile
                        messageDao.updateBlobPaths(
                            localId = localId,
                            encryptedPath = file.absolutePath,
                            decryptedPath = null,
                            blobState = MessageEntity.BLOB_PENDING_DOWNLOAD,
                            errorCode = null,
                        )
                        file
                    }
                    is ApiResult.HttpError -> {
                        messageDao.updateBlobPaths(
                            localId = localId,
                            encryptedPath = null,
                            decryptedPath = null,
                            blobState = MessageEntity.BLOB_FAILED,
                            errorCode = dl.errorCode,
                        )
                        return@withContext CryptoResult.Failure(dl.errorCode)
                    }
                    is ApiResult.NetworkError -> {
                        return@withContext CryptoResult.Failure("blob_download_network_error", dl.throwable)
                    }
                }
            }

        val safeName = sanitizeLocalFileName(
            message.fileName ?: if (message.kind == MessageEntity.KIND_VOICE) "voice_${localId}.ogg" else "file_${localId}",
        )
        val outFile = File(decryptedMediaDir, "${blobId}_$safeName")
        when (val decrypted = cryptoManager.decryptBlobFile(encryptedFile, outFile, blobKey, blobNonce)) {
            is CryptoResult.Success -> {
                messageDao.updateBlobPaths(
                    localId = localId,
                    encryptedPath = encryptedFile.absolutePath,
                    decryptedPath = outFile.absolutePath,
                    blobState = MessageEntity.BLOB_DOWNLOADED,
                    errorCode = null,
                )
                CryptoResult.Success(outFile)
            }
            is CryptoResult.Failure -> {
                messageDao.updateBlobPaths(
                    localId = localId,
                    encryptedPath = encryptedFile.absolutePath,
                    decryptedPath = null,
                    blobState = MessageEntity.BLOB_FAILED,
                    errorCode = decrypted.reason,
                )
                decrypted
            }
        }
    }

    private suspend fun handleIncomingProfileAvatar(
        frame: WsServerFrame.MessageReceive,
        env: MessageEnvelope,
    ) {
        if (env.profileAvatarRemoved == true) {
            contactsRepository.updateRemoteAvatar(frame.from, null)
            return
        }
        val blobId = frame.blobId?.takeIf { it.isNotBlank() } ?: return
        val blobKey = env.blobKey?.takeIf { it.isNotBlank() } ?: return
        val blobNonce = env.blobNonce?.takeIf { it.isNotBlank() } ?: return

        val dl = blobTransferClient.downloadEncryptedBlobToDisk(blobId)
        val encFile = (dl as? ApiResult.Success)?.data?.localEncryptedFile ?: return
        val tempDec = File(context.cacheDir, "avatar_dec_${frame.msgId}.bin")
        try {
            val decRes = cryptoManager.decryptBlobFile(
                encryptedFile = encFile,
                destPlainFile = tempDec,
                keyBase64 = blobKey,
                nonceBase64 = blobNonce,
            )
            if (decRes is CryptoResult.Success) {
                val saved = AvatarStorageHelper.saveAvatarFromFile(
                    context = context,
                    sourceFile = tempDec,
                    prefix = AvatarStorageHelper.safePrefixForPeer(frame.from),
                ).getOrNull()
                if (saved != null) {
                    contactsRepository.updateRemoteAvatar(frame.from, saved.absolutePath)
                }
            }
        } finally {
            MediaStorageHelper.secureDeleteFile(tempDec.absolutePath)
            MediaStorageHelper.secureDeleteFile(encFile.absolutePath)
        }
    }

    suspend fun shareMyProfileWithPeer(
        peerCode: String,
        avatarRemoved: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        val settings = runCatching { appPreferences.settingsFlow.first() }.getOrNull() ?: return@withContext
        val fullName = settings.fullName.takeIf { it.isNotBlank() }
        val bio = settings.bio.trim().takeIf { it.isNotBlank() }
        val avatarFile = if (!avatarRemoved) {
            settings.avatarPath
                .takeIf { it.isNotBlank() }
                ?.let(::File)
                ?.takeIf { it.exists() && it.length() in 1L..AvatarStorageHelper.MAX_AVATAR_BYTES }
        } else {
            null
        }
        if (fullName == null && bio == null && avatarFile == null && !avatarRemoved) {
            return@withContext
        }

        if (avatarFile != null) {
            val tempEnc = File(context.cacheDir, "avatar_up_${UUID.randomUUID()}.enc")
            try {
                val enc = cryptoManager.encryptBlobFile(avatarFile, tempEnc)
                if (enc is CryptoResult.Success) {
                    val upload = blobTransferClient.uploadEncryptedBlobFile(
                        recipientCode = peerCode,
                        kind = BlobTransferClient.BlobKind.FILE,
                        encryptedFile = tempEnc,
                    )
                    if (upload is ApiResult.Success) {
                        val env = MessageEnvelope(
                            kind = MessageEntity.KIND_FILE,
                            action = MessageEnvelope.ACTION_PROFILE_SHARE,
                            profileName = fullName,
                            profileBio = bio,
                            blobKey = enc.value.keyBase64,
                            blobNonce = enc.value.nonceBase64,
                            mimeType = "image/jpeg",
                            fileName = "avatar.jpg",
                            sizeBytes = enc.value.originalSizeBytes,
                        )
                        runCatching {
                            sendControlEnvelope(peerCode, env, MessageEntity.KIND_FILE, upload.data.blobId)
                        }
                        return@withContext
                    }
                }
            } finally {
                MediaStorageHelper.secureDeleteFile(tempEnc.absolutePath)
            }
        }

        if (fullName == null && bio == null && !avatarRemoved) return@withContext
        val env = MessageEnvelope(
            kind = MessageEntity.KIND_TEXT,
            action = MessageEnvelope.ACTION_PROFILE_SHARE,
            profileName = fullName,
            profileBio = bio,
            profileAvatarRemoved = if (avatarRemoved) true else null,
        )
        runCatching {
            sendControlEnvelope(peerCode, env, MessageEntity.KIND_TEXT, null)
        }
    }

    suspend fun broadcastMyProfileToAllContacts(avatarRemoved: Boolean = false) = withContext(Dispatchers.IO) {
        val contacts = runCatching { contactsRepository.observeAcceptedContacts().first() }.getOrDefault(emptyList())
        contacts.forEach { contact ->
            shareMyProfileWithPeer(contact.code, avatarRemoved = avatarRemoved)
        }
    }

    suspend fun handleMessageSent(frame: WsServerFrame.MessageSent) {
        val status = if (frame.deliveredNow) MessageEntity.STATUS_DELIVERED else MessageEntity.STATUS_SENT
        messageDao.markSent(
            clientMsgId = frame.clientMsgId,
            serverMsgId = frame.msgId,
            status = status,
            timestamp = if (frame.ts > 0L) frame.ts else System.currentTimeMillis(),
        )
        outboxDao.removeMessage(frame.clientMsgId)
    }

    suspend fun handleMessageDelivered(frame: WsServerFrame.MessageDelivered) {
        messageDao.markDeliveredByServerId(frame.msgId)
    }

    suspend fun handleWsError(errorCode: String, ref: String?) {
        if (ref.isNullOrBlank()) return
        val existing = messageDao.getByClientMsgId(ref)
        if (existing != null && existing.status == MessageEntity.STATUS_QUEUED) {
            when (errorCode) {
                "not_an_accepted_contact", "invalid_recipient", "ciphertext_too_large", "invalid_kind" -> {
                    messageDao.updateStatus(ref, MessageEntity.STATUS_FAILED, errorCode)
                    outboxDao.removeMessage(ref)
                }
                else -> outboxDao.recordRetry(ref, errorCode, System.currentTimeMillis())
            }
        }
    }

    suspend fun sendOrQueueMessageAck(msgId: String) {
        val sent = wsSession.send(WsClientFrame.MessageAck(msgId))
        if (!sent) {
            outboxDao.enqueueAck(
                PendingEventAckEntity(
                    ackId = msgId,
                    ackType = PendingEventAckEntity.TYPE_MESSAGE_ACK,
                    createdAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun flushPendingAcksAndOutbox() = withContext(Dispatchers.IO) {
        if (!wsSession.isConnected()) return@withContext

        val acks = outboxDao.getAllPendingAcks()
        acks.forEach { ack ->
            val frame = when (ack.ackType) {
                PendingEventAckEntity.TYPE_MESSAGE_ACK -> WsClientFrame.MessageAck(ack.ackId)
                PendingEventAckEntity.TYPE_EVENT_ACK -> WsClientFrame.EventAck(ack.ackId)
                else -> null
            }
            if (frame != null && wsSession.send(frame)) {
                outboxDao.removeAck(ack.ackId)
            }
        }

        val outboxItems = outboxDao.getAllPendingMessages()
        outboxItems.forEach { item ->
            val sent = wsSession.send(
                WsClientFrame.MessageSend(
                    clientMsgId = item.clientMsgId,
                    to = item.recipientCode,
                    kind = item.kind,
                    ciphertext = item.ciphertext,
                    blobId = item.blobId,
                ),
            )
            if (sent) {
                outboxDao.recordRetry(item.clientMsgId, null, System.currentTimeMillis())
            }
        }
    }

    private fun setUploadProgress(localId: Long, progress: Float) {
        _uploadProgressByLocalId.update { it + (localId to progress.coerceIn(0f, 1f)) }
    }

    private fun clearUploadProgress(localId: Long) {
        _uploadProgressByLocalId.update { it - localId }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }

    private fun sanitizeLocalFileName(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9._-]"), "_").take(64).ifEmpty { "media.bin" }

    private fun generateClientMsgId(): String = "cli-${UUID.randomUUID()}"

    companion object {
        private const val DECRYPTED_MEDIA_DIR = "decrypted_media"
    }
}
