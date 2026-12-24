// app/src/main/java/com/example/ui/call/CallScreen.kt
package com.example.ui.call

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Voicemail
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.core.call.CallEndReason
import com.example.core.call.CallPhase
import com.example.core.call.CallUiState
import com.example.core.model.UserCode
import com.example.core.util.FormatUtils
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.CallDanger
import com.example.ui.theme.StatusOnline
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

@Composable
fun CallScreen(
    state: CallUiState,
    eglBaseContext: EglBase.Context,
    localVideoTrack: VideoTrack?,
    remoteVideoTrack: VideoTrack?,
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    onHangup: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onRequestUpgradeToVideo: () -> Unit,
    onAcceptVideoUpgrade: () -> Unit,
    onDeclineVideoUpgrade: () -> Unit,
    onSendVoiceMessage: () -> Unit,
    onClose: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val accent = MaterialTheme.colorScheme.primary

    val showRemoteVideo = state.isVideoCall &&
        state.isRemoteVideoEnabled &&
        remoteVideoTrack != null &&
        state.phase != CallPhase.INCOMING_RINGING &&
        state.phase != CallPhase.ENDED

    val showLocalPip = state.isVideoCall &&
        state.isLocalVideoEnabled &&
        localVideoTrack != null &&
        state.phase != CallPhase.ENDED

    val isPulsing = state.phase == CallPhase.OUTGOING_PREPARING ||
        state.phase == CallPhase.OUTGOING_RINGING ||
        state.phase == CallPhase.INCOMING_RINGING ||
        state.phase == CallPhase.CONNECTING

    val infinite = rememberInfiniteTransition(label = "call_pulse")
    val pulseScale by infinite.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.42f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse_scale",
    )
    val pulseAlpha by infinite.animateFloat(
        initialValue = 0.40f,
        targetValue = 0.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse_alpha",
    )

    val statusText = when (state.phase) {
        CallPhase.IDLE -> ""
        CallPhase.OUTGOING_PREPARING -> strings.calling
        CallPhase.OUTGOING_RINGING -> strings.ringing
        CallPhase.INCOMING_RINGING -> if (state.isVideoCall) strings.incomingVideoCall else strings.incomingCall
        CallPhase.CONNECTING -> strings.connecting
        CallPhase.ACTIVE -> FormatUtils.formatDurationSeconds(state.durationSeconds, language)
        CallPhase.ENDED -> when (state.endReason) {
            CallEndReason.DECLINED -> strings.callDeclined
            CallEndReason.BUSY -> strings.callBusy
            CallEndReason.MISSED_OFFLINE -> strings.callOffline
            CallEndReason.MISSED_NO_ANSWER -> strings.callNoAnswer
            CallEndReason.CANCELLED -> strings.callCancelled
            CallEndReason.PERMISSION_DENIED -> strings.micPermissionTitle
            CallEndReason.NETWORK_ERROR -> strings.connectionFailedMsg
            else -> strings.callEnded
        }
    }

    val formattedPeerCode = UserCode.format(state.peerCode)
    val displayName = state.peerDisplayName.ifBlank { formattedPeerCode.ifBlank { strings.appName } }
    val showCodeSubtitle = formattedPeerCode.isNotBlank() && displayName != formattedPeerCode

    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF0A0F14),
            Color(0xFF101820),
            Color(0xFF090D11),
        ),
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush)
            .testTag("call_screen"),
    ) {
        // Full-screen remote video layer
        if (showRemoteVideo) {
            WebRtcVideoSurface(
                videoTrack = remoteVideoTrack,
                eglBaseContext = eglBaseContext,
                mirror = false,
                isOverlay = false,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("call_remote_video"),
            )
            // Subtle top & bottom scrims for crisp readability over video
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent),
                        ),
                    ),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                        ),
                    ),
            )
        }

        // Foreground UI layer with proper system bar insets
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp),
        ) {
            // Top bar: Encrypted badge + peer identity overlay when remote video is live
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    color = Color.Black.copy(alpha = if (showRemoteVideo) 0.42f else 0.25f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (state.isVideoCall) strings.encryptedVideoCallBadge else strings.encryptedCallBadge,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.9f),
                        )
                    }
                }

                if (showRemoteVideo) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (state.phase == CallPhase.ACTIVE) StatusOnline else accent,
                            modifier = Modifier.testTag("call_status_text"),
                        )
                    }
                }

                // Mid-call incoming video upgrade prompt
                AnimatedVisibility(
                    visible = state.pendingVideoUpgradeIncoming && state.phase == CallPhase.ACTIVE,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Surface(
                        color = Color(0xE6141B22),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .testTag("video_upgrade_banner"),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Videocam,
                                    contentDescription = null,
                                    tint = accent,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.videoUpgradeRequestTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = strings.videoUpgradeRequestBody(displayName),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.78f),
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(
                                    onClick = onDeclineVideoUpgrade,
                                    modifier = Modifier.testTag("video_upgrade_decline_button"),
                                ) {
                                    Text(strings.decline, color = Color.White.copy(alpha = 0.85f))
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = onAcceptVideoUpgrade,
                                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.testTag("video_upgrade_accept_button"),
                                ) {
                                    Icon(
                                        Icons.Rounded.Videocam,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.turnOnVideo)
                                }
                            }
                        }
                    }
                }
            }

            // Local PiP video preview (top end)
            if (showLocalPip) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.35f)),
                    color = Color.Black,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 56.dp)
                        .size(width = 108.dp, height = 152.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(onClick = onSwitchCamera)
                        .testTag("call_local_pip"),
                ) {
                    WebRtcVideoSurface(
                        videoTrack = localVideoTrack,
                        eglBaseContext = eglBaseContext,
                        mirror = state.isFrontCamera,
                        isOverlay = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // Center identity + pulsing rings (voice call, ringing, ended, or remote camera off)
            if (!showRemoteVideo) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(180.dp),
                    ) {
                        if (isPulsing) {
                            Box(
                                modifier = Modifier
                                    .size(124.dp)
                                    .scale(pulseScale)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = pulseAlpha)),
                            )
                            Box(
                                modifier = Modifier
                                    .size(124.dp)
                                    .scale(1f + (pulseScale - 1f) * 0.5f)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = pulseAlpha * 0.8f)),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(116.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(accent.copy(alpha = 0.35f), Color.White.copy(alpha = 0.12f)),
                                    ),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = FormatUtils.extractInitials(displayName),
                                fontSize = 36.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )

                    if (showCodeSubtitle) {
                        Spacer(modifier = Modifier.height(4.dp))
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = formattedPeerCode,
                                style = MaterialTheme.typography.bodyMedium,
                                letterSpacing = 2.sp,
                                color = Color.White.copy(alpha = 0.6f),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.titleMedium,
                        color = when (state.phase) {
                            CallPhase.ACTIVE -> StatusOnline
                            CallPhase.ENDED -> Color.White.copy(alpha = 0.72f)
                            else -> accent
                        },
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("call_status_text"),
                    )

                    if (state.isVideoCall && state.phase == CallPhase.ACTIVE && !state.isRemoteVideoEnabled) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = Color.White.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(50),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.VideocamOff,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.75f),
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = strings.cameraOffRemote,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.8f),
                                )
                            }
                        }
                    }

                    if (state.pendingVideoUpgradeOutgoing && state.phase == CallPhase.ACTIVE) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            color = accent.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(50),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(
                                    color = accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = strings.videoUpgradeWaiting,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.9f),
                                )
                            }
                        }
                    }

                    if (state.phase == CallPhase.ENDED && state.shouldPromptVoiceMessage) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = strings.leaveVoicePrompt,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.65f),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            // Bottom controls
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                when (state.phase) {
                    CallPhase.INCOMING_RINGING -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CallRoundAction(
                                icon = Icons.Rounded.CallEnd,
                                label = strings.decline,
                                containerColor = CallDanger,
                                contentColor = Color.White,
                                buttonSize = 72.dp,
                                onClick = onDecline,
                                tag = "call_decline_button",
                            )
                            CallRoundAction(
                                icon = if (state.isVideoCall) Icons.Rounded.Videocam else Icons.Rounded.Call,
                                label = strings.answer,
                                containerColor = StatusOnline,
                                contentColor = Color.White,
                                buttonSize = 72.dp,
                                onClick = onAnswer,
                                tag = "call_answer_button",
                            )
                        }
                    }

                    CallPhase.ENDED -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (state.shouldPromptVoiceMessage && state.peerCode.isNotBlank()) {
                                Button(
                                    onClick = onSendVoiceMessage,
                                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                                    shape = RoundedCornerShape(28.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .testTag("call_send_voicemail_button"),
                                ) {
                                    Icon(Icons.Rounded.Voicemail, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(strings.sendVoiceMessage)
                                }
                            }
                            OutlinedButton(
                                onClick = onClose,
                                shape = RoundedCornerShape(28.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("call_close_button"),
                            ) {
                                Text(strings.close, color = Color.White)
                            }
                        }
                    }

                    else -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(22.dp),
                        ) {
                            Surface(
                                color = Color.Black.copy(alpha = if (showRemoteVideo) 0.42f else 0.16f),
                                shape = RoundedCornerShape(32.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CallRoundAction(
                                        icon = if (state.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                        label = if (state.isMuted) strings.unmute else strings.mute,
                                        containerColor = if (state.isMuted) Color.White else Color.White.copy(alpha = 0.16f),
                                        contentColor = if (state.isMuted) Color(0xFF0A0F14) else Color.White,
                                        buttonSize = 54.dp,
                                        onClick = onToggleMute,
                                        tag = "call_mute_button",
                                    )

                                    if (state.isVideoCall) {
                                        CallRoundAction(
                                            icon = if (state.isLocalVideoEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                                            label = if (state.isLocalVideoEnabled) strings.cameraOn else strings.cameraOff,
                                            containerColor = if (!state.isLocalVideoEnabled) Color.White else Color.White.copy(alpha = 0.16f),
                                            contentColor = if (!state.isLocalVideoEnabled) Color(0xFF0A0F14) else Color.White,
                                            buttonSize = 54.dp,
                                            onClick = onToggleCamera,
                                            tag = "call_camera_toggle_button",
                                        )
                                        CallRoundAction(
                                            icon = Icons.Rounded.Cameraswitch,
                                            label = strings.switchCamera,
                                            containerColor = Color.White.copy(alpha = 0.16f),
                                            contentColor = Color.White,
                                            buttonSize = 54.dp,
                                            onClick = onSwitchCamera,
                                            tag = "call_switch_camera_button",
                                        )
                                    } else {
                                        CallRoundAction(
                                            icon = Icons.Rounded.Videocam,
                                            label = strings.switchToVideo,
                                            containerColor = accent.copy(
                                                alpha = if (state.phase == CallPhase.ACTIVE && !state.pendingVideoUpgradeOutgoing) 0.30f else 0.10f,
                                            ),
                                            contentColor = Color.White.copy(
                                                alpha = if (state.phase == CallPhase.ACTIVE && !state.pendingVideoUpgradeOutgoing) 1f else 0.45f,
                                            ),
                                            buttonSize = 54.dp,
                                            enabled = state.phase == CallPhase.ACTIVE && !state.pendingVideoUpgradeOutgoing,
                                            onClick = onRequestUpgradeToVideo,
                                            tag = "call_upgrade_video_button",
                                        )
                                    }

                                    CallRoundAction(
                                        icon = Icons.Rounded.VolumeUp,
                                        label = if (state.isSpeakerOn) strings.speaker else strings.earpiece,
                                        containerColor = if (state.isSpeakerOn) Color.White else Color.White.copy(alpha = 0.16f),
                                        contentColor = if (state.isSpeakerOn) Color(0xFF0A0F14) else Color.White,
                                        buttonSize = 54.dp,
                                        onClick = onToggleSpeaker,
                                        tag = "call_speaker_button",
                                    )
                                }
                            }

                            CallRoundAction(
                                icon = Icons.Rounded.CallEnd,
                                label = strings.hangUp,
                                containerColor = CallDanger,
                                contentColor = Color.White,
                                buttonSize = 68.dp,
                                onClick = onHangup,
                                tag = "call_hangup_button",
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WebRtcVideoSurface(
    videoTrack: VideoTrack?,
    eglBaseContext: EglBase.Context,
    mirror: Boolean,
    isOverlay: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val renderer = remember(eglBaseContext, isOverlay) {
        SurfaceViewRenderer(context).apply {
            init(eglBaseContext, null)
            setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
            setEnableHardwareScaler(true)
            setMirror(mirror)
            if (isOverlay) {
                setZOrderMediaOverlay(true)
            }
        }
    }

    DisposableEffect(renderer, mirror) {
        renderer.setMirror(mirror)
        onDispose { }
    }

    DisposableEffect(renderer, videoTrack) {
        videoTrack?.addSink(renderer)
        onDispose {
            runCatching { videoTrack?.removeSink(renderer) }
        }
    }

    DisposableEffect(renderer) {
        onDispose {
            runCatching { renderer.release() }
        }
    }

    AndroidView(
        factory = { renderer },
        modifier = modifier,
    )
}

@Composable
private fun CallRoundAction(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    buttonSize: Dp,
    enabled: Boolean = true,
    onClick: () -> Unit,
    tag: String,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = CircleShape,
            color = containerColor,
            contentColor = contentColor,
            modifier = Modifier
                .size(buttonSize)
                .testTag(tag),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    modifier = Modifier.size(buttonSize * 0.44f),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = if (enabled) 0.85f else 0.45f),
            maxLines = 1,
        )
    }
}
