// app/src/main/java/com/example/core/call/WebRtcAudioClient.kt
package com.example.core.call

import android.content.Context
import com.example.core.model.IceCandidatePayload
import com.example.core.model.TurnCredentialsResponse
import dagger.hilt.android.qualifiers.ApplicationContext
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Audio-only WebRTC engine powered by stream-webrtc-android using Opus with
 * hardware Acoustic Echo Cancellation (AEC), Noise Suppression (NS), and AGC.
 */
@Singleton
class WebRtcAudioClient @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    interface Listener {
        fun onLocalIceCandidate(candidate: IceCandidatePayload)
        fun onConnectionStateChanged(state: PeerConnection.PeerConnectionState)
    }

    private val initialized = AtomicBoolean(false)
    private var factory: PeerConnectionFactory? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null

    @Volatile
    private var remoteDescriptionSet = false
    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    private val lock = Any()

    private fun ensureFactory(): PeerConnectionFactory {
        factory?.let { return it }
        synchronized(this) {
            factory?.let { return it }
            if (initialized.compareAndSet(false, true)) {
                PeerConnectionFactory.initialize(
                    PeerConnectionFactory.InitializationOptions.builder(context)
                        .setEnableInternalTracer(false)
                        .createInitializationOptions(),
                )
            }
            val adm = JavaAudioDeviceModule.builder(context)
                .setUseHardwareAcousticEchoCanceler(true)
                .setUseHardwareNoiseSuppressor(true)
                .createAudioDeviceModule()
            audioDeviceModule = adm

            val created = PeerConnectionFactory.builder()
                .setAudioDeviceModule(adm)
                .createPeerConnectionFactory()
            factory = created
            return created
        }
    }

    fun startSession(
        turnCredentials: TurnCredentialsResponse?,
        listener: Listener,
    ): Boolean {
        disposeSession()
        val pcFactory = ensureFactory()
        val iceServers = buildIceServers(turnCredentials)
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            iceTransportsType = PeerConnection.IceTransportsType.ALL
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        val pc = pcFactory.createPeerConnection(
            rtcConfig,
            object : PeerConnection.Observer {
                override fun onSignalingChange(newState: PeerConnection.SignalingState?) = Unit
                override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) = Unit
                override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
                override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) = Unit

                override fun onIceCandidate(candidate: IceCandidate?) {
                    candidate ?: return
                    listener.onLocalIceCandidate(
                        IceCandidatePayload(
                            candidate = candidate.sdp,
                            sdpMid = candidate.sdpMid,
                            sdpMLineIndex = candidate.sdpMLineIndex,
                        ),
                    )
                }

                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
                override fun onAddStream(stream: MediaStream?) = Unit
                override fun onRemoveStream(stream: MediaStream?) = Unit
                override fun onDataChannel(channel: DataChannel?) = Unit
                override fun onRenegotiationNeeded() = Unit
                override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) = Unit

                override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                    newState ?: return
                    listener.onConnectionStateChanged(newState)
                }
            },
        ) ?: return false

        val audioConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
        }
        val source = pcFactory.createAudioSource(audioConstraints)
        val track = pcFactory.createAudioTrack(LOCAL_AUDIO_TRACK_ID, source).apply {
            setEnabled(true)
        }
        pc.addTrack(track, listOf(LOCAL_MEDIA_STREAM_ID))

        synchronized(lock) {
            peerConnection = pc
            audioSource = source
            localAudioTrack = track
            remoteDescriptionSet = false
            pendingRemoteCandidates.clear()
        }
        return true
    }

    suspend fun createOffer(opusBitrateBps: Int): String {
        val pc = synchronized(lock) { peerConnection }
            ?: throw IllegalStateException("PeerConnection not initialized")
        val constraints = audioOnlySdpConstraints()
        val rawOffer = pc.awaitCreateOffer(constraints)
        val tunedOffer = SessionDescription(
            rawOffer.type,
            tuneOpusBitrate(rawOffer.description, opusBitrateBps),
        )
        pc.awaitSetLocalDescription(tunedOffer)
        return tunedOffer.description
    }

    suspend fun setRemoteOfferAndCreateAnswer(remoteOfferSdp: String, opusBitrateBps: Int): String {
        val pc = synchronized(lock) { peerConnection }
            ?: throw IllegalStateException("PeerConnection not initialized")
        val remoteOffer = SessionDescription(SessionDescription.Type.OFFER, remoteOfferSdp)
        pc.awaitSetRemoteDescription(remoteOffer)
        flushPendingIceCandidates(pc)

        val constraints = audioOnlySdpConstraints()
        val rawAnswer = pc.awaitCreateAnswer(constraints)
        val tunedAnswer = SessionDescription(
            rawAnswer.type,
            tuneOpusBitrate(rawAnswer.description, opusBitrateBps),
        )
        pc.awaitSetLocalDescription(tunedAnswer)
        return tunedAnswer.description
    }

    suspend fun applyRemoteAnswer(remoteAnswerSdp: String) {
        val pc = synchronized(lock) { peerConnection }
            ?: throw IllegalStateException("PeerConnection not initialized")
        val remoteAnswer = SessionDescription(SessionDescription.Type.ANSWER, remoteAnswerSdp)
        pc.awaitSetRemoteDescription(remoteAnswer)
        flushPendingIceCandidates(pc)
    }

    fun addRemoteIceCandidate(payload: IceCandidatePayload) {
        if (payload.candidate.isBlank()) return
        val candidate = IceCandidate(payload.sdpMid, payload.sdpMLineIndex, payload.candidate)
        val pc = synchronized(lock) {
            if (!remoteDescriptionSet || peerConnection == null) {
                pendingRemoteCandidates.add(candidate)
                return
            }
            peerConnection
        } ?: return
        runCatching { pc.addIceCandidate(candidate) }
    }

    fun setLocalAudioMuted(muted: Boolean) {
        synchronized(lock) {
            localAudioTrack?.setEnabled(!muted)
        }
    }

    fun disposeSession() {
        val pc: PeerConnection?
        val track: AudioTrack?
        val source: AudioSource?
        synchronized(lock) {
            pc = peerConnection
            track = localAudioTrack
            source = audioSource
            peerConnection = null
            localAudioTrack = null
            audioSource = null
            remoteDescriptionSet = false
            pendingRemoteCandidates.clear()
        }
        runCatching { track?.setEnabled(false) }
        runCatching { pc?.close() }
        runCatching { pc?.dispose() }
        runCatching { track?.dispose() }
        runCatching { source?.dispose() }
    }

    private fun flushPendingIceCandidates(pc: PeerConnection) {
        val queued = synchronized(lock) {
            remoteDescriptionSet = true
            val copy = pendingRemoteCandidates.toList()
            pendingRemoteCandidates.clear()
            copy
        }
        queued.forEach { candidate ->
            runCatching { pc.addIceCandidate(candidate) }
        }
    }

    private fun buildIceServers(turnCredentials: TurnCredentialsResponse?): List<PeerConnection.IceServer> {
        val servers = mutableListOf<PeerConnection.IceServer>()
        if (turnCredentials != null && turnCredentials.urls.isNotEmpty()) {
            turnCredentials.urls.forEach { url ->
                val cleanUrl = url.trim()
                if (cleanUrl.startsWith("stun:", ignoreCase = true)) {
                    servers.add(PeerConnection.IceServer.builder(cleanUrl).createIceServer())
                } else if (cleanUrl.isNotEmpty()) {
                    servers.add(
                        PeerConnection.IceServer.builder(cleanUrl)
                            .setUsername(turnCredentials.username)
                            .setPassword(turnCredentials.password)
                            .createIceServer(),
                    )
                }
            }
        }
        if (servers.isEmpty()) {
            servers.add(
                PeerConnection.IceServer.builder(FALLBACK_STUN_URL).createIceServer(),
            )
        }
        return servers
    }

    private fun audioOnlySdpConstraints(): MediaConstraints =
        MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
        }

    /**
     * Adjusts Opus maxaveragebitrate without inventing any non-standard signaling frames.
     */
    private fun tuneOpusBitrate(sdp: String, targetBps: Int): String {
        val lines = sdp.split("\r\n").toMutableList()
        val opusPt = lines.firstNotNullOfOrNull { line ->
            val match = Regex("^a=rtpmap:(\\d+) opus/48000", RegexOption.IGNORE_CASE).find(line)
            match?.groupValues?.getOrNull(1)
        } ?: return sdp

        val fmtpPrefix = "a=fmtp:$opusPt "
        val fmtpIndex = lines.indexOfFirst { it.startsWith(fmtpPrefix) }
        if (fmtpIndex >= 0) {
            val existing = lines[fmtpIndex]
            val updated = if (existing.contains("maxaveragebitrate=")) {
                existing.replace(Regex("maxaveragebitrate=\\d+"), "maxaveragebitrate=$targetBps")
            } else {
                "$existing;maxaveragebitrate=$targetBps"
            }
            lines[fmtpIndex] = if (updated.contains("useinbandfec=")) updated else "$updated;useinbandfec=1"
        }
        return lines.joinToString("\r\n")
    }

    private suspend fun PeerConnection.awaitCreateOffer(constraints: MediaConstraints): SessionDescription =
        suspendCancellableCoroutine { cont ->
            createOffer(
                object : SimpleSdpObserver() {
                    override fun onCreateSuccess(desc: SessionDescription?) {
                        if (desc != null) cont.resume(desc)
                        else cont.resumeWithException(IllegalStateException("Empty SDP offer"))
                    }

                    override fun onCreateFailure(error: String?) {
                        cont.resumeWithException(IllegalStateException(error ?: "createOffer failed"))
                    }
                },
                constraints,
            )
        }

    private suspend fun PeerConnection.awaitCreateAnswer(constraints: MediaConstraints): SessionDescription =
        suspendCancellableCoroutine { cont ->
            createAnswer(
                object : SimpleSdpObserver() {
                    override fun onCreateSuccess(desc: SessionDescription?) {
                        if (desc != null) cont.resume(desc)
                        else cont.resumeWithException(IllegalStateException("Empty SDP answer"))
                    }

                    override fun onCreateFailure(error: String?) {
                        cont.resumeWithException(IllegalStateException(error ?: "createAnswer failed"))
                    }
                },
                constraints,
            )
        }

    private suspend fun PeerConnection.awaitSetLocalDescription(desc: SessionDescription) =
        suspendCancellableCoroutine { cont ->
            setLocalDescription(
                object : SimpleSdpObserver() {
                    override fun onSetSuccess() = cont.resume(Unit)
                    override fun onSetFailure(error: String?) {
                        cont.resumeWithException(IllegalStateException(error ?: "setLocalDescription failed"))
                    }
                },
                desc,
            )
        }

    private suspend fun PeerConnection.awaitSetRemoteDescription(desc: SessionDescription) =
        suspendCancellableCoroutine { cont ->
            setRemoteDescription(
                object : SimpleSdpObserver() {
                    override fun onSetSuccess() = cont.resume(Unit)
                    override fun onSetFailure(error: String?) {
                        cont.resumeWithException(IllegalStateException(error ?: "setRemoteDescription failed"))
                    }
                },
                desc,
            )
        }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) = Unit
        override fun onSetFailure(error: String?) = Unit
    }

    companion object {
        private const val LOCAL_AUDIO_TRACK_ID = "xcall_audio_track"
        private const val LOCAL_MEDIA_STREAM_ID = "xcall_audio_stream"
        private const val FALLBACK_STUN_URL = "stun:stun.l.google.com:19302"
    }
}
