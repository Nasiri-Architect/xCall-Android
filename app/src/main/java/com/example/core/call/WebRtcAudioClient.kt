// app/src/main/java/com/example/core/call/WebRtcAudioClient.kt
package com.example.core.call

import android.content.Context
import com.example.core.data.prefs.VideoQualityPreset
import com.example.core.model.IceCandidatePayload
import com.example.core.model.TurnCredentialsResponse
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraEnumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpSender
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Audio & Video WebRTC engine powered by stream-webrtc-android using Opus for audio,
 * hardware-accelerated video codecs with 480p/720p/1080p quality presets, and a reliable
 * DTLS-encrypted DataChannel ("xmessenger_ctrl") for mid-call voice-to-video upgrade
 * and remote camera state signaling without requiring RelayServer changes.
 */
@Singleton
class WebRtcAudioClient @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    interface Listener {
        fun onLocalIceCandidate(candidate: IceCandidatePayload)
        fun onConnectionStateChanged(state: PeerConnection.PeerConnectionState)
        fun onControlMessage(json: String)
        fun onRemoteVideoTrackChanged(available: Boolean)
    }

    private val initialized = AtomicBoolean(false)
    private var eglBaseInstance: EglBase? = null
    private var factory: PeerConnectionFactory? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null

    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null

    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var localVideoSender: RtpSender? = null
    private var activeVideoQuality: VideoQualityPreset = VideoQualityPreset.MEDIUM
    private var isFrontCameraActive: Boolean = true
    private var isCapturerRunning: Boolean = false

    private var controlChannel: DataChannel? = null

    private val _localVideoTrackFlow = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrackFlow: StateFlow<VideoTrack?> = _localVideoTrackFlow.asStateFlow()

    private val _remoteVideoTrackFlow = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrackFlow: StateFlow<VideoTrack?> = _remoteVideoTrackFlow.asStateFlow()

    @Volatile
    private var remoteDescriptionSet = false
    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    private val lock = Any()

    fun getEglBaseContext(): EglBase.Context {
        eglBaseInstance?.let { return it.eglBaseContext }
        synchronized(this) {
            val created = eglBaseInstance ?: EglBase.create().also { eglBaseInstance = it }
            return created.eglBaseContext
        }
    }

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
            val eglContext = getEglBaseContext()
            val adm = JavaAudioDeviceModule.builder(context)
                .setUseHardwareAcousticEchoCanceler(true)
                .setUseHardwareNoiseSuppressor(true)
                .createAudioDeviceModule()
            audioDeviceModule = adm

            val encoderFactory = DefaultVideoEncoderFactory(eglContext, true, true)
            val decoderFactory = DefaultVideoDecoderFactory(eglContext)

            val created = PeerConnectionFactory.builder()
                .setAudioDeviceModule(adm)
                .setVideoEncoderFactory(encoderFactory)
                .setVideoDecoderFactory(decoderFactory)
                .createPeerConnectionFactory()
            factory = created
            return created
        }
    }

    fun startSession(
        turnCredentials: TurnCredentialsResponse?,
        isCaller: Boolean,
        isVideo: Boolean,
        videoQuality: VideoQualityPreset,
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

                override fun onDataChannel(channel: DataChannel?) {
                    channel ?: return
                    attachControlChannel(channel, listener)
                }

                override fun onRenegotiationNeeded() = Unit

                override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                    val track = receiver?.track()
                    if (track is VideoTrack) {
                        track.setEnabled(true)
                        _remoteVideoTrackFlow.value = track
                        listener.onRemoteVideoTrackChanged(true)
                    }
                }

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

        if (isCaller) {
            val init = DataChannel.Init().apply {
                ordered = true
            }
            val dc = runCatching { pc.createDataChannel(CONTROL_CHANNEL_LABEL, init) }.getOrNull()
            if (dc != null) {
                attachControlChannel(dc, listener)
            }
        }

        synchronized(lock) {
            peerConnection = pc
            audioSource = source
            localAudioTrack = track
            activeVideoQuality = videoQuality
            remoteDescriptionSet = false
            pendingRemoteCandidates.clear()
        }

        if (isVideo) {
            enableLocalVideoInternal(videoQuality)
        }
        return true
    }

    private fun attachControlChannel(channel: DataChannel, listener: Listener) {
        synchronized(lock) {
            controlChannel = channel
        }
        channel.registerObserver(
            object : DataChannel.Observer {
                override fun onBufferedAmountChange(previousAmount: Long) = Unit
                override fun onStateChange() = Unit
                override fun onMessage(buffer: DataChannel.Buffer?) {
                    val data = buffer?.data ?: return
                    val bytes = ByteArray(data.remaining())
                    data.get(bytes)
                    val text = runCatching { String(bytes, Charsets.UTF_8) }.getOrNull() ?: return
                    listener.onControlMessage(text)
                }
            },
        )
    }

    fun sendControlJson(json: String): Boolean {
        val dc = synchronized(lock) { controlChannel } ?: return false
        if (dc.state() != DataChannel.State.OPEN) return false
        return runCatching {
            val bytes = json.toByteArray(Charsets.UTF_8)
            val buffer = DataChannel.Buffer(ByteBuffer.wrap(bytes), false)
            dc.send(buffer)
        }.getOrDefault(false)
    }

    fun enableLocalVideoForUpgrade(videoQuality: VideoQualityPreset): Boolean =
        enableLocalVideoInternal(videoQuality)

    private fun enableLocalVideoInternal(videoQuality: VideoQualityPreset): Boolean {
        val pc: PeerConnection
        val pcFactory: PeerConnectionFactory
        synchronized(lock) {
            if (localVideoTrack != null) {
                localVideoTrack?.setEnabled(true)
                startCapturerIfNeeded(videoQuality)
                applyVideoBitrateLocked(videoQuality)
                return true
            }
            pc = peerConnection ?: return false
            pcFactory = factory ?: return false
            activeVideoQuality = videoQuality
        }

        val created = createCameraCapturer() ?: return false
        val capturer = created.first
        val isFront = created.second
        val texHelper = runCatching {
            SurfaceTextureHelper.create("xMessengerCapture", getEglBaseContext())
        }.getOrNull() ?: run {
            runCatching { capturer.dispose() }
            return false
        }

        val vSource = pcFactory.createVideoSource(capturer.isScreencast)
        capturer.initialize(texHelper, context, vSource.capturerObserver)
        val started = runCatching {
            capturer.startCapture(videoQuality.width, videoQuality.height, videoQuality.fps)
            true
        }.getOrDefault(false)

        if (!started) {
            runCatching { capturer.dispose() }
            runCatching { texHelper.dispose() }
            runCatching { vSource.dispose() }
            return false
        }

        val vTrack = pcFactory.createVideoTrack(LOCAL_VIDEO_TRACK_ID, vSource).apply {
            setEnabled(true)
        }
        val sender = runCatching {
            pc.addTrack(vTrack, listOf(LOCAL_MEDIA_STREAM_ID))
        }.getOrNull()

        synchronized(lock) {
            videoCapturer = capturer
            surfaceTextureHelper = texHelper
            videoSource = vSource
            localVideoTrack = vTrack
            localVideoSender = sender
            isFrontCameraActive = isFront
            isCapturerRunning = true
            applyVideoBitrateLocked(videoQuality)
        }
        _localVideoTrackFlow.value = vTrack
        return true
    }

    private fun startCapturerIfNeeded(videoQuality: VideoQualityPreset) {
        val capturer = videoCapturer ?: return
        if (!isCapturerRunning) {
            runCatching {
                capturer.startCapture(videoQuality.width, videoQuality.height, videoQuality.fps)
                isCapturerRunning = true
            }
        }
    }

    fun setLocalVideoEnabled(enabled: Boolean) {
        val track: VideoTrack?
        val capturer: CameraVideoCapturer?
        val quality: VideoQualityPreset
        synchronized(lock) {
            track = localVideoTrack
            capturer = videoCapturer
            quality = activeVideoQuality
        }
        track?.setEnabled(enabled)
        if (capturer != null) {
            if (enabled && !isCapturerRunning) {
                runCatching {
                    capturer.startCapture(quality.width, quality.height, quality.fps)
                    synchronized(lock) { isCapturerRunning = true }
                }
            } else if (!enabled && isCapturerRunning) {
                runCatching {
                    capturer.stopCapture()
                    synchronized(lock) { isCapturerRunning = false }
                }
            }
        }
    }

    fun switchCamera(onSwitched: (isFront: Boolean) -> Unit) {
        val capturer = synchronized(lock) { videoCapturer } ?: return
        runCatching {
            capturer.switchCamera(
                object : CameraVideoCapturer.CameraSwitchHandler {
                    override fun onCameraSwitchDone(isFrontCamera: Boolean) {
                        synchronized(lock) {
                            isFrontCameraActive = isFrontCamera
                        }
                        onSwitched(isFrontCamera)
                    }

                    override fun onCameraSwitchError(errorDescription: String?) = Unit
                },
            )
        }
    }

    private fun createCameraCapturer(): Pair<CameraVideoCapturer, Boolean>? {
        val enumerator: CameraEnumerator = if (Camera2Enumerator.isSupported(context)) {
            Camera2Enumerator(context)
        } else {
            Camera1Enumerator(true)
        }
        val deviceNames = enumerator.deviceNames
        // Prefer front camera for video calling
        for (name in deviceNames) {
            if (enumerator.isFrontFacing(name)) {
                val capturer = enumerator.createCapturer(name, null)
                if (capturer != null) return capturer to true
            }
        }
        for (name in deviceNames) {
            if (!enumerator.isFrontFacing(name)) {
                val capturer = enumerator.createCapturer(name, null)
                if (capturer != null) return capturer to false
            }
        }
        return null
    }

    private fun applyVideoBitrateLocked(preset: VideoQualityPreset) {
        val sender = localVideoSender ?: peerConnection?.senders?.firstOrNull {
            it.track()?.kind() == "video"
        } ?: return
        runCatching {
            val params = sender.parameters
            params.degradationPreference = org.webrtc.RtpParameters.DegradationPreference.MAINTAIN_RESOLUTION
            if (params.encodings.isNotEmpty()) {
                val minBitrate = (preset.maxBitrateBps * 0.25).toInt().coerceAtLeast(250_000)
                params.encodings.forEach { enc ->
                    enc.minBitrateBps = minBitrate
                    enc.maxBitrateBps = preset.maxBitrateBps
                    enc.maxFramerate = preset.fps
                }
                sender.parameters = params
            }
        }
    }

    suspend fun createOffer(opusBitrateBps: Int, offerVideo: Boolean): String {
        val pc = synchronized(lock) { peerConnection }
            ?: throw IllegalStateException("PeerConnection not initialized")
        val constraints = sdpConstraints(offerVideo = offerVideo)
        val rawOffer = pc.awaitCreateOffer(constraints)
        val tunedOffer = SessionDescription(
            rawOffer.type,
            tuneOpusBitrate(rawOffer.description, opusBitrateBps),
        )
        pc.awaitSetLocalDescription(tunedOffer)
        return tunedOffer.description
    }

    suspend fun setRemoteOfferAndCreateAnswer(
        remoteOfferSdp: String,
        opusBitrateBps: Int,
        acceptVideo: Boolean,
    ): String {
        val pc = synchronized(lock) { peerConnection }
            ?: throw IllegalStateException("PeerConnection not initialized")
        val remoteOffer = SessionDescription(SessionDescription.Type.OFFER, remoteOfferSdp)
        pc.awaitSetRemoteDescription(remoteOffer)
        flushPendingIceCandidates(pc)

        val constraints = sdpConstraints(offerVideo = acceptVideo)
        val rawAnswer = pc.awaitCreateAnswer(constraints)
        val tunedAnswer = SessionDescription(
            rawAnswer.type,
            tuneOpusBitrate(rawAnswer.description, opusBitrateBps),
        )
        pc.awaitSetLocalDescription(tunedAnswer)
        synchronized(lock) {
            if (acceptVideo) applyVideoBitrateLocked(activeVideoQuality)
        }
        return tunedAnswer.description
    }

    suspend fun applyRemoteAnswer(remoteAnswerSdp: String) {
        val pc = synchronized(lock) { peerConnection }
            ?: throw IllegalStateException("PeerConnection not initialized")
        val remoteAnswer = SessionDescription(SessionDescription.Type.ANSWER, remoteAnswerSdp)
        pc.awaitSetRemoteDescription(remoteAnswer)
        flushPendingIceCandidates(pc)
        synchronized(lock) {
            applyVideoBitrateLocked(activeVideoQuality)
        }
    }

    suspend fun createRenegotiationOffer(opusBitrateBps: Int): String =
        createOffer(opusBitrateBps = opusBitrateBps, offerVideo = true)

    suspend fun handleRenegotiationOfferAndCreateAnswer(
        remoteOfferSdp: String,
        opusBitrateBps: Int,
    ): String = setRemoteOfferAndCreateAnswer(
        remoteOfferSdp = remoteOfferSdp,
        opusBitrateBps = opusBitrateBps,
        acceptVideo = true,
    )

    suspend fun applyRenegotiationAnswer(remoteAnswerSdp: String) =
        applyRemoteAnswer(remoteAnswerSdp)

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
        val aTrack: AudioTrack?
        val aSource: AudioSource?
        val capturer: CameraVideoCapturer?
        val texHelper: SurfaceTextureHelper?
        val vTrack: VideoTrack?
        val vSource: VideoSource?
        val dc: DataChannel?
        synchronized(lock) {
            pc = peerConnection
            aTrack = localAudioTrack
            aSource = audioSource
            capturer = videoCapturer
            texHelper = surfaceTextureHelper
            vTrack = localVideoTrack
            vSource = videoSource
            dc = controlChannel

            peerConnection = null
            localAudioTrack = null
            audioSource = null
            videoCapturer = null
            surfaceTextureHelper = null
            localVideoTrack = null
            localVideoSender = null
            videoSource = null
            controlChannel = null
            isCapturerRunning = false
            isFrontCameraActive = true
            remoteDescriptionSet = false
            pendingRemoteCandidates.clear()
        }

        _localVideoTrackFlow.value = null
        _remoteVideoTrackFlow.value = null

        runCatching { aTrack?.setEnabled(false) }
        runCatching { vTrack?.setEnabled(false) }
        runCatching { capturer?.stopCapture() }
        runCatching { capturer?.dispose() }
        runCatching { dc?.unregisterObserver() }
        runCatching { dc?.close() }
        runCatching { dc?.dispose() }
        runCatching { pc?.close() }
        runCatching { pc?.dispose() }
        runCatching { aTrack?.dispose() }
        runCatching { aSource?.dispose() }
        runCatching { vTrack?.dispose() }
        runCatching { vSource?.dispose() }
        runCatching { texHelper?.dispose() }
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

    private fun sdpConstraints(offerVideo: Boolean): MediaConstraints =
        MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (offerVideo) "true" else "false"))
        }

    private fun tuneOpusBitrate(sdp: String, targetBps: Int): String {
        val lines = sdp.split("\r\n").toMutableList()
        val opusPt = lines.firstNotNullOfOrNull { line ->
            val match = Regex("^a=rtpmap:(\\d+) opus/48000", RegexOption.IGNORE_CASE).find(line)
            match?.groupValues?.getOrNull(1)
        } ?: return sdp

        val fmtpPrefix = "a=fmtp:$opusPt "
        val fmtpIndex = lines.indexOfFirst { it.startsWith(fmtpPrefix) }
        if (fmtpIndex >= 0) {
            var updated = lines[fmtpIndex]
            updated = if (updated.contains("maxaveragebitrate=")) {
                updated.replace(Regex("maxaveragebitrate=\\d+"), "maxaveragebitrate=$targetBps")
            } else {
                "$updated;maxaveragebitrate=$targetBps"
            }
            updated = if (updated.contains("maxplaybackrate=")) {
                updated.replace(Regex("maxplaybackrate=\\d+"), "maxplaybackrate=48000")
            } else {
                "$updated;maxplaybackrate=48000"
            }
            if (!updated.contains("useinbandfec=")) updated = "$updated;useinbandfec=1"
            if (!updated.contains("usedtx=")) updated = "$updated;usedtx=1"
            if (!updated.contains("stereo=")) updated = "$updated;stereo=0"
            lines[fmtpIndex] = updated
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
        private const val LOCAL_VIDEO_TRACK_ID = "xmessenger_video_track"
        private const val LOCAL_MEDIA_STREAM_ID = "xcall_media_stream"
        private const val CONTROL_CHANNEL_LABEL = "xmessenger_ctrl"
        private const val FALLBACK_STUN_URL = "stun:stun.l.google.com:19302"

        fun isVideoSdp(sdp: String): Boolean =
            sdp.startsWith("m=video ") || sdp.contains("\nm=video ") || sdp.contains("\r\nm=video ")
    }
}
