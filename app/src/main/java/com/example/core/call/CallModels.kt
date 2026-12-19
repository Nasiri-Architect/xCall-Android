// app/src/main/java/com/example/core/call/CallModels.kt
package com.example.core.call

enum class CallPhase {
    IDLE,
    OUTGOING_PREPARING,
    OUTGOING_RINGING,
    INCOMING_RINGING,
    CONNECTING,
    ACTIVE,
    ENDED,
}

enum class CallEndReason {
    NONE,
    HANGUP,
    DECLINED,
    BUSY,
    MISSED_OFFLINE,
    MISSED_NO_ANSWER,
    CANCELLED,
    NETWORK_ERROR,
    PERMISSION_DENIED,
}

data class CallUiState(
    val callId: String? = null,
    val peerCode: String = "",
    val peerDisplayName: String = "",
    val isIncoming: Boolean = false,
    val isVideoCall: Boolean = false,
    val isLocalVideoEnabled: Boolean = false,
    val isRemoteVideoEnabled: Boolean = false,
    val isFrontCamera: Boolean = true,
    val pendingVideoUpgradeIncoming: Boolean = false,
    val pendingVideoUpgradeOutgoing: Boolean = false,
    val phase: CallPhase = CallPhase.IDLE,
    val endReason: CallEndReason = CallEndReason.NONE,
    val durationSeconds: Long = 0L,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val shouldPromptVoiceMessage: Boolean = false,
    val errorDetail: String? = null,
) {
    val isOngoing: Boolean
        get() = phase != CallPhase.IDLE && phase != CallPhase.ENDED
}
