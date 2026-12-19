// app/src/main/java/com/example/core/call/CallSessionManager.kt
package com.example.core.call

import android.content.Context
import android.content.Intent
import com.example.core.crypto.SecureIdentityStore
import com.example.core.data.db.CallLogEntity
import com.example.core.data.prefs.AppLanguage
import com.example.core.data.prefs.AppPreferences
import com.example.core.data.prefs.VideoQualityPreset
import com.example.core.data.repository.CallHistoryRepository
import com.example.core.data.repository.ContactsRepository
import com.example.core.model.IceCandidatePayload
import com.example.core.model.TurnCredentialsResponse
import com.example.core.model.WsClientFrame
import com.example.core.model.WsServerFrame
import com.example.core.network.ApiResult
import com.example.core.service.NotificationHelper
import com.example.core.service.WebSocketSession
import com.example.ui.call.CallActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.webrtc.EglBase
import org.webrtc.PeerConnection
import org.webrtc.VideoTrack
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Orchestrates live voice & video call signaling using the exact RelayServer v1.1.0 protocol,
 * manages WebRTC media sessions, mid-call voice-to-video upgrades over the DTLS DataChannel,
 * call audio routing, foreground service notifications, and local call history logging.
 */
@Singleton
class CallSessionManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val identityStore: SecureIdentityStore,
    private val wsSession: WebSocketSession,
    private val contactsRepository: ContactsRepository,
    private val callHistoryRepository: CallHistoryRepository,
    private val notificationHelper: NotificationHelper,
    private val appPreferences: AppPreferences,
    private val callAudioManager: CallAudioManager,
    private val webRtcAudioClient: WebRtcAudioClient,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _uiState = MutableStateFlow(CallUiState())
    val uiState: StateFlow<CallUiState> = _uiState.asStateFlow()

    val localVideoTrackFlow: StateFlow<VideoTrack?> = webRtcAudioClient.localVideoTrackFlow
    val remoteVideoTrackFlow: StateFlow<VideoTrack?> = webRtcAudioClient.remoteVideoTrackFlow

    fun getEglBaseContext(): EglBase.Context = webRtcAudioClient.getEglBaseContext()

    @Volatile
    private var pendingIncomingOfferSdp: String? = null
    private var callTimerJob: Job? = null
    private var ringTimeoutJob: Job? = null
    private var callConnectedAtMs: Long = 0L

    private val webRtcListener = object : WebRtcAudioClient.Listener {
        override fun onLocalIceCandidate(candidate: IceCandidatePayload) {
            val state = _uiState.value
            val callId = state.callId ?: return
            val myCode = identityStore.currentIdentity()?.code ?: return
            wsSession.send(
                WsClientFrame.IceCandidate(
                    callId = callId,
                    candidate = candidate,
                    from = myCode,
                ),
            )
        }

        override fun onConnectionStateChanged(state: PeerConnection.PeerConnectionState) {
            val current = _uiState.value
            if (!current.isOngoing) return
            when (state) {
                PeerConnection.PeerConnectionState.CONNECTED -> {
                    markCallActive()
                }
                PeerConnection.PeerConnectionState.FAILED -> {
                    scope.launch {
                        finishCall(
                            reason = CallEndReason.NETWORK_ERROR,
                            outcome = CallLogEntity.OUTCOME_ENDED,
                            sendHangup = true,
                            promptVoice = true,
                        )
                    }
                }
                PeerConnection.PeerConnectionState.CLOSED -> Unit
                else -> Unit
            }
        }

        override fun onControlMessage(json: String) {
            handleControlMessage(json)
        }

        override fun onRemoteVideoTrackChanged(available: Boolean) {
            val current = _uiState.value
            if (!current.isOngoing) return
            _uiState.value = current.copy(
                isVideoCall = current.isVideoCall || available,
                isRemoteVideoEnabled = available,
            )
        }
    }

    fun startOutgoingCall(peerCode: String, isVideo: Boolean = false) {
        val current = _uiState.value
        if (current.isOngoing) {
            launchCallActivity()
            return
        }
        val myCode = identityStore.currentIdentity()?.code ?: return
        val callId = UUID.randomUUID().toString()

        scope.launch {
            val contact = contactsRepository.getContact(peerCode)
            val displayName = contact?.displayName ?: peerCode

            _uiState.value = CallUiState(
                callId = callId,
                peerCode = peerCode,
                peerDisplayName = displayName,
                isIncoming = false,
                isVideoCall = isVideo,
                isLocalVideoEnabled = isVideo,
                isRemoteVideoEnabled = isVideo,
                isFrontCamera = true,
                phase = CallPhase.OUTGOING_PREPARING,
                isMuted = false,
                isSpeakerOn = isVideo,
            )
            callAudioManager.enterCallAudioMode(speakerOn = isVideo)
            CallForegroundService.startOrUpdate(context, CallForegroundService.MODE_ACTIVE)
            launchCallActivity()

            if (!wsSession.isConnected()) {
                callHistoryRepository.recordOutgoingCall(
                    callId = callId,
                    peerCode = peerCode,
                    outcome = CallLogEntity.OUTCOME_MISSED_OFFLINE,
                )
                finishCall(
                    reason = CallEndReason.MISSED_OFFLINE,
                    outcome = CallLogEntity.OUTCOME_MISSED_OFFLINE,
                    sendHangup = false,
                    promptVoice = true,
                )
                return@launch
            }

            val turnCreds = fetchTurnCredentialsOrNull()
            val bitrateBps = currentAudioBitrateBps()
            val videoQuality = currentVideoQuality()
            val started = runCatching {
                webRtcAudioClient.startSession(
                    turnCredentials = turnCreds,
                    isCaller = true,
                    isVideo = isVideo,
                    videoQuality = videoQuality,
                    listener = webRtcListener,
                )
            }.getOrDefault(false)

            if (!started) {
                finishCall(
                    reason = CallEndReason.NETWORK_ERROR,
                    outcome = CallLogEntity.OUTCOME_CANCELLED,
                    sendHangup = false,
                    promptVoice = true,
                )
                return@launch
            }

            try {
                val offerSdp = webRtcAudioClient.createOffer(bitrateBps, offerVideo = isVideo)
                val sent = wsSession.send(
                    WsClientFrame.CallInvite(
                        callId = callId,
                        to = peerCode,
                        sdp = offerSdp,
                    ),
                )
                if (!sent) {
                    finishCall(
                        reason = CallEndReason.NETWORK_ERROR,
                        outcome = CallLogEntity.OUTCOME_MISSED_OFFLINE,
                        sendHangup = false,
                        promptVoice = true,
                    )
                    return@launch
                }
                callHistoryRepository.recordOutgoingCall(
                    callId = callId,
                    peerCode = peerCode,
                    outcome = CallLogEntity.OUTCOME_CANCELLED,
                )
                _uiState.value = _uiState.value.copy(phase = CallPhase.OUTGOING_RINGING)
                startRingTimeout(isIncoming = false, expectedCallId = callId, myCode = myCode)
            } catch (t: Throwable) {
                finishCall(
                    reason = CallEndReason.NETWORK_ERROR,
                    outcome = CallLogEntity.OUTCOME_CANCELLED,
                    sendHangup = false,
                    promptVoice = true,
                    errorDetail = t.message,
                )
            }
        }
    }

    fun handleIncomingInvite(frame: WsServerFrame.CallInvite) {
        val myCode = identityStore.currentIdentity()?.code ?: return
        val current = _uiState.value
        if (current.isOngoing && current.callId != frame.callId) {
            wsSession.send(
                WsClientFrame.CallBusy(
                    callId = frame.callId,
                    from = myCode,
                ),
            )
            return
        }
        if (current.callId == frame.callId && current.isOngoing) return

        pendingIncomingOfferSdp = frame.sdp
        val isVideo = WebRtcAudioClient.isVideoSdp(frame.sdp)

        scope.launch {
            val contact = contactsRepository.getContact(frame.from)
            val displayName = contact?.displayName ?: frame.from
            val language = currentLanguage()

            _uiState.value = CallUiState(
                callId = frame.callId,
                peerCode = frame.from,
                peerDisplayName = displayName,
                isIncoming = true,
                isVideoCall = isVideo,
                isLocalVideoEnabled = isVideo,
                isRemoteVideoEnabled = isVideo,
                isFrontCamera = true,
                isSpeakerOn = isVideo,
                phase = CallPhase.INCOMING_RINGING,
            )

            callHistoryRepository.recordIncomingCall(
                callId = frame.callId,
                peerCode = frame.from,
                outcome = CallLogEntity.OUTCOME_MISSED_NO_ANSWER,
                isRead = false,
            )

            wsSession.send(
                WsClientFrame.CallRinging(
                    callId = frame.callId,
                    from = myCode,
                ),
            )

            callAudioManager.startIncomingRinging()
            CallForegroundService.startOrUpdate(context, CallForegroundService.MODE_INCOMING)
            notificationHelper.showIncomingCallNotification(
                callId = frame.callId,
                callerDisplayName = displayName,
                callerCode = frame.from,
                isVideo = isVideo,
                language = language,
            )
            launchCallActivity()
            startRingTimeout(isIncoming = true, expectedCallId = frame.callId, myCode = myCode)
        }
    }

    fun answerIncomingCall(cameraGranted: Boolean = true) {
        val state = _uiState.value
        val callId = state.callId ?: return
        val offerSdp = pendingIncomingOfferSdp ?: return
        if (state.phase != CallPhase.INCOMING_RINGING) return
        val myCode = identityStore.currentIdentity()?.code ?: return

        val enableLocalVideo = state.isVideoCall && cameraGranted
        val speakerOn = state.isVideoCall || state.isSpeakerOn

        ringTimeoutJob?.cancel()
        notificationHelper.dismissIncomingCallNotification()
        callAudioManager.enterCallAudioMode(speakerOn = speakerOn)
        _uiState.value = state.copy(
            phase = CallPhase.CONNECTING,
            isLocalVideoEnabled = enableLocalVideo,
            isSpeakerOn = speakerOn,
        )
        CallForegroundService.startOrUpdate(context, CallForegroundService.MODE_ACTIVE)

        scope.launch {
            val turnCreds = fetchTurnCredentialsOrNull()
            val bitrateBps = currentAudioBitrateBps()
            val videoQuality = currentVideoQuality()
            val started = runCatching {
                webRtcAudioClient.startSession(
                    turnCredentials = turnCreds,
                    isCaller = false,
                    isVideo = enableLocalVideo,
                    videoQuality = videoQuality,
                    listener = webRtcListener,
                )
            }.getOrDefault(false)

            if (!started) {
                wsSession.send(
                    WsClientFrame.CallReject(
                        callId = callId,
                        reason = "media_error",
                        from = myCode,
                    ),
                )
                finishCall(
                    reason = CallEndReason.NETWORK_ERROR,
                    outcome = CallLogEntity.OUTCOME_MISSED_NO_ANSWER,
                    sendHangup = false,
                    promptVoice = false,
                )
                return@launch
            }

            try {
                val answerSdp = webRtcAudioClient.setRemoteOfferAndCreateAnswer(
                    remoteOfferSdp = offerSdp,
                    opusBitrateBps = bitrateBps,
                    acceptVideo = state.isVideoCall,
                )
                pendingIncomingOfferSdp = null
                wsSession.send(
                    WsClientFrame.CallAccept(
                        callId = callId,
                        sdp = answerSdp,
                        from = myCode,
                    ),
                )
                callHistoryRepository.updateOutcome(callId, CallLogEntity.OUTCOME_ANSWERED, 0L)
            } catch (t: Throwable) {
                finishCall(
                    reason = CallEndReason.NETWORK_ERROR,
                    outcome = CallLogEntity.OUTCOME_MISSED_NO_ANSWER,
                    sendHangup = true,
                    promptVoice = false,
                    errorDetail = t.message,
                )
            }
        }
    }

    fun declineIncomingCall() {
        val state = _uiState.value
        val callId = state.callId ?: return
        val myCode = identityStore.currentIdentity()?.code ?: return
        if (state.phase != CallPhase.INCOMING_RINGING) {
            hangupOrCancel()
            return
        }
        wsSession.send(
            WsClientFrame.CallReject(
                callId = callId,
                reason = "declined",
                from = myCode,
            ),
        )
        scope.launch {
            finishCall(
                reason = CallEndReason.DECLINED,
                outcome = CallLogEntity.OUTCOME_REJECTED,
                sendHangup = false,
                promptVoice = false,
            )
        }
    }

    fun hangupOrCancel() {
        val state = _uiState.value
        if (!state.isOngoing) return
        val callId = state.callId
        val myCode = identityStore.currentIdentity()?.code
        val outcome = when (state.phase) {
            CallPhase.ACTIVE -> CallLogEntity.OUTCOME_ANSWERED
            CallPhase.INCOMING_RINGING -> CallLogEntity.OUTCOME_REJECTED
            else -> CallLogEntity.OUTCOME_CANCELLED
        }
        if (callId != null && myCode != null) {
            when (state.phase) {
                CallPhase.OUTGOING_PREPARING,
                CallPhase.OUTGOING_RINGING,
                -> wsSession.send(
                    WsClientFrame.CallCancel(
                        callId = callId,
                        reason = "cancelled",
                        from = myCode,
                    ),
                )
                CallPhase.INCOMING_RINGING -> wsSession.send(
                    WsClientFrame.CallReject(
                        callId = callId,
                        reason = "declined",
                        from = myCode,
                    ),
                )
                else -> wsSession.send(
                    WsClientFrame.CallEnd(
                        callId = callId,
                        reason = "hangup",
                        from = myCode,
                    ),
                )
            }
        }
        scope.launch {
            finishCall(
                reason = if (state.phase == CallPhase.OUTGOING_RINGING || state.phase == CallPhase.OUTGOING_PREPARING) {
                    CallEndReason.CANCELLED
                } else {
                    CallEndReason.HANGUP
                },
                outcome = outcome,
                sendHangup = false,
                promptVoice = false,
            )
        }
    }

    fun handleServerSignal(frame: WsServerFrame) {
        when (frame) {
            is WsServerFrame.CallInvite -> handleIncomingInvite(frame)
            is WsServerFrame.CallRinging -> {
                val state = _uiState.value
                if (state.callId == frame.callId && state.phase == CallPhase.OUTGOING_PREPARING) {
                    _uiState.value = state.copy(phase = CallPhase.OUTGOING_RINGING)
                }
            }
            is WsServerFrame.CallAccept -> {
                val state = _uiState.value
                if (state.callId != frame.callId || state.isIncoming) return
                ringTimeoutJob?.cancel()
                _uiState.value = state.copy(phase = CallPhase.CONNECTING)
                scope.launch {
                    try {
                        webRtcAudioClient.applyRemoteAnswer(frame.sdp)
                        callHistoryRepository.updateOutcome(frame.callId, CallLogEntity.OUTCOME_ANSWERED, 0L)
                    } catch (t: Throwable) {
                        finishCall(
                            reason = CallEndReason.NETWORK_ERROR,
                            outcome = CallLogEntity.OUTCOME_CANCELLED,
                            sendHangup = true,
                            promptVoice = true,
                            errorDetail = t.message,
                        )
                    }
                }
            }
            is WsServerFrame.CallReject -> {
                val state = _uiState.value
                if (state.callId != frame.callId) return
                scope.launch {
                    finishCall(
                        reason = CallEndReason.DECLINED,
                        outcome = CallLogEntity.OUTCOME_REJECTED,
                        sendHangup = false,
                        promptVoice = !state.isIncoming,
                    )
                }
            }
            is WsServerFrame.CallBusy -> {
                val state = _uiState.value
                if (state.callId != frame.callId) return
                scope.launch {
                    finishCall(
                        reason = CallEndReason.BUSY,
                        outcome = CallLogEntity.OUTCOME_BUSY,
                        sendHangup = false,
                        promptVoice = true,
                    )
                }
            }
            is WsServerFrame.CallCancel -> {
                val state = _uiState.value
                if (state.callId != frame.callId) return
                scope.launch {
                    finishCall(
                        reason = CallEndReason.CANCELLED,
                        outcome = CallLogEntity.OUTCOME_MISSED_NO_ANSWER,
                        sendHangup = false,
                        promptVoice = false,
                    )
                }
            }
            is WsServerFrame.CallEnd -> {
                val state = _uiState.value
                if (state.callId != frame.callId) return
                scope.launch {
                    finishCall(
                        reason = CallEndReason.HANGUP,
                        outcome = CallLogEntity.OUTCOME_ANSWERED,
                        sendHangup = false,
                        promptVoice = false,
                    )
                }
            }
            is WsServerFrame.IceCandidate -> {
                val state = _uiState.value
                if (state.callId != frame.callId) return
                webRtcAudioClient.addRemoteIceCandidate(frame.candidate)
            }
            is WsServerFrame.CallMissed -> {
                val state = _uiState.value
                if (state.callId != frame.callId) return
                val isOffline = frame.reason == "offline"
                scope.launch {
                    finishCall(
                        reason = if (isOffline) CallEndReason.MISSED_OFFLINE else CallEndReason.MISSED_NO_ANSWER,
                        outcome = if (isOffline) {
                            CallLogEntity.OUTCOME_MISSED_OFFLINE
                        } else {
                            CallLogEntity.OUTCOME_MISSED_NO_ANSWER
                        },
                        sendHangup = false,
                        promptVoice = true,
                    )
                }
            }
            else -> Unit
        }
    }

    fun toggleMute() {
        val current = _uiState.value
        val next = !current.isMuted
        webRtcAudioClient.setLocalAudioMuted(next)
        callAudioManager.setMicrophoneMute(next)
        _uiState.value = current.copy(isMuted = next)
    }

    fun toggleSpeaker() {
        val current = _uiState.value
        val next = !current.isSpeakerOn
        callAudioManager.setSpeakerphone(next)
        _uiState.value = current.copy(isSpeakerOn = next)
    }

    fun toggleCamera() {
        val current = _uiState.value
        if (!current.isVideoCall) return
        val next = !current.isLocalVideoEnabled
        if (next) {
            scope.launch {
                val quality = currentVideoQuality()
                val ok = webRtcAudioClient.enableLocalVideoForUpgrade(quality)
                if (ok) {
                    webRtcAudioClient.setLocalVideoEnabled(true)
                    _uiState.value = _uiState.value.copy(isLocalVideoEnabled = true)
                    sendCameraState(true)
                }
            }
        } else {
            webRtcAudioClient.setLocalVideoEnabled(false)
            _uiState.value = current.copy(isLocalVideoEnabled = false)
            sendCameraState(false)
        }
    }

    fun switchCamera() {
        if (!_uiState.value.isVideoCall) return
        webRtcAudioClient.switchCamera { isFront ->
            _uiState.value = _uiState.value.copy(isFrontCamera = isFront)
        }
    }

    fun requestUpgradeToVideo() {
        val current = _uiState.value
        if (current.phase != CallPhase.ACTIVE || current.isVideoCall || current.pendingVideoUpgradeOutgoing) return
        val sent = sendControlType(CTRL_VIDEO_UPGRADE_REQUEST)
        if (sent) {
            _uiState.value = current.copy(pendingVideoUpgradeOutgoing = true)
        }
    }

    fun acceptVideoUpgrade() {
        val current = _uiState.value
        if (current.phase != CallPhase.ACTIVE || !current.pendingVideoUpgradeIncoming) return
        scope.launch {
            val quality = currentVideoQuality()
            val ok = webRtcAudioClient.enableLocalVideoForUpgrade(quality)
            if (ok) {
                callAudioManager.setSpeakerphone(true)
                _uiState.value = _uiState.value.copy(
                    isVideoCall = true,
                    isLocalVideoEnabled = true,
                    isRemoteVideoEnabled = true,
                    isSpeakerOn = true,
                    pendingVideoUpgradeIncoming = false,
                )
                CallForegroundService.startOrUpdate(context, CallForegroundService.MODE_ACTIVE)
                sendControlType(CTRL_VIDEO_UPGRADE_ACCEPT)
                sendCameraState(true)
            } else {
                _uiState.value = _uiState.value.copy(pendingVideoUpgradeIncoming = false)
                sendControlType(CTRL_VIDEO_UPGRADE_DECLINE)
            }
        }
    }

    fun declineVideoUpgrade() {
        val current = _uiState.value
        if (!current.pendingVideoUpgradeIncoming) return
        _uiState.value = current.copy(pendingVideoUpgradeIncoming = false)
        sendControlType(CTRL_VIDEO_UPGRADE_DECLINE)
    }

    fun onCameraPermissionDeniedForUpgrade() {
        val current = _uiState.value
        if (current.pendingVideoUpgradeIncoming) {
            _uiState.value = current.copy(pendingVideoUpgradeIncoming = false)
            sendControlType(CTRL_VIDEO_UPGRADE_DECLINE)
        }
    }

    private fun handleControlMessage(rawJson: String) {
        val obj = runCatching { JSONObject(rawJson) }.getOrNull() ?: return
        val type = obj.optString("type")
        val current = _uiState.value
        if (!current.isOngoing) return

        when (type) {
            CTRL_VIDEO_UPGRADE_REQUEST -> {
                if (!current.isVideoCall) {
                    _uiState.value = current.copy(pendingVideoUpgradeIncoming = true)
                }
            }
            CTRL_VIDEO_UPGRADE_DECLINE -> {
                _uiState.value = current.copy(pendingVideoUpgradeOutgoing = false)
            }
            CTRL_VIDEO_UPGRADE_ACCEPT -> {
                scope.launch {
                    val quality = currentVideoQuality()
                    val bitrateBps = currentAudioBitrateBps()
                    val ok = webRtcAudioClient.enableLocalVideoForUpgrade(quality)
                    if (!ok) {
                        _uiState.value = _uiState.value.copy(pendingVideoUpgradeOutgoing = false)
                        return@launch
                    }
                    callAudioManager.setSpeakerphone(true)
                    _uiState.value = _uiState.value.copy(
                        isVideoCall = true,
                        isLocalVideoEnabled = true,
                        isRemoteVideoEnabled = true,
                        isSpeakerOn = true,
                        pendingVideoUpgradeOutgoing = false,
                    )
                    CallForegroundService.startOrUpdate(context, CallForegroundService.MODE_ACTIVE)
                    runCatching {
                        val sdp = webRtcAudioClient.createRenegotiationOffer(bitrateBps)
                        val payload = JSONObject()
                            .put("type", CTRL_RENEG_OFFER)
                            .put("sdp", sdp)
                            .toString()
                        webRtcAudioClient.sendControlJson(payload)
                        sendCameraState(true)
                    }
                }
            }
            CTRL_RENEG_OFFER -> {
                val remoteSdp = obj.optString("sdp")
                if (remoteSdp.isBlank()) return
                scope.launch {
                    val bitrateBps = currentAudioBitrateBps()
                    runCatching {
                        val answerSdp = webRtcAudioClient.handleRenegotiationOfferAndCreateAnswer(
                            remoteOfferSdp = remoteSdp,
                            opusBitrateBps = bitrateBps,
                        )
                        val payload = JSONObject()
                            .put("type", CTRL_RENEG_ANSWER)
                            .put("sdp", answerSdp)
                            .toString()
                        webRtcAudioClient.sendControlJson(payload)
                    }
                }
            }
            CTRL_RENEG_ANSWER -> {
                val remoteSdp = obj.optString("sdp")
                if (remoteSdp.isBlank()) return
                scope.launch {
                    runCatching {
                        webRtcAudioClient.applyRenegotiationAnswer(remoteSdp)
                    }
                }
            }
            CTRL_CAMERA_STATE -> {
                val enabled = obj.optBoolean("enabled", true)
                _uiState.value = _uiState.value.copy(
                    isVideoCall = _uiState.value.isVideoCall || enabled,
                    isRemoteVideoEnabled = enabled,
                )
            }
        }
    }

    private fun sendControlType(type: String): Boolean =
        webRtcAudioClient.sendControlJson(JSONObject().put("type", type).toString())

    private fun sendCameraState(enabled: Boolean) {
        val payload = JSONObject()
            .put("type", CTRL_CAMERA_STATE)
            .put("enabled", enabled)
            .toString()
        webRtcAudioClient.sendControlJson(payload)
    }

    fun onPermissionDenied() {
        scope.launch {
            val state = _uiState.value
            if (state.isIncoming && state.callId != null) {
                identityStore.currentIdentity()?.code?.let { myCode ->
                    wsSession.send(
                        WsClientFrame.CallReject(
                            callId = state.callId,
                            reason = "permission_denied",
                            from = myCode,
                        ),
                    )
                }
            }
            finishCall(
                reason = CallEndReason.PERMISSION_DENIED,
                outcome = CallLogEntity.OUTCOME_CANCELLED,
                sendHangup = false,
                promptVoice = !state.isIncoming,
            )
        }
    }

    fun dismissEndedState() {
        if (_uiState.value.phase == CallPhase.ENDED) {
            _uiState.value = CallUiState()
        }
    }

    private fun markCallActive() {
        val current = _uiState.value
        if (current.phase == CallPhase.ACTIVE) return
        ringTimeoutJob?.cancel()
        callConnectedAtMs = System.currentTimeMillis()
        _uiState.value = current.copy(phase = CallPhase.ACTIVE, durationSeconds = 0L)
        callTimerJob?.cancel()
        callTimerJob = scope.launch {
            while (isActive && _uiState.value.phase == CallPhase.ACTIVE) {
                delay(1_000L)
                val elapsed = ((System.currentTimeMillis() - callConnectedAtMs) / 1_000L).coerceAtLeast(0L)
                _uiState.value = _uiState.value.copy(durationSeconds = elapsed)
            }
        }
    }

    private fun startRingTimeout(isIncoming: Boolean, expectedCallId: String, myCode: String) {
        ringTimeoutJob?.cancel()
        ringTimeoutJob = scope.launch {
            delay(RING_TIMEOUT_MS)
            val state = _uiState.value
            if (state.callId != expectedCallId) return@launch
            if (!isIncoming && (state.phase == CallPhase.OUTGOING_PREPARING || state.phase == CallPhase.OUTGOING_RINGING)) {
                wsSession.send(
                    WsClientFrame.CallCancel(
                        callId = expectedCallId,
                        reason = "timeout",
                        from = myCode,
                    ),
                )
                finishCall(
                    reason = CallEndReason.MISSED_NO_ANSWER,
                    outcome = CallLogEntity.OUTCOME_MISSED_NO_ANSWER,
                    sendHangup = false,
                    promptVoice = true,
                )
            } else if (isIncoming && state.phase == CallPhase.INCOMING_RINGING) {
                finishCall(
                    reason = CallEndReason.MISSED_NO_ANSWER,
                    outcome = CallLogEntity.OUTCOME_MISSED_NO_ANSWER,
                    sendHangup = false,
                    promptVoice = false,
                )
            }
        }
    }

    private suspend fun finishCall(
        reason: CallEndReason,
        outcome: String,
        sendHangup: Boolean,
        promptVoice: Boolean,
        errorDetail: String? = null,
    ) {
        val state = _uiState.value
        val callId = state.callId
        val duration = if (callConnectedAtMs > 0L) {
            ((System.currentTimeMillis() - callConnectedAtMs) / 1_000L).coerceAtLeast(state.durationSeconds)
        } else {
            state.durationSeconds
        }

        if (sendHangup && callId != null) {
            identityStore.currentIdentity()?.code?.let { myCode ->
                wsSession.send(
                    WsClientFrame.CallEnd(
                        callId = callId,
                        reason = "error",
                        from = myCode,
                    ),
                )
            }
        }

        ringTimeoutJob?.cancel()
        ringTimeoutJob = null
        callTimerJob?.cancel()
        callTimerJob = null
        callConnectedAtMs = 0L
        pendingIncomingOfferSdp = null

        webRtcAudioClient.disposeSession()
        callAudioManager.releaseCallAudio()
        notificationHelper.dismissIncomingCallNotification()
        notificationHelper.dismissActiveCallNotification()
        CallForegroundService.stop(context)

        if (callId != null) {
            val finalOutcome = if (duration > 0L) CallLogEntity.OUTCOME_ANSWERED else outcome
            runCatching {
                callHistoryRepository.updateOutcome(callId, finalOutcome, duration)
            }
        }

        _uiState.value = state.copy(
            phase = CallPhase.ENDED,
            endReason = reason,
            durationSeconds = duration,
            isMuted = false,
            isSpeakerOn = false,
            isLocalVideoEnabled = false,
            isRemoteVideoEnabled = false,
            pendingVideoUpgradeIncoming = false,
            pendingVideoUpgradeOutgoing = false,
            shouldPromptVoiceMessage = promptVoice,
            errorDetail = errorDetail,
        )
    }

    private suspend fun fetchTurnCredentialsOrNull(): TurnCredentialsResponse? =
        when (val res = callHistoryRepository.fetchFreshTurnCredentials()) {
            is ApiResult.Success -> res.data
            else -> null
        }

    private suspend fun currentAudioBitrateBps(): Int =
        runCatching { appPreferences.settingsFlow.first().audioQuality.opusBitrateBps }
            .getOrDefault(24_000)

    private suspend fun currentVideoQuality(): VideoQualityPreset =
        runCatching { appPreferences.settingsFlow.first().videoQuality }
            .getOrDefault(VideoQualityPreset.MEDIUM)

    private suspend fun currentLanguage(): AppLanguage =
        runCatching { appPreferences.settingsFlow.first().language }
            .getOrDefault(AppLanguage.EN)

    private fun launchCallActivity() {
        runCatching {
            val intent = Intent(context, CallActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            context.startActivity(intent)
        }
    }

    companion object {
        private const val RING_TIMEOUT_MS = 45_000L
        private const val CTRL_VIDEO_UPGRADE_REQUEST = "video_upgrade_request"
        private const val CTRL_VIDEO_UPGRADE_ACCEPT = "video_upgrade_accept"
        private const val CTRL_VIDEO_UPGRADE_DECLINE = "video_upgrade_decline"
        private const val CTRL_RENEG_OFFER = "reneg_offer"
        private const val CTRL_RENEG_ANSWER = "reneg_answer"
        private const val CTRL_CAMERA_STATE = "camera_state"
    }
}
