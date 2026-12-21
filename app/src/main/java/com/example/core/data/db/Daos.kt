// app/src/main/java/com/example/core/data/db/Daos.kt
package com.example.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ContactDao {
    @Query("SELECT * FROM contacts WHERE is_blocked = 0 ORDER BY is_online DESC, local_alias ASC, code ASC")
    fun observeAcceptedContacts(): Flow<List<ContactEntity>>

    @Query("SELECT * FROM contacts WHERE is_blocked = 1 ORDER BY code ASC")
    fun observeBlockedContacts(): Flow<List<ContactEntity>>

    @Query("SELECT * FROM contacts")
    fun observeAllContacts(): Flow<List<ContactEntity>>

    @Query("SELECT * FROM contacts WHERE code = :code LIMIT 1")
    suspend fun getByCode(code: String): ContactEntity?

    @Query("SELECT * FROM contacts WHERE code = :code LIMIT 1")
    fun observeByCode(code: String): Flow<ContactEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(contact: ContactEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(contacts: List<ContactEntity>)

    @Query("UPDATE contacts SET local_alias = :alias WHERE code = :code")
    suspend fun updateLocalAlias(code: String, alias: String?)

    @Query("UPDATE contacts SET remote_name = :remoteName, remote_bio = :remoteBio WHERE code = :code")
    suspend fun updateRemoteProfile(code: String, remoteName: String?, remoteBio: String?)

    @Query("UPDATE contacts SET remote_avatar_path = :avatarPath WHERE code = :code")
    suspend fun updateRemoteAvatar(code: String, avatarPath: String?)

    @Query("UPDATE contacts SET is_online = :online, last_seen = :lastSeen WHERE code = :code")
    suspend fun updatePresence(code: String, online: Boolean, lastSeen: Long)

    @Query("UPDATE contacts SET is_blocked = :blocked WHERE code = :code")
    suspend fun updateBlocked(code: String, blocked: Boolean)

    @Query(
        """
        UPDATE contacts
        SET ed25519_public_key = :ed25519Pub,
            x25519_public_key = :x25519Pub,
            keys_updated_at = :updatedAt
        WHERE code = :code
        """,
    )
    suspend fun updatePublicKeys(code: String, ed25519Pub: String, x25519Pub: String, updatedAt: Long)

    @Query("DELETE FROM contacts WHERE code = :code")
    suspend fun deleteByCode(code: String)

    @Query("DELETE FROM contacts")
    suspend fun clearAll()
}

@Dao
interface ContactRequestDao {
    @Query("SELECT * FROM contact_requests WHERE direction = 'incoming' ORDER BY created_at DESC")
    fun observeIncoming(): Flow<List<ContactRequestEntity>>

    @Query("SELECT * FROM contact_requests WHERE direction = 'outgoing' ORDER BY created_at DESC")
    fun observeOutgoing(): Flow<List<ContactRequestEntity>>

    @Query("SELECT * FROM contact_requests WHERE code = :code LIMIT 1")
    suspend fun getByCode(code: String): ContactRequestEntity?

    @Query("UPDATE contact_requests SET sender_name = :senderName, sender_bio = :senderBio WHERE code = :code")
    suspend fun updateSenderProfile(code: String, senderName: String?, senderBio: String?)

    @Query("UPDATE contact_requests SET sender_avatar_path = :avatarPath WHERE code = :code")
    suspend fun updateSenderAvatar(code: String, avatarPath: String?)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(request: ContactRequestEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(requests: List<ContactRequestEntity>)

    @Query("DELETE FROM contact_requests WHERE code = :code")
    suspend fun deleteByCode(code: String)

    @Query("DELETE FROM contact_requests WHERE direction = :direction")
    suspend fun clearByDirection(direction: String)
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE peer_code = :peerCode ORDER BY timestamp ASC, local_id ASC")
    fun observeConversation(peerCode: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE kind = 'voice' ORDER BY timestamp DESC")
    fun observeVoiceMessages(): Flow<List<MessageEntity>>

    @Query(
        """
        SELECT * FROM messages m
        WHERE m.local_id = (
            SELECT MAX(m2.local_id) FROM messages m2 WHERE m2.peer_code = m.peer_code
        )
        ORDER BY m.timestamp DESC
        """,
    )
    fun observeLastMessagesPerPeer(): Flow<List<MessageEntity>>

    @Query("SELECT COUNT(*) FROM messages WHERE direction = 'incoming' AND is_read = 0")
    fun observeTotalUnreadCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM messages WHERE peer_code = :peerCode AND direction = 'incoming' AND is_read = 0")
    fun observeUnreadCountForPeer(peerCode: String): Flow<Int>

    @Query(
        """
        SELECT peer_code AS peerCode, COUNT(*) AS unreadCount
        FROM messages
        WHERE direction = 'incoming' AND is_read = 0
        GROUP BY peer_code
        """,
    )
    fun observeUnreadCountsPerPeer(): Flow<List<PeerUnreadCount>>

    @Query("SELECT * FROM messages WHERE local_id = :localId LIMIT 1")
    suspend fun getByLocalId(localId: Long): MessageEntity?

    @Query("SELECT * FROM messages WHERE client_msg_id = :clientMsgId LIMIT 1")
    suspend fun getByClientMsgId(clientMsgId: String): MessageEntity?

    @Query("SELECT * FROM messages WHERE server_msg_id = :serverMsgId LIMIT 1")
    suspend fun getByServerMsgId(serverMsgId: String): MessageEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(message: MessageEntity): Long

    @Query(
        """
        UPDATE messages
        SET server_msg_id = :serverMsgId,
            status = :status,
            error_code = NULL,
            timestamp = :timestamp
        WHERE client_msg_id = :clientMsgId
        """,
    )
    suspend fun markSent(clientMsgId: String, serverMsgId: String, status: String, timestamp: Long)

    @Query("UPDATE messages SET status = 'delivered' WHERE server_msg_id = :serverMsgId")
    suspend fun markDeliveredByServerId(serverMsgId: String)

    @Query("UPDATE messages SET status = :status, error_code = :errorCode WHERE client_msg_id = :clientMsgId")
    suspend fun updateStatus(clientMsgId: String, status: String, errorCode: String?)

    @Query(
        """
        UPDATE messages
        SET local_encrypted_blob_path = :encryptedPath,
            local_file_path = :decryptedPath,
            blob_state = :blobState,
            error_code = :errorCode
        WHERE local_id = :localId
        """,
    )
    suspend fun updateBlobPaths(
        localId: Long,
        encryptedPath: String?,
        decryptedPath: String?,
        blobState: String,
        errorCode: String?,
    )

    @Query("UPDATE messages SET is_read = 1 WHERE peer_code = :peerCode AND direction = 'incoming'")
    suspend fun markConversationRead(peerCode: String)

    @Query("UPDATE messages SET text = :newText, is_edited = 1, edited_at = :editedAt WHERE local_id = :localId")
    suspend fun updateEditedText(localId: Long, newText: String, editedAt: Long)

    @Query("UPDATE messages SET text = :newText, is_edited = 1, edited_at = :editedAt WHERE server_msg_id = :targetId OR client_msg_id = :targetId")
    suspend fun updateEditedTextByWireId(targetId: String, newText: String, editedAt: Long)

    @Query("SELECT * FROM messages WHERE server_msg_id = :targetId OR client_msg_id = :targetId LIMIT 1")
    suspend fun getByAnyWireId(targetId: String): MessageEntity?

    @Query("DELETE FROM messages WHERE peer_code = :peerCode")
    suspend fun deleteConversation(peerCode: String)

    @Query("DELETE FROM messages WHERE local_id = :localId")
    suspend fun deleteByLocalId(localId: Long)
}

@Dao
interface CallLogDao {
    @Query("SELECT * FROM call_logs ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<CallLogEntity>>

    @Query("SELECT * FROM call_logs WHERE outcome IN ('missed_offline', 'missed_no_answer') ORDER BY timestamp DESC")
    fun observeMissedCalls(): Flow<List<CallLogEntity>>

    @Query("SELECT COUNT(*) FROM call_logs WHERE outcome IN ('missed_offline', 'missed_no_answer') AND is_read = 0")
    fun observeUnreadMissedCount(): Flow<Int>

    @Query("SELECT * FROM call_logs WHERE call_id = :callId LIMIT 1")
    suspend fun getByCallId(callId: String): CallLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(callLog: CallLogEntity)

    @Query("UPDATE call_logs SET outcome = :outcome, duration_seconds = :durationSeconds WHERE call_id = :callId")
    suspend fun updateOutcome(callId: String, outcome: String, durationSeconds: Long)

    @Query("UPDATE call_logs SET is_read = 1 WHERE is_read = 0")
    suspend fun markAllRead()

    @Query("DELETE FROM call_logs WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface OutboxDao {
    @Query("SELECT * FROM pending_outbox ORDER BY created_at ASC")
    suspend fun getAllPendingMessages(): List<PendingOutboxEntity>

    @Query("SELECT COUNT(*) FROM pending_outbox")
    fun observePendingCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueMessage(entry: PendingOutboxEntity)

    @Query("UPDATE pending_outbox SET retry_count = retry_count + 1, last_error = :error, updated_at = :now WHERE client_msg_id = :clientMsgId")
    suspend fun recordRetry(clientMsgId: String, error: String?, now: Long)

    @Query("DELETE FROM pending_outbox WHERE client_msg_id = :clientMsgId")
    suspend fun removeMessage(clientMsgId: String)

    @Query("SELECT * FROM pending_event_acks ORDER BY created_at ASC")
    suspend fun getAllPendingAcks(): List<PendingEventAckEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun enqueueAck(ack: PendingEventAckEntity)

    @Query("DELETE FROM pending_event_acks WHERE ack_id = :ackId")
    suspend fun removeAck(ackId: String)
}

@Dao
interface GroupDao {
    @Query("SELECT * FROM groups ORDER BY last_message_time DESC, created_at DESC")
    fun observeAll(): Flow<List<GroupEntity>>

    @Query("SELECT * FROM groups WHERE group_id = :groupId LIMIT 1")
    fun observeById(groupId: String): Flow<GroupEntity?>

    @Query("SELECT * FROM groups WHERE group_id = :groupId LIMIT 1")
    suspend fun getById(groupId: String): GroupEntity?

    @Query("SELECT SUM(unread_count) FROM groups")
    fun observeTotalUnreadCount(): Flow<Int?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(group: GroupEntity)

    @Query("UPDATE groups SET last_message_preview = :preview, last_message_time = :time, unread_count = unread_count + :unreadDelta WHERE group_id = :groupId")
    suspend fun updatePreview(groupId: String, preview: String, time: Long, unreadDelta: Int)

    @Query("UPDATE groups SET unread_count = 0 WHERE group_id = :groupId")
    suspend fun markRead(groupId: String)

    @Query("UPDATE groups SET member_codes_csv = :csv WHERE group_id = :groupId")
    suspend fun updateMembers(groupId: String, csv: String)

    @Query("DELETE FROM groups WHERE group_id = :groupId")
    suspend fun deleteById(groupId: String)
}

@Dao
interface GroupMessageDao {
    @Query("SELECT * FROM group_messages WHERE group_id = :groupId ORDER BY timestamp ASC, local_id ASC")
    fun observeMessages(groupId: String): Flow<List<GroupMessageEntity>>

    @Query("SELECT * FROM group_messages WHERE group_id = :groupId")
    suspend fun getAllForGroup(groupId: String): List<GroupMessageEntity>

    @Query("SELECT * FROM group_messages WHERE local_id = :localId LIMIT 1")
    suspend fun getByLocalId(localId: Long): GroupMessageEntity?

    @Query("SELECT * FROM group_messages WHERE msg_id = :msgId LIMIT 1")
    suspend fun getByMsgId(msgId: String): GroupMessageEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(message: GroupMessageEntity): Long

    @Query("UPDATE group_messages SET status = :status WHERE local_id = :localId")
    suspend fun updateStatus(localId: Long, status: String)

    @Query("UPDATE group_messages SET text = :newText, is_edited = 1 WHERE msg_id = :msgId")
    suspend fun updateEditedText(msgId: String, newText: String)

    @Query("UPDATE group_messages SET local_file_path = :localPath, local_encrypted_blob_path = :encPath WHERE local_id = :localId")
    suspend fun updateFilePaths(localId: Long, localPath: String?, encPath: String?)

    @Query("DELETE FROM group_messages WHERE local_id = :localId")
    suspend fun deleteByLocalId(localId: Long)

    @Query("DELETE FROM group_messages WHERE msg_id = :msgId")
    suspend fun deleteByMsgId(msgId: String)

    @Query("DELETE FROM group_messages WHERE group_id = :groupId")
    suspend fun deleteAllForGroup(groupId: String)
}

@Dao
interface StoryDao {
    @Query("SELECT * FROM stories WHERE expires_at > :now ORDER BY is_mine DESC, created_at DESC")
    fun observeActiveStories(now: Long): Flow<List<StoryEntity>>

    @Query("SELECT * FROM stories WHERE expires_at <= :now")
    suspend fun getExpiredStories(now: Long): List<StoryEntity>

    @Query("SELECT * FROM stories WHERE story_id = :storyId LIMIT 1")
    suspend fun getById(storyId: String): StoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(story: StoryEntity)

    @Query("UPDATE stories SET is_viewed = 1 WHERE story_id = :storyId")
    suspend fun markViewed(storyId: String)

    @Query("UPDATE stories SET local_file_path = :localPath, local_encrypted_blob_path = :encPath WHERE story_id = :storyId")
    suspend fun updateFilePaths(storyId: String, localPath: String?, encPath: String?)

    @Query("DELETE FROM stories WHERE story_id = :storyId")
    suspend fun deleteById(storyId: String)
}
