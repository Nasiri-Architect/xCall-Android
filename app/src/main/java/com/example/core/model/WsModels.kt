// app/src/main/java/com/example/core/model/WsModels.kt
package com.example.core.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import javax.inject.Inject
import javax.inject.Singleton

@JsonClass(generateAdapter = true)
data class PresenceContactPayload(
    @Json(name = "code") val code: String,
    @Json(name = "online") val online: Boolean,
    @Json(name = "last_seen") val lastSeen: Long,
)

@JsonClass(generateAdapter = true)
data class IceCandidatePayload(
    @Json(name = "candidate") val candidate: String,
    @Json(name = "sdpMid") val sdpMid: String? = null,
    @Json(name = "sdpMLineIndex") val sdpMLineIndex: Int = 0,
)

/**
 * Exact client-to-server WebSocket frames defined in RelayServer v1.1.0.
 * No custom renegotiate/reoffer/ICE-restart messages are defined or permitted.
 */
sealed interface WsClientFrame {
    val type: String

    data object Ping : WsClientFrame {
        override val type: String = "ping"
    }

    data class MessageSend(
        val clientMsgId: String,
        val to: String,
        val kind: String,
        val ciphertext: String,
        val blobId: String? = null,
    ) : WsClientFrame {
        override val type: String = "message_send"
    }

    data class MessageAck(
        val msgId: String,
    ) : WsClientFrame {
        override val type: String = "message_ack"
    }

    data class CallInvite(
        val callId: String,
        val to: String,
        val sdp: String,
    ) : WsClientFrame {
        override val type: String = "call_invite"
    }

    data class CallRinging(
        val callId: String,
        val from: String,
    ) : WsClientFrame {
        override val type: String = "call_ringing"
    }

    data class CallAccept(
        val callId: String,
        val sdp: String,
        val from: String,
    ) : WsClientFrame {
        override val type: String = "call_accept"
    }

    data class CallReject(
        val callId: String,
        val reason: String,
        val from: String,
    ) : WsClientFrame {
        override val type: String = "call_reject"
    }

    data class CallBusy(
        val callId: String,
        val from: String,
    ) : WsClientFrame {
        override val type: String = "call_busy"
    }

    data class CallCancel(
        val callId: String,
        val reason: String,
        val from: String,
    ) : WsClientFrame {
        override val type: String = "call_cancel"
    }

    data class CallEnd(
        val callId: String,
        val reason: String,
        val from: String,
    ) : WsClientFrame {
        override val type: String = "call_end"
    }

    data class IceCandidate(
        val callId: String,
        val candidate: IceCandidatePayload,
        val from: String,
    ) : WsClientFrame {
        override val type: String = "ice_candidate"
    }

    data class EventAck(
        val eventId: String,
    ) : WsClientFrame {
        override val type: String = "event_ack"
    }
}

/**
 * Exact server-to-client WebSocket frames defined in RelayServer v1.1.0.
 */
sealed interface WsServerFrame {
    data class Pong(val ts: Long) : WsServerFrame

    data class PresenceSnapshot(
        val contacts: List<PresenceContactPayload>,
        val ts: Long,
    ) : WsServerFrame

    data class Presence(
        val code: String,
        val online: Boolean,
        val ts: Long,
    ) : WsServerFrame

    data class ContactRequest(
        val from: String,
        val ts: Long,
        val senderName: String? = null,
        val senderBio: String? = null,
    ) : WsServerFrame

    data class ContactAccepted(
        val code: String,
        val online: Boolean,
        val ts: Long,
    ) : WsServerFrame

    data class MessageSent(
        val clientMsgId: String,
        val msgId: String,
        val to: String,
        val deliveredNow: Boolean,
        val duplicate: Boolean,
        val ts: Long,
    ) : WsServerFrame

    data class MessageReceive(
        val msgId: String,
        val from: String,
        val kind: String,
        val ciphertext: String,
        val blobId: String?,
        val ts: Long,
    ) : WsServerFrame

    data class MessageDelivered(
        val msgId: String,
        val by: String,
        val ts: Long,
    ) : WsServerFrame

    data class CallInvite(
        val callId: String,
        val from: String,
        val sdp: String,
    ) : WsServerFrame

    data class CallRinging(
        val callId: String,
        val from: String,
    ) : WsServerFrame

    data class CallAccept(
        val callId: String,
        val sdp: String,
        val from: String,
    ) : WsServerFrame

    data class CallReject(
        val callId: String,
        val reason: String,
        val from: String,
    ) : WsServerFrame

    data class CallBusy(
        val callId: String,
        val from: String,
    ) : WsServerFrame

