// app/src/main/java/com/example/core/data/repository/SocialRepository.kt
package com.example.core.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.core.crypto.CryptoResult
import com.example.core.crypto.MessageEnvelope
import com.example.core.crypto.SecureIdentityStore
import com.example.core.crypto.SodiumCryptoManager
import com.example.core.data.db.GroupDao
import com.example.core.data.db.GroupEntity
import com.example.core.data.db.GroupMessageDao
import com.example.core.data.db.GroupMessageEntity
import com.example.core.data.db.MessageEntity
import com.example.core.data.db.StoryDao
import com.example.core.data.db.StoryEntity
import com.example.core.network.ApiResult
import com.example.core.network.BlobTransferClient
import com.example.core.util.MediaStorageHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages E2EE Groups, one-way Broadcast Channels, and 24-hour Stories on top of
 * RelayServer v1.1.0 using peer-to-peer E2EE control envelopes (zero invented server frames).
 */
@Singleton
class SocialRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val groupDao: GroupDao,
    private val groupMessageDao: GroupMessageDao,
    private val storyDao: StoryDao,
    private val contactsRepository: ContactsRepository,
    private val messagingRepository: MessagingRepository,
    private val identityStore: SecureIdentityStore,
    private val cryptoManager: SodiumCryptoManager,
    private val blobTransferClient: BlobTransferClient,
) {
    private val mediaDir: File by lazy {
        File(context.filesDir, "decrypted_media").apply { mkdirs() }
    }
    private val storyMediaDir: File by lazy {
        File(context.filesDir, "story_media").apply { mkdirs() }
    }

    private val _uploadProgressByLocalId = MutableStateFlow<Map<Long, Float>>(emptyMap())
    val uploadProgressByLocalId: StateFlow<Map<Long, Float>> = _uploadProgressByLocalId.asStateFlow()

    fun observeGroups(): Flow<List<GroupEntity>> = groupDao.observeAll()

    fun observeGroup(groupId: String): Flow<GroupEntity?> = groupDao.observeById(groupId)

    fun observeTotalGroupUnread(): Flow<Int> =
        groupDao.observeTotalUnreadCount().map { it ?: 0 }

    fun observeGroupMessages(groupId: String): Flow<List<GroupMessageEntity>> =
        groupMessageDao.observeMessages(groupId)

    fun observeActiveStories(): Flow<List<StoryEntity>> =
        storyDao.observeActiveStories(System.currentTimeMillis())

    suspend fun markGroupRead(groupId: String) {
        groupDao.markRead(groupId)
    }

    suspend fun createGroupOrChannel(
        name: String,
        description: String,
        isChannel: Boolean,
        selectedMemberCodes: List<String>,
    ): Result<GroupEntity> = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return@withContext Result.failure(IllegalArgumentException("empty_name"))
        val myCode = identityStore.currentIdentity()?.code
            ?: return@withContext Result.failure(IllegalStateException("not_registered"))

        val now = System.currentTimeMillis()
        val groupId = "grp-${UUID.randomUUID()}"
        val members = (selectedMemberCodes + myCode).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val type = if (isChannel) GroupEntity.TYPE_CHANNEL else GroupEntity.TYPE_GROUP
        val entity = GroupEntity(
            groupId = groupId,
            name = cleanName,
            description = description.trim(),
            type = type,
            ownerCode = myCode,
            memberCodesCsv = members.joinToString(","),
            createdAt = now,
            lastMessagePreview = if (isChannel) "Channel created" else "Group created",
            lastMessageTime = now,
            unreadCount = 0,
        )
        groupDao.upsert(entity)

        val inviteEnvelope = MessageEnvelope(
            kind = MessageEntity.KIND_TEXT,
            action = MessageEnvelope.ACTION_GROUP_INVITE,
            groupId = groupId,
            groupName = cleanName,
            groupType = type,
            groupDescription = entity.description,
            groupMembers = members,
            groupOwnerCode = myCode,
        )
        members.filter { it != myCode }.forEach { peer ->
            runCatching {
                messagingRepository.sendControlEnvelope(peer, inviteEnvelope, MessageEntity.KIND_TEXT, null)
            }
        }
        Result.success(entity)
    }

    suspend fun addMembersToGroup(groupId: String, newCodes: List<String>): Result<Unit> =
        withContext(Dispatchers.IO) {
            val group = groupDao.getById(groupId)
                ?: return@withContext Result.failure(IllegalStateException("group_not_found"))
            val merged = (group.memberCodes + newCodes).distinct()
            groupDao.updateMembers(groupId, merged.joinToString(","))

            val inviteEnvelope = MessageEnvelope(
                kind = MessageEntity.KIND_TEXT,
                action = MessageEnvelope.ACTION_GROUP_INVITE,
                groupId = group.groupId,
                groupName = group.name,
                groupType = group.type,
                groupDescription = group.description,
                groupMembers = merged,
                groupOwnerCode = group.ownerCode,
            )
            val myCode = identityStore.currentIdentity()?.code.orEmpty()
            merged.filter { it != myCode }.forEach { peer ->
                runCatching {
                    messagingRepository.sendControlEnvelope(peer, inviteEnvelope, MessageEntity.KIND_TEXT, null)
                }
            }
            Result.success(Unit)
        }

    suspend fun sendGroupText(groupId: String, text: String): Result<Unit> = withContext(Dispatchers.IO) {
        val clean = text.trim()
        if (clean.isEmpty()) return@withContext Result.failure(IllegalArgumentException("empty_message"))
        val group = groupDao.getById(groupId)
            ?: return@withContext Result.failure(IllegalStateException("group_not_found"))
        val myCode = identityStore.currentIdentity()?.code
            ?: return@withContext Result.failure(IllegalStateException("not_registered"))
        if (group.isChannel && group.ownerCode != myCode) {
            return@withContext Result.failure(IllegalStateException("channel_owner_only"))
        }

        val msgId = "gmsg-${UUID.randomUUID()}"
        val now = System.currentTimeMillis()
        groupMessageDao.insert(
            GroupMessageEntity(
                msgId = msgId,
                groupId = groupId,
                senderCode = myCode,
                kind = MessageEntity.KIND_TEXT,
                text = clean,
                timestamp = now,
                isOutgoing = true,
                status = MessageEntity.STATUS_SENT,
            ),
        )
        groupDao.updatePreview(groupId, clean, now, unreadDelta = 0)

        val envelope = MessageEnvelope(
            kind = MessageEntity.KIND_TEXT,
            text = clean,
            action = MessageEnvelope.ACTION_GROUP_MSG,
            groupId = groupId,
            groupMsgId = msgId,
        )
        group.memberCodes.filter { it != myCode }.forEach { peer ->
            runCatching {
                messagingRepository.sendControlEnvelope(peer, envelope, MessageEntity.KIND_TEXT, null)
            }
        }
        Result.success(Unit)
    }

    suspend fun sendGroupMediaFromUri(groupId: String, uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val rawMime = resolver.getType(uri)
        val fileName = resolveDisplayName(uri) ?: "media_${System.currentTimeMillis()}"
        val mimeType = MediaStorageHelper.resolveMimeType(fileName, rawMime).let {
            if (it == "*/*") "application/octet-stream" else it
        }
        val safeExt = fileName.substringAfterLast('.', "").take(8)
        val localFile = File(mediaDir, "grp_${System.currentTimeMillis()}${if (safeExt.isNotEmpty()) ".$safeExt" else ""}")
        val copied = try {
            resolver.openInputStream(uri)?.use { input ->
                var total = 0L
                val buffer = ByteArray(64 * 1024)
                localFile.outputStream().use { out ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read.toLong()
                        if (total > SodiumCryptoManager.MAX_BLOB_PLAINTEXT_BYTES) {
                            localFile.delete()
                            return@withContext Result.failure(IllegalArgumentException("blob_too_large"))
                        }
                        out.write(buffer, 0, read)
                    }
                    out.flush()
                }
                total
            } ?: return@withContext Result.failure(IllegalStateException("cannot_read_file"))
        } catch (t: Throwable) {
            localFile.delete()
            return@withContext Result.failure(t)
        }
        if (copied <= 0L) {
            localFile.delete()
            return@withContext Result.failure(IllegalArgumentException("empty_blob"))
        }

        sendGroupBlobInternal(
            groupId = groupId,
            kind = MessageEntity.KIND_FILE,
            blobKind = BlobTransferClient.BlobKind.FILE,
            mimeType = mimeType,
            fileName = fileName,
            durationMs = null,
            localFile = localFile,
        )
    }

    suspend fun sendGroupVoice(groupId: String, oggFile: File, durationMs: Long): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (!oggFile.exists() || oggFile.length() == 0L) {
                return@withContext Result.failure(IllegalArgumentException("empty_voice_file"))
            }
            val localFile = File(mediaDir, "grp_voice_${System.currentTimeMillis()}.ogg")
            oggFile.copyTo(localFile, overwrite = true)

            sendGroupBlobInternal(
                groupId = groupId,
                kind = MessageEntity.KIND_VOICE,
                blobKind = BlobTransferClient.BlobKind.VOICE,
                mimeType = "audio/ogg; codecs=opus",
                fileName = localFile.name,
                durationMs = durationMs,
                localFile = localFile,
            )
        }

    private suspend fun sendGroupBlobInternal(
        groupId: String,
        kind: String,
        blobKind: BlobTransferClient.BlobKind,
        mimeType: String,
        fileName: String,
        durationMs: Long?,
        localFile: File,
    ): Result<Unit> {
        val group = groupDao.getById(groupId)
            ?: return Result.failure(IllegalStateException("group_not_found"))
        val myCode = identityStore.currentIdentity()?.code
            ?: return Result.failure(IllegalStateException("not_registered"))
        if (group.isChannel && group.ownerCode != myCode) {
            return Result.failure(IllegalStateException("channel_owner_only"))
        }

        val msgId = "gmsg-${UUID.randomUUID()}"
        val now = System.currentTimeMillis()
        // Insert immediately so the user sees the image/file with live donut upload progress.
        val localId = groupMessageDao.insert(
            GroupMessageEntity(
                msgId = msgId,
                groupId = groupId,
                senderCode = myCode,
                kind = kind,
                mimeType = mimeType,
                fileName = fileName,
                sizeBytes = localFile.length(),
                durationMs = durationMs,
                localFilePath = localFile.absolutePath,
                timestamp = now,
                isOutgoing = true,
                status = MessageEntity.STATUS_QUEUED,
            ),
        )
        groupDao.updatePreview(
            groupId = groupId,
            preview = if (kind == MessageEntity.KIND_VOICE) "Voice message" else fileName,
            time = now,
            unreadDelta = 0,
        )

        val recipients = group.memberCodes.filter { it != myCode }
        if (recipients.isEmpty()) {
            groupMessageDao.updateStatus(localId, MessageEntity.STATUS_SENT)
            return Result.success(Unit)
        }

        setGroupUploadProgress(localId, 0.02f)
        val tempEncryptedFile = File(context.cacheDir, "grp_upload_${msgId}.enc")
        val encryptedBlob = when (val res = cryptoManager.encryptBlobFile(localFile, tempEncryptedFile)) {
            is CryptoResult.Success -> res.value
            is CryptoResult.Failure -> {
                tempEncryptedFile.delete()
                clearGroupUploadProgress(localId)
                groupMessageDao.updateStatus(localId, MessageEntity.STATUS_FAILED)
                return Result.failure(IllegalStateException(res.reason))
            }
        }

        var successCount = 0
        try {
            recipients.forEachIndexed { index, peer ->
                val baseFraction = index.toFloat() / recipients.size.toFloat()
                val spanFraction = 1f / recipients.size.toFloat()
                val uploadRes = blobTransferClient.uploadEncryptedBlobFile(
                    recipientCode = peer,
                    kind = blobKind,
                    encryptedFile = tempEncryptedFile,
                    onProgress = { written, total ->
                        val frac = if (total > 0L) (written.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 1f
                        setGroupUploadProgress(localId, (baseFraction + frac * spanFraction).coerceIn(0.02f, 0.99f))
                    },
                )
                if (uploadRes is ApiResult.Success) {
                    val env = MessageEnvelope(
                        kind = kind,
                        blobKey = encryptedBlob.keyBase64,
                        blobNonce = encryptedBlob.nonceBase64,
                        mimeType = mimeType,
                        fileName = fileName,
                        sizeBytes = encryptedBlob.originalSizeBytes,
                        durationMs = durationMs,
                        action = MessageEnvelope.ACTION_GROUP_MSG,
                        groupId = groupId,
                        groupMsgId = msgId,
                    )
                    messagingRepository.sendControlEnvelope(peer, env, kind, uploadRes.data.blobId)
                    successCount++
                }
            }
        } finally {
            runCatching { tempEncryptedFile.delete() }
        }
        clearGroupUploadProgress(localId)
        groupMessageDao.updateStatus(
            localId,
            if (successCount > 0) MessageEntity.STATUS_SENT else MessageEntity.STATUS_FAILED,
        )
        return Result.success(Unit)
    }

    suspend fun editGroupMessage(localId: Long, newText: String): Result<Unit> = withContext(Dispatchers.IO) {
        val clean = newText.trim()
        if (clean.isEmpty()) return@withContext Result.failure(IllegalArgumentException("empty_message"))
        val msg = groupMessageDao.getByLocalId(localId)
            ?: return@withContext Result.failure(IllegalStateException("message_not_found"))
        val group = groupDao.getById(msg.groupId)
            ?: return@withContext Result.failure(IllegalStateException("group_not_found"))
        val myCode = identityStore.currentIdentity()?.code.orEmpty()
        groupMessageDao.updateEditedText(msg.msgId, clean)

        val env = MessageEnvelope(
            kind = MessageEntity.KIND_TEXT,
            text = clean,
            action = MessageEnvelope.ACTION_GROUP_EDIT,
            groupId = group.groupId,
            targetMsgId = msg.msgId,
            editedAt = System.currentTimeMillis(),
        )
        group.memberCodes.filter { it != myCode }.forEach { peer ->
            runCatching {
                messagingRepository.sendControlEnvelope(peer, env, MessageEntity.KIND_TEXT, null)
            }
        }
        Result.success(Unit)
    }

    suspend fun deleteGroupMessageCompletely(localId: Long, forEveryone: Boolean) = withContext(Dispatchers.IO) {
        val msg = groupMessageDao.getByLocalId(localId) ?: return@withContext
        MediaStorageHelper.secureDeleteFile(msg.localFilePath)
        MediaStorageHelper.secureDeleteFile(msg.localEncryptedBlobPath)
        groupMessageDao.deleteByLocalId(localId)

        if (forEveryone) {
            val group = groupDao.getById(msg.groupId) ?: return@withContext
            val myCode = identityStore.currentIdentity()?.code.orEmpty()
            val env = MessageEnvelope(
                kind = MessageEntity.KIND_TEXT,
                action = MessageEnvelope.ACTION_GROUP_DELETE,
                groupId = group.groupId,
                targetMsgId = msg.msgId,
            )
            group.memberCodes.filter { it != myCode }.forEach { peer ->
                runCatching {
                    messagingRepository.sendControlEnvelope(peer, env, MessageEntity.KIND_TEXT, null)
                }
            }
        }
    }

    suspend fun deleteGroupCompletely(groupId: String) = withContext(Dispatchers.IO) {
        val msgs = groupMessageDao.getAllForGroup(groupId)
        msgs.forEach { msg ->
            MediaStorageHelper.secureDeleteFile(msg.localFilePath)
            MediaStorageHelper.secureDeleteFile(msg.localEncryptedBlobPath)
        }
        groupMessageDao.deleteAllForGroup(groupId)
        groupDao.deleteById(groupId)
    }

    suspend fun downloadGroupMessageMedia(localId: Long): Result<File> = withContext(Dispatchers.IO) {
        val msg = groupMessageDao.getByLocalId(localId)
            ?: return@withContext Result.failure(IllegalStateException("message_not_found"))
        val existing = msg.localFilePath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        if (existing != null) return@withContext Result.success(existing)

        val blobId = msg.blobId ?: return@withContext Result.failure(IllegalStateException("missing_blob_id"))
        val blobKey = msg.blobKey ?: return@withContext Result.failure(IllegalStateException("missing_blob_key"))
        val blobNonce = msg.blobNonce ?: return@withContext Result.failure(IllegalStateException("missing_blob_nonce"))

        val dl = blobTransferClient.downloadEncryptedBlobToDisk(blobId)
        val encFile = when (dl) {
            is ApiResult.Success -> dl.data.localEncryptedFile
            is ApiResult.HttpError -> return@withContext Result.failure(IllegalStateException(dl.errorCode))
            is ApiResult.NetworkError -> return@withContext Result.failure(dl.throwable)
        }
        val safeName = (msg.fileName ?: "media_$localId").replace(Regex("[^A-Za-z0-9._-]"), "_")
        val outFile = File(mediaDir, "${blobId}_$safeName")
        when (val dec = cryptoManager.decryptBlobFile(encFile, outFile, blobKey, blobNonce)) {
            is CryptoResult.Success -> {
                groupMessageDao.updateFilePaths(localId, outFile.absolutePath, encFile.absolutePath)
                Result.success(outFile)
            }
            is CryptoResult.Failure -> Result.failure(IllegalStateException(dec.reason))
        }
    }

    suspend fun postTextStory(text: String, bgColorHex: String): Result<StoryEntity> =
        withContext(Dispatchers.IO) {
            val clean = text.trim()
            if (clean.isEmpty()) return@withContext Result.failure(IllegalArgumentException("empty_story"))
            val myCode = identityStore.currentIdentity()?.code
                ?: return@withContext Result.failure(IllegalStateException("not_registered"))
            val now = System.currentTimeMillis()
            val expiresAt = now + STORY_TTL_MS
            val storyId = "sty-${UUID.randomUUID()}"

            val story = StoryEntity(
                storyId = storyId,
                authorCode = myCode,
                text = clean,
                bgColorHex = bgColorHex,
                createdAt = now,
                expiresAt = expiresAt,
                isViewed = true,
                isMine = true,
            )
            storyDao.upsert(story)

            val contacts = contactsRepository.observeAcceptedContacts().first()
            val env = MessageEnvelope(
                kind = MessageEntity.KIND_TEXT,
                text = clean,
                action = MessageEnvelope.ACTION_STORY_POST,
                storyId = storyId,
                storyBgColor = bgColorHex,
                storyExpiresAt = expiresAt,
            )
            contacts.forEach { contact ->
                runCatching {
                    messagingRepository.sendControlEnvelope(contact.code, env, MessageEntity.KIND_TEXT, null)
                }
            }
            Result.success(story)
        }

    suspend fun postPhotoStory(uri: Uri, caption: String?): Result<StoryEntity> =
        withContext(Dispatchers.IO) {
            val myCode = identityStore.currentIdentity()?.code
                ?: return@withContext Result.failure(IllegalStateException("not_registered"))
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri) ?: "image/jpeg"
            val now = System.currentTimeMillis()
            val expiresAt = now + STORY_TTL_MS
            val storyId = "sty-${UUID.randomUUID()}"
            val localFile = File(storyMediaDir, "$storyId.jpg")
            var copiedBytes = 0L
            try {
                val inputStream = resolver.openInputStream(uri)
                    ?: return@withContext Result.failure(IllegalStateException("cannot_read_file"))
                inputStream.use { input ->
                    localFile.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            copiedBytes += read.toLong()
                            if (copiedBytes > SodiumCryptoManager.MAX_BLOB_PLAINTEXT_BYTES) {
                                error("blob_too_large")
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                }
            } catch (t: Throwable) {
                MediaStorageHelper.secureDeleteFile(localFile.absolutePath)
                return@withContext Result.failure(
                    if (t.message == "blob_too_large") IllegalArgumentException("blob_too_large") else t,
                )
            }
            if (copiedBytes <= 0L) {
                MediaStorageHelper.secureDeleteFile(localFile.absolutePath)
                return@withContext Result.failure(IllegalArgumentException("empty_blob"))
            }

            val story = StoryEntity(
                storyId = storyId,
                authorCode = myCode,
                text = caption?.trim()?.takeIf { it.isNotEmpty() },
                bgColorHex = "#0D171F",
                mimeType = mimeType,
                localFilePath = localFile.absolutePath,
                createdAt = now,
                expiresAt = expiresAt,
                isViewed = true,
                isMine = true,
            )
            storyDao.upsert(story)

            val tempEncFile = File(context.cacheDir, "story_${storyId}.enc")
            try {
                val encrypted = when (val res = cryptoManager.encryptBlobFile(localFile, tempEncFile)) {
                    is CryptoResult.Success -> res.value
                    is CryptoResult.Failure -> return@withContext Result.failure(IllegalStateException(res.reason))
                }
                val contacts = contactsRepository.observeAcceptedContacts().first()
                contacts.forEach { contact ->
                    val uploadRes = blobTransferClient.uploadEncryptedBlobFile(
                        recipientCode = contact.code,
                        kind = BlobTransferClient.BlobKind.FILE,
                        encryptedFile = encrypted.encryptedFile,
                    )
                    if (uploadRes is ApiResult.Success) {
                        val env = MessageEnvelope(
                            kind = MessageEntity.KIND_FILE,
                            text = story.text,
                            blobKey = encrypted.keyBase64,
                            blobNonce = encrypted.nonceBase64,
                            mimeType = mimeType,
                            fileName = "story_$storyId.jpg",
                            sizeBytes = encrypted.originalSizeBytes,
                            action = MessageEnvelope.ACTION_STORY_POST,
                            storyId = storyId,
                            storyBgColor = story.bgColorHex,
                            storyExpiresAt = expiresAt,
                        )
                        messagingRepository.sendControlEnvelope(
                            contact.code,
                            env,
                            MessageEntity.KIND_FILE,
                            uploadRes.data.blobId,
                        )
                    }
                }
            } finally {
                MediaStorageHelper.secureDeleteFile(tempEncFile.absolutePath)
            }
            Result.success(story)
        }

    suspend fun markStoryViewed(storyId: String) {
        storyDao.markViewed(storyId)
    }

    suspend fun deleteStoryCompletely(storyId: String, notifyContacts: Boolean) =
        withContext(Dispatchers.IO) {
            val story = storyDao.getById(storyId) ?: return@withContext
            MediaStorageHelper.secureDeleteFile(story.localFilePath)
            MediaStorageHelper.secureDeleteFile(story.localEncryptedBlobPath)
            storyDao.deleteById(storyId)

            if (notifyContacts && story.isMine) {
                val contacts = contactsRepository.observeAcceptedContacts().first()
                val env = MessageEnvelope(
                    kind = MessageEntity.KIND_TEXT,
                    action = MessageEnvelope.ACTION_STORY_DELETE,
                    storyId = storyId,
                )
                contacts.forEach { contact ->
                    runCatching {
                        messagingRepository.sendControlEnvelope(contact.code, env, MessageEntity.KIND_TEXT, null)
                    }
                }
            }
        }

    suspend fun purgeExpiredStories() = withContext(Dispatchers.IO) {
        val expired = storyDao.getExpiredStories(System.currentTimeMillis())
        expired.forEach { story ->
            MediaStorageHelper.secureDeleteFile(story.localFilePath)
            MediaStorageHelper.secureDeleteFile(story.localEncryptedBlobPath)
            storyDao.deleteById(story.storyId)
        }
    }

    suspend fun handleIncomingControlEnvelope(
        senderCode: String,
        envelope: MessageEnvelope,
        blobId: String?,
        ts: Long,
    ): String? = withContext(Dispatchers.IO) {
        val timestamp = if (ts > 0L) ts else System.currentTimeMillis()
        when (envelope.action) {
            MessageEnvelope.ACTION_GROUP_INVITE -> {
                val groupId = envelope.groupId ?: return@withContext null
                val name = envelope.groupName ?: return@withContext null
                val members = (envelope.groupMembers.orEmpty() + senderCode).distinct()
                groupDao.upsert(
                    GroupEntity(
                        groupId = groupId,
                        name = name,
                        description = envelope.groupDescription.orEmpty(),
                        type = envelope.groupType ?: GroupEntity.TYPE_GROUP,
                        ownerCode = envelope.groupOwnerCode ?: senderCode,
                        memberCodesCsv = members.joinToString(","),
                        createdAt = timestamp,
                        lastMessagePreview = "Added you",
                        lastMessageTime = timestamp,
                        unreadCount = 1,
                    ),
                )
                "Added to $name"
            }
            MessageEnvelope.ACTION_GROUP_MSG -> {
                val groupId = envelope.groupId ?: return@withContext null
                val msgId = envelope.groupMsgId ?: "gmsg-${UUID.randomUUID()}"
                val insertedId = groupMessageDao.insert(
                    GroupMessageEntity(
                        msgId = msgId,
                        groupId = groupId,
                        senderCode = senderCode,
                        kind = envelope.kind,
                        text = envelope.text,
                        blobId = blobId,
                        blobKey = envelope.blobKey,
                        blobNonce = envelope.blobNonce,
                        mimeType = envelope.mimeType,
                        fileName = envelope.fileName,
                        sizeBytes = envelope.sizeBytes,
                        durationMs = envelope.durationMs,
                        timestamp = timestamp,
                        isOutgoing = false,
                        status = MessageEntity.STATUS_DELIVERED,
                    ),
                )
                val preview = when (envelope.kind) {
                    MessageEntity.KIND_VOICE -> "Voice message"
                    MessageEntity.KIND_FILE -> envelope.fileName ?: "Attachment"
                    else -> envelope.text.orEmpty()
                }
                groupDao.updatePreview(groupId, "$senderCode: $preview", timestamp, unreadDelta = 1)
                if (insertedId > 0L && blobId != null && envelope.blobKey != null && envelope.blobNonce != null) {
                    downloadGroupMessageMedia(insertedId)
                }
                preview
            }
            MessageEnvelope.ACTION_GROUP_EDIT -> {
                val targetId = envelope.targetMsgId ?: return@withContext null
                val newText = envelope.text ?: return@withContext null
                groupMessageDao.updateEditedText(targetId, newText)
                null
            }
            MessageEnvelope.ACTION_GROUP_DELETE -> {
                val targetId = envelope.targetMsgId ?: return@withContext null
                groupMessageDao.getByMsgId(targetId)?.let { msg ->
                    MediaStorageHelper.secureDeleteFile(msg.localFilePath)
                    MediaStorageHelper.secureDeleteFile(msg.localEncryptedBlobPath)
                    groupMessageDao.deleteByLocalId(msg.localId)
                }
                null
            }
            MessageEnvelope.ACTION_STORY_POST -> {
                val storyId = envelope.storyId ?: return@withContext null
                val exp = envelope.storyExpiresAt ?: (timestamp + STORY_TTL_MS)
                val story = StoryEntity(
                    storyId = storyId,
                    authorCode = senderCode,
                    text = envelope.text,
                    bgColorHex = envelope.storyBgColor ?: "#0E7490",
                    blobId = blobId,
                    blobKey = envelope.blobKey,
                    blobNonce = envelope.blobNonce,
                    mimeType = envelope.mimeType,
                    createdAt = timestamp,
                    expiresAt = exp,
                    isViewed = false,
                    isMine = false,
                )
                storyDao.upsert(story)
                if (blobId != null && envelope.blobKey != null && envelope.blobNonce != null) {
                    val dl = blobTransferClient.downloadEncryptedBlobToDisk(blobId)
                    if (dl is ApiResult.Success) {
                        val encFile = dl.data.localEncryptedFile
                        val outFile = File(storyMediaDir, "$storyId.jpg")
                        val dec = cryptoManager.decryptBlobFile(
                            encryptedFile = encFile,
                            destPlainFile = outFile,
                            keyBase64 = envelope.blobKey,
                            nonceBase64 = envelope.blobNonce,
                        )
                        if (dec is CryptoResult.Success) {
                            storyDao.updateFilePaths(storyId, outFile.absolutePath, encFile.absolutePath)
                        }
                    }
                }
                "New story from $senderCode"
            }
            MessageEnvelope.ACTION_STORY_DELETE -> {
                val storyId = envelope.storyId ?: return@withContext null
                deleteStoryCompletely(storyId, notifyContacts = false)
                null
            }
            else -> null
        }
    }

    private fun setGroupUploadProgress(localId: Long, progress: Float) {
        _uploadProgressByLocalId.update { it + (localId to progress.coerceIn(0f, 1f)) }
    }

    private fun clearGroupUploadProgress(localId: Long) {
        _uploadProgressByLocalId.update { it - localId }
    }

    private fun resolveDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()

    companion object {
        const val STORY_TTL_MS = 24L * 60L * 60L * 1000L
    }
}
