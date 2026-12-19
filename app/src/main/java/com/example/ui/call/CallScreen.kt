// app/src/main/java/com/example/ui/call/CallScreen.kt
package com.example.ui.call

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Voicemail
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.call.CallEndReason
import com.example.core.call.CallPhase
import com.example.core.call.CallUiState
import com.example.core.util.FormatUtils
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.CallDanger
import com.example.ui.theme.StatusOnline

@Composable
fun CallScreen(
    state: CallUiState,
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    onHangup: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onSendVoiceMessage: () -> Unit,
    onClose: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val accent = MaterialTheme.colorScheme.primary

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
        CallPhase.INCOMING_RINGING -> strings.incomingCall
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

    val displayName = state.peerDisplayName.ifBlank { state.peerCode.ifBlank { strings.appName } }
    val showCodeSubtitle = state.peerCode.isNotBlank() && displayName != state.peerCode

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
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 28.dp)
            .testTag("call_screen"),
    ) {
        // Minimal top privacy badge
        Surface(
            color = Color.White.copy(alpha = 0.08f),
            shape = RoundedCornerShape(50),
            modifier = Modifier.align(Alignment.TopCenter),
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
                    text = strings.encryptedCallBadge,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.85f),
                )
            }
        }

        // Center identity + pulsing rings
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
                        text = displayName.take(2).uppercase(),
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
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
                        text = state.peerCode,
                        style = MaterialTheme.typography.bodyMedium,
                        letterSpacing = 3.sp,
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

        // Bottom controls
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp),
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
                            icon = Icons.Rounded.Call,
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
                        verticalArrangement = Arrangement.spacedBy(28.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(32.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CallRoundAction(
                                icon = if (state.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                label = if (state.isMuted) strings.unmute else strings.mute,
                                containerColor = if (state.isMuted) Color.White else Color.White.copy(alpha = 0.14f),
                                contentColor = if (state.isMuted) Color(0xFF0A0F14) else Color.White,
                                buttonSize = 60.dp,
                                onClick = onToggleMute,
                                tag = "call_mute_button",
                            )
                            CallRoundAction(
                                icon = Icons.Rounded.VolumeUp,
                                label = if (state.isSpeakerOn) strings.speaker else strings.earpiece,
                                containerColor = if (state.isSpeakerOn) Color.White else Color.White.copy(alpha = 0.14f),
                                contentColor = if (state.isSpeakerOn) Color(0xFF0A0F14) else Color.White,
                                buttonSize = 60.dp,
                                onClick = onToggleSpeaker,
                                tag = "call_speaker_button",
                            )
                        }

                        CallRoundAction(
                            icon = Icons.Rounded.CallEnd,
                            label = strings.hangUp,
                            containerColor = CallDanger,
                            contentColor = Color.White,
                            buttonSize = 72.dp,
                            onClick = onHangup,
                            tag = "call_hangup_button",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CallRoundAction(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    buttonSize: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    tag: String,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            onClick = onClick,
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
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.8f),
        )
    }
}