    data class CallCancel(
        val callId: String,
        val reason: String,
        val from: String,
    ) : WsServerFrame

    data class CallEnd(
        val callId: String,
        val reason: String,
        val from: String,
    ) : WsServerFrame

    data class IceCandidate(
        val callId: String,
        val candidate: IceCandidatePayload,
        val from: String,
    ) : WsServerFrame

    data class CallMissed(
        val callId: String,
        val to: String,
        val reason: String,
        val ts: Long,
    ) : WsServerFrame

    data class MissedCall(
        val eventId: String,
        val callId: String,
        val from: String,
        val reason: String,
        val ts: Long,
    ) : WsServerFrame

    data class Error(
        val error: String,
        val ref: String?,
        val ts: Long,
    ) : WsServerFrame

    data class Unknown(val type: String?, val rawJson: String) : WsServerFrame
}

@Singleton
class WsFrameCodec @Inject constructor(
    private val moshi: Moshi,
) {
    private val mapType = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(mapType)
    private val iceAdapter = moshi.adapter(IceCandidatePayload::class.java)

    fun encode(frame: WsClientFrame): String {
        val payload = linkedMapOf<String, Any?>("type" to frame.type)
        when (frame) {
            WsClientFrame.Ping -> Unit
            is WsClientFrame.MessageSend -> {
                payload["client_msg_id"] = frame.clientMsgId
                payload["to"] = frame.to
                payload["kind"] = frame.kind
                payload["ciphertext"] = frame.ciphertext
                if (!frame.blobId.isNullOrBlank()) {
                    payload["blob_id"] = frame.blobId
                }
            }
            is WsClientFrame.MessageAck -> payload["msg_id"] = frame.msgId
            is WsClientFrame.CallInvite -> {
                payload["call_id"] = frame.callId
                payload["to"] = frame.to
                payload["sdp"] = frame.sdp
            }
            is WsClientFrame.CallRinging -> {
                payload["call_id"] = frame.callId
                payload["from"] = frame.from
            }
            is WsClientFrame.CallAccept -> {
                payload["call_id"] = frame.callId
                payload["sdp"] = frame.sdp
                payload["from"] = frame.from
            }
            is WsClientFrame.CallReject -> {
                payload["call_id"] = frame.callId
                payload["reason"] = frame.reason
                payload["from"] = frame.from
            }
            is WsClientFrame.CallBusy -> {
                payload["call_id"] = frame.callId
                payload["from"] = frame.from
            }
            is WsClientFrame.CallCancel -> {
                payload["call_id"] = frame.callId
                payload["reason"] = frame.reason
                payload["from"] = frame.from
            }
            is WsClientFrame.CallEnd -> {
                payload["call_id"] = frame.callId
                payload["reason"] = frame.reason
                payload["from"] = frame.from
            }
            is WsClientFrame.IceCandidate -> {
                payload["call_id"] = frame.callId
                payload["candidate"] = linkedMapOf(
                    "candidate" to frame.candidate.candidate,
                    "sdpMid" to frame.candidate.sdpMid,
                    "sdpMLineIndex" to frame.candidate.sdpMLineIndex,
                )
                payload["from"] = frame.from
            }
            is WsClientFrame.EventAck -> payload["event_id"] = frame.eventId
        }
        return mapAdapter.toJson(payload)
    }

    fun decode(rawJson: String): WsServerFrame {
        val map = try {
            mapAdapter.fromJson(rawJson)
        } catch (_: Throwable) {
            return WsServerFrame.Unknown(null, rawJson)
        } ?: return WsServerFrame.Unknown(null, rawJson)

        val type = map["type"] as? String ?: return WsServerFrame.Unknown(null, rawJson)
        return when (type) {
            "pong" -> WsServerFrame.Pong(ts = map.longValue("ts"))
            "presence_snapshot" -> {
                val rawList = map["contacts"] as? List<*> ?: emptyList<Any>()
                val parsed = rawList.mapNotNull { entry ->
                    val contactMap = entry as? Map<*, *> ?: return@mapNotNull null
                    val code = contactMap["code"] as? String ?: return@mapNotNull null
                    val online = contactMap["online"] as? Boolean ?: false
                    val lastSeen = (contactMap["last_seen"] as? Number)?.toLong() ?: 0L
                    PresenceContactPayload(code = code, online = online, lastSeen = lastSeen)
                }
                WsServerFrame.PresenceSnapshot(contacts = parsed, ts = map.longValue("ts"))
            }
            "presence" -> WsServerFrame.Presence(
                code = map.stringValue("code"),
                online = map.boolValue("online"),
                ts = map.longValue("ts"),
            )
            "contact_request" -> WsServerFrame.ContactRequest(
                from = map.stringValue("from"),
                ts = map.longValue("ts"),
                senderName = (map["sender_name"] as? String)?.takeIf { it.isNotBlank() },
                senderBio = (map["sender_bio"] as? String)?.takeIf { it.isNotBlank() },
            )
            "contact_accepted" -> WsServerFrame.ContactAccepted(
                code = map.stringValue("code"),
                online = map.boolValue("online"),
                ts = map.longValue("ts"),
            )
            "message_sent" -> WsServerFrame.MessageSent(
                clientMsgId = map.stringValue("client_msg_id"),
                msgId = map.stringValue("msg_id"),
                to = map.stringValue("to"),
                deliveredNow = map.boolValue("delivered_now"),
                duplicate = map.boolValue("duplicate"),
                ts = map.longValue("ts"),
            )
            "message_receive" -> WsServerFrame.MessageReceive(
                msgId = map.stringValue("msg_id"),
                from = map.stringValue("from"),
                kind = map.stringValue("kind"),
                ciphertext = map.stringValue("ciphertext"),
                blobId = (map["blob_id"] as? String)?.takeIf { it.isNotBlank() },
                ts = map.longValue("ts"),
            )
            "message_delivered" -> WsServerFrame.MessageDelivered(
                msgId = map.stringValue("msg_id"),
                by = map.stringValue("by"),
                ts = map.longValue("ts"),
            )
            "call_invite" -> WsServerFrame.CallInvite(
                callId = map.stringValue("call_id"),
                from = map.stringValue("from"),
                sdp = map.stringValue("sdp"),
            )
            "call_ringing" -> WsServerFrame.CallRinging(
                callId = map.stringValue("call_id"),
                from = map.stringValue("from"),
            )
            "call_accept" -> WsServerFrame.CallAccept(
                callId = map.stringValue("call_id"),
                sdp = map.stringValue("sdp"),
                from = map.stringValue("from"),
            )
            "call_reject" -> WsServerFrame.CallReject(
                callId = map.stringValue("call_id"),
                reason = map.stringValue("reason"),
                from = map.stringValue("from"),
            )
            "call_busy" -> WsServerFrame.CallBusy(
                callId = map.stringValue("call_id"),
                from = map.stringValue("from"),
            )
            "call_cancel" -> WsServerFrame.CallCancel(
                callId = map.stringValue("call_id"),
                reason = map.stringValue("reason"),
                from = map.stringValue("from"),
            )
            "call_end" -> WsServerFrame.CallEnd(
                callId = map.stringValue("call_id"),
                reason = map.stringValue("reason"),
                from = map.stringValue("from"),
            )
            "ice_candidate" -> {
                val candMap = map["candidate"] as? Map<*, *>
                val payload = if (candMap != null) {
                    IceCandidatePayload(
                        candidate = candMap["candidate"] as? String ?: "",
                        sdpMid = candMap["sdpMid"] as? String,
                        sdpMLineIndex = (candMap["sdpMLineIndex"] as? Number)?.toInt() ?: 0,
                    )
                } else {
                    (map["candidate"] as? String)?.let {
                        runCatching { iceAdapter.fromJson(it) }.getOrNull()
                    } ?: IceCandidatePayload(candidate = "")
                }
                WsServerFrame.IceCandidate(
                    callId = map.stringValue("call_id"),
                    candidate = payload,
                    from = map.stringValue("from"),
                )
            }
            "call_missed" -> WsServerFrame.CallMissed(
                callId = map.stringValue("call_id"),
                to = map.stringValue("to"),
                reason = map.stringValue("reason"),
                ts = map.longValue("ts"),
            )
            "missed_call" -> WsServerFrame.MissedCall(
                eventId = map.stringValue("event_id"),
                callId = map.stringValue("call_id"),
                from = map.stringValue("from"),
                reason = map.stringValue("reason"),
                ts = map.longValue("ts"),
            )
            "error" -> WsServerFrame.Error(
                error = map.stringValue("error"),
                ref = map["ref"] as? String,
                ts = map.longValue("ts"),
            )
            else -> WsServerFrame.Unknown(type, rawJson)
        }
    }

    private fun Map<String, Any?>.stringValue(key: String): String =
        this[key] as? String ?: ""

    private fun Map<String, Any?>.longValue(key: String): Long =
        (this[key] as? Number)?.toLong() ?: 0L

    private fun Map<String, Any?>.boolValue(key: String): Boolean =
        this[key] as? Boolean ?: false
}
