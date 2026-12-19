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
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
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

    fun observeConversation(peerCode: String): Flow<List<MessageEntity>> =
        messageDao.observeConversation(peerCode)

    fun observeVoiceMessages(): Flow<List<MessageEntity>> =
        messageDao.observeVoiceMessages()

    fun observeLastMessagesPerPeer(): Flow<List<MessageEntity>> =
        messageDao.observeLastMessagesPerPeer()

    fun observeTotalUnreadCount(): Flow<Int> = messageDao.observeTotalUnreadCount()

    fun observeUnreadCountsPerPeer(): Flow<Map<String, Int>> =
        messageDao.observeUnreadCountsPerPeer().let { flow ->
            kotlinx.coroutines.flow.flow {
                flow.collect { rows ->
                    emit(rows.associate { it.peerCode to it.unreadCount })
                }
            }
        }

    suspend fun getUnreadCountForPeer(peerCode: String): Int =
        runCatching { messageDao.observeUnreadCountForPeer(peerCode).first() }.getOrDefault(1)

    fun observePendingOutboxCount(): Flow<Int> = outboxDao.observePendingCount()

    suspend fun markConversationRead(peerCode: String) {
        messageDao.markConversationRead(peerCode)
    }

    suspend fun deleteConversation(peerCode: String) {
        messageDao.deleteConversation(peerCode)
    }

    suspend fun deleteMessage(localId: Long) {
        messageDao.getByLocalId(localId)?.let { msg ->
            msg.localFilePath?.let { runCatching { File(it).delete() } }
            msg.localEncryptedBlobPath?.let { runCatching { File(it).delete() } }
        }
        messageDao.deleteByLocalId(localId)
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
        val plainBytes = oggFile.readBytes()
        val storedLocalCopy = File(decryptedMediaDir, "voice_${System.currentTimeMillis()}.ogg")
        storedLocalCopy.writeBytes(plainBytes)

        uploadAndSendBlobMessage(
            recipientCode = recipientCode,
            kind = MessageEntity.KIND_VOICE,
            blobKind = BlobTransferClient.BlobKind.VOICE,
            plainBytes = plainBytes,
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
        val mimeType = resolver.getType(uri) ?: "application/octet-stream"
        val fileName = resolveDisplayName(uri) ?: "file_${System.currentTimeMillis()}"

        val plainBytes = try {
            resolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes()
                if (bytes.size > SodiumCryptoManager.MAX_BLOB_PLAINTEXT_BYTES) {
                    return@withContext SendMessageResult.Failed("blob_too_large")
                }
                bytes
            } ?: return@withContext SendMessageResult.Failed("cannot_open_file")
        } catch (_: Throwable) {
            return@withContext SendMessageResult.Failed("cannot_read_file")
        }

        if (plainBytes.isEmpty()) {
            return@withContext SendMessageResult.Failed("empty_blob")
        }

        val safeExt = fileName.substringAfterLast('.', "").take(8)
        val localName = if (safeExt.isNotEmpty()) {
            "media_${System.currentTimeMillis()}.$safeExt"
        } else {
            "media_${System.currentTimeMillis()}"
        }
        val storedLocalCopy = File(decryptedMediaDir, localName).apply { writeBytes(plainBytes) }

        uploadAndSendBlobMessage(
            recipientCode = recipientCode,
            kind = MessageEntity.KIND_FILE,
            blobKind = BlobTransferClient.BlobKind.FILE,
            plainBytes = plainBytes,
            mimeType = mimeType,
            fileName = fileName,
            durationMs = null,
            caption = caption,
            localPreviewFile = storedLocalCopy,
        )
    }

    private suspend fun uploadAndSendBlobMessage(
        recipientCode: String,
        kind: String,
        blobKind: BlobTransferClient.BlobKind,
        plainBytes: ByteArray,
        mimeType: String,
        fileName: String,
        durationMs: Long?,
        caption: String?,
        localPreviewFile: File,
    ): SendMessageResult {
        val identity = identityStore.currentIdentity()
            ?: return SendMessageResult.Failed("not_registered")

        val peerKeys = when (val result = contactsRepository.getOrFetchPeerPublicKeys(recipientCode)) {
            is ApiResult.Success -> result.data
            is ApiResult.HttpError -> return SendMessageResult.Failed(result.errorCode)
            is ApiResult.NetworkError -> return SendMessageResult.Failed("peer_keys_unavailable")
        }

        val encryptedBlob = when (val result = cryptoManager.encryptBlobBytes(plainBytes)) {
            is CryptoResult.Success -> result.value
            is CryptoResult.Failure -> return SendMessageResult.Failed(result.reason)
        }

        val uploadResult = blobTransferClient.uploadEncryptedBlob(
            recipientCode = recipientCode,
            kind = blobKind,
            encryptedBytes = encryptedBlob.ciphertext,
        )
        val uploadResponse = when (uploadResult) {
            is ApiResult.Success -> uploadResult.data
            is ApiResult.HttpError -> return SendMessageResult.Failed(uploadResult.errorCode)
            is ApiResult.NetworkError -> return SendMessageResult.Failed("blob_upload_network_error")
        }

        val envelope = MessageEnvelope(
            version = 1,
            kind = kind,
            text = caption?.trim()?.takeIf { it.isNotEmpty() },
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
            is CryptoResult.Failure -> return SendMessageResult.Failed(encResult.reason)
        }

        val now = System.currentTimeMillis()
        val clientMsgId = generateClientMsgId()

        val localId = messageDao.insert(
            MessageEntity(
                clientMsgId = clientMsgId,
                peerCode = recipientCode,
                direction = MessageEntity.DIR_OUTGOING,
                kind = kind,
                status = MessageEntity.STATUS_QUEUED,
                text = envelope.text,
                blobId = uploadResponse.blobId,
                blobKey = encryptedBlob.keyBase64,
                blobNonce = encryptedBlob.nonceBase64,
                mimeType = mimeType,
                fileName = fileName,
                sizeBytes = encryptedBlob.originalSizeBytes,
                durationMs = durationMs,
                localFilePath = localPreviewFile.absolutePath,
                blobState = MessageEntity.BLOB_UPLOADED,
                timestamp = now,
                isRead = true,
            ),
        )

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

    /**
     * Handles incoming message_receive frames:
     * 1. Deduplicates by server msg_id.
     * 2. Immediately persists locally and sends message_ack so RelayServer deletes it.
     * 3. Decrypts envelope using sender's Ed25519 + X25519 public keys.
     * 4. Auto-downloads voice blobs if enabled in settings.
     */
    suspend fun handleIncomingMessage(frame: WsServerFrame.MessageReceive): MessageEntity? =
        withContext(Dispatchers.IO) {
            val identity = identityStore.currentIdentity() ?: return@withContext null

            val existing = messageDao.getByServerMsgId(frame.msgId)
            if (existing != null) {
                sendOrQueueMessageAck(frame.msgId)
                return@withContext null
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
            if (autoDownloadVoice &&
                saved.kind == MessageEntity.KIND_VOICE &&
                saved.blobId != null &&
                saved.blobKey != null &&
                saved.blobNonce != null
            ) {
                downloadAndDecryptBlob(saved.localId)
            }
            saved
        }

    /**
     * Downloads encrypted blob completely to disk first (since RelayServer deletes it
     * immediately after download finishes), then decrypts locally into a playable/viewable file.
     */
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

        val ciphertextBytes = encryptedFile.readBytes()
        when (val decrypted = cryptoManager.decryptBlobBytes(ciphertextBytes, blobKey, blobNonce)) {
            is CryptoResult.Success -> {
                val safeName = sanitizeLocalFileName(
                    message.fileName ?: if (message.kind == MessageEntity.KIND_VOICE) "voice_${localId}.ogg" else "file_${localId}",
                )
                val outFile = File(decryptedMediaDir, "${blobId}_$safeName")
                outFile.writeBytes(decrypted.value)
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
