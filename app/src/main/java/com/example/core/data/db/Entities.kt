// app/src/main/java/com/example/core/data/db/Entities.kt
package com.example.core.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.core.model.UserCode

@Entity(tableName = "contacts")
data class ContactEntity(
    @PrimaryKey
    @ColumnInfo(name = "code") val code: String,
    @ColumnInfo(name = "local_alias") val localAlias: String? = null,
    @ColumnInfo(name = "is_online") val isOnline: Boolean = false,
    @ColumnInfo(name = "last_seen") val lastSeen: Long = 0L,
    @ColumnInfo(name = "accepted_at") val acceptedAt: Long = 0L,
    @ColumnInfo(name = "is_blocked") val isBlocked: Boolean = false,
    @ColumnInfo(name = "ed25519_public_key") val ed25519PublicKey: String? = null,
    @ColumnInfo(name = "x25519_public_key") val x25519PublicKey: String? = null,
    @ColumnInfo(name = "keys_updated_at") val keysUpdatedAt: Long = 0L,
    @ColumnInfo(name = "remote_name") val remoteName: String? = null,
    @ColumnInfo(name = "remote_bio") val remoteBio: String? = null,
    @ColumnInfo(name = "remote_avatar_path") val remoteAvatarPath: String? = null,
) {
    val displayName: String
        get() = localAlias?.takeIf { it.isNotBlank() }
            ?: remoteName?.takeIf { it.isNotBlank() }
            ?: UserCode.format(code)
}

@Entity(tableName = "contact_requests")
data class ContactRequestEntity(
    @PrimaryKey
    @ColumnInfo(name = "code") val code: String,
    @ColumnInfo(name = "direction") val direction: String, // "incoming" | "outgoing"
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "sender_name") val senderName: String? = null,
    @ColumnInfo(name = "sender_bio") val senderBio: String? = null,
    @ColumnInfo(name = "sender_avatar_path") val senderAvatarPath: String? = null,
)

@Entity(
    tableName = "messages",
    indices = [
        Index(value = ["client_msg_id"], unique = true),
        Index(value = ["server_msg_id"], unique = true),
        Index(value = ["peer_code", "timestamp"]),
    ],
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "local_id") val localId: Long = 0L,
    @ColumnInfo(name = "client_msg_id") val clientMsgId: String,
    @ColumnInfo(name = "server_msg_id") val serverMsgId: String? = null,
    @ColumnInfo(name = "peer_code") val peerCode: String,
    @ColumnInfo(name = "direction") val direction: String, // "incoming" | "outgoing"
    @ColumnInfo(name = "kind") val kind: String, // "text" | "file" | "voice"
    @ColumnInfo(name = "status") val status: String, // "queued" | "sent" | "delivered" | "failed"
    @ColumnInfo(name = "text") val text: String? = null,
    @ColumnInfo(name = "blob_id") val blobId: String? = null,
    @ColumnInfo(name = "blob_key") val blobKey: String? = null,
    @ColumnInfo(name = "blob_nonce") val blobNonce: String? = null,
    @ColumnInfo(name = "mime_type") val mimeType: String? = null,
    @ColumnInfo(name = "file_name") val fileName: String? = null,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long? = null,
    @ColumnInfo(name = "duration_ms") val durationMs: Long? = null,
    @ColumnInfo(name = "local_file_path") val localFilePath: String? = null,
    @ColumnInfo(name = "local_encrypted_blob_path") val localEncryptedBlobPath: String? = null,
    @ColumnInfo(name = "blob_state") val blobState: String = BLOB_NONE,
    @ColumnInfo(name = "error_code") val errorCode: String? = null,
    @ColumnInfo(name = "timestamp") val timestamp: Long,
    @ColumnInfo(name = "is_read") val isRead: Boolean = false,
    @ColumnInfo(name = "is_edited") val isEdited: Boolean = false,
    @ColumnInfo(name = "edited_at") val editedAt: Long? = null,
) {
    companion object {
        const val DIR_INCOMING = "incoming"
        const val DIR_OUTGOING = "outgoing"

        const val KIND_TEXT = "text"
        const val KIND_FILE = "file"
        const val KIND_VOICE = "voice"

        const val STATUS_QUEUED = "queued"
        const val STATUS_SENT = "sent"
        const val STATUS_DELIVERED = "delivered"
        const val STATUS_FAILED = "failed"

        const val BLOB_NONE = "none"
        const val BLOB_PENDING_UPLOAD = "pending_upload"
        const val BLOB_UPLOADED = "uploaded"
        const val BLOB_PENDING_DOWNLOAD = "pending_download"
        const val BLOB_DOWNLOADED = "downloaded"
        const val BLOB_FAILED = "failed"
    }
}

@Entity(
    tableName = "call_logs",
    indices = [
        Index(value = ["call_id"], unique = true),
        Index(value = ["event_id"]),
        Index(value = ["timestamp"]),
    ],
)
data class CallLogEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id") val id: Long = 0L,
    @ColumnInfo(name = "call_id") val callId: String,
    @ColumnInfo(name = "event_id") val eventId: String? = null,
    @ColumnInfo(name = "peer_code") val peerCode: String,
    @ColumnInfo(name = "direction") val direction: String, // "incoming" | "outgoing"
    @ColumnInfo(name = "outcome") val outcome: String,
    @ColumnInfo(name = "duration_seconds") val durationSeconds: Long = 0L,
    @ColumnInfo(name = "timestamp") val timestamp: Long,
    @ColumnInfo(name = "is_read") val isRead: Boolean = false,
) {
    companion object {
        const val DIR_INCOMING = "incoming"
        const val DIR_OUTGOING = "outgoing"

        const val OUTCOME_ANSWERED = "answered"
        const val OUTCOME_MISSED_OFFLINE = "missed_offline"
        const val OUTCOME_MISSED_NO_ANSWER = "missed_no_answer"
        const val OUTCOME_REJECTED = "rejected"
        const val OUTCOME_BUSY = "busy"
        const val OUTCOME_CANCELLED = "cancelled"
        const val OUTCOME_ENDED = "ended"
    }
}

@Entity(tableName = "pending_outbox")
data class PendingOutboxEntity(
    @PrimaryKey
    @ColumnInfo(name = "client_msg_id") val clientMsgId: String,
    @ColumnInfo(name = "recipient_code") val recipientCode: String,
    @ColumnInfo(name = "kind") val kind: String,
    @ColumnInfo(name = "ciphertext") val ciphertext: String,
    @ColumnInfo(name = "blob_id") val blobId: String? = null,
    @ColumnInfo(name = "retry_count") val retryCount: Int = 0,
    @ColumnInfo(name = "last_error") val lastError: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(tableName = "pending_event_acks")
data class PendingEventAckEntity(
    @PrimaryKey
    @ColumnInfo(name = "ack_id") val ackId: String,
    @ColumnInfo(name = "ack_type") val ackType: String, // "message_ack" | "event_ack"
    @ColumnInfo(name = "created_at") val createdAt: Long,
) {
    companion object {
        const val TYPE_MESSAGE_ACK = "message_ack"
        const val TYPE_EVENT_ACK = "event_ack"
    }
}

data class PeerUnreadCount(
    val peerCode: String,
    val unreadCount: Int,
)

@Entity(tableName = "groups")
data class GroupEntity(
    @PrimaryKey
    @ColumnInfo(name = "group_id") val groupId: String,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "description") val description: String = "",
    @ColumnInfo(name = "type") val type: String = TYPE_GROUP, // "group" | "channel"
    @ColumnInfo(name = "owner_code") val ownerCode: String,
    @ColumnInfo(name = "member_codes_csv") val memberCodesCsv: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "last_message_preview") val lastMessagePreview: String = "",
    @ColumnInfo(name = "last_message_time") val lastMessageTime: Long = createdAt,
    @ColumnInfo(name = "unread_count") val unreadCount: Int = 0,
) {
    val memberCodes: List<String>
        get() = memberCodesCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    val isChannel: Boolean
        get() = type == TYPE_CHANNEL

    companion object {
        const val TYPE_GROUP = "group"
        const val TYPE_CHANNEL = "channel"
    }
}

@Entity(
    tableName = "group_messages",
    indices = [
        Index(value = ["msg_id"], unique = true),
        Index(value = ["group_id", "timestamp"]),
    ],
)
data class GroupMessageEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "local_id") val localId: Long = 0L,
    @ColumnInfo(name = "msg_id") val msgId: String,
    @ColumnInfo(name = "group_id") val groupId: String,
    @ColumnInfo(name = "sender_code") val senderCode: String,
    @ColumnInfo(name = "kind") val kind: String = MessageEntity.KIND_TEXT,
    @ColumnInfo(name = "text") val text: String? = null,
    @ColumnInfo(name = "blob_id") val blobId: String? = null,
    @ColumnInfo(name = "blob_key") val blobKey: String? = null,
    @ColumnInfo(name = "blob_nonce") val blobNonce: String? = null,
    @ColumnInfo(name = "mime_type") val mimeType: String? = null,
    @ColumnInfo(name = "file_name") val fileName: String? = null,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long? = null,
    @ColumnInfo(name = "duration_ms") val durationMs: Long? = null,
    @ColumnInfo(name = "local_file_path") val localFilePath: String? = null,
    @ColumnInfo(name = "local_encrypted_blob_path") val localEncryptedBlobPath: String? = null,
    @ColumnInfo(name = "timestamp") val timestamp: Long,
    @ColumnInfo(name = "is_edited") val isEdited: Boolean = false,
    @ColumnInfo(name = "is_outgoing") val isOutgoing: Boolean = false,
    @ColumnInfo(name = "status") val status: String = MessageEntity.STATUS_SENT,
)

@Entity(
    tableName = "stories",
    indices = [
        Index(value = ["author_code", "created_at"]),
    ],
)
data class StoryEntity(
    @PrimaryKey
    @ColumnInfo(name = "story_id") val storyId: String,
    @ColumnInfo(name = "author_code") val authorCode: String,
    @ColumnInfo(name = "text") val text: String? = null,
    @ColumnInfo(name = "bg_color_hex") val bgColorHex: String = "#0E7490",
    @ColumnInfo(name = "blob_id") val blobId: String? = null,
    @ColumnInfo(name = "blob_key") val blobKey: String? = null,
    @ColumnInfo(name = "blob_nonce") val blobNonce: String? = null,
    @ColumnInfo(name = "mime_type") val mimeType: String? = null,
    @ColumnInfo(name = "local_file_path") val localFilePath: String? = null,
    @ColumnInfo(name = "local_encrypted_blob_path") val localEncryptedBlobPath: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "expires_at") val expiresAt: Long,
    @ColumnInfo(name = "is_viewed") val isViewed: Boolean = false,
    @ColumnInfo(name = "is_mine") val isMine: Boolean = false,
)
