// app/src/main/java/com/example/ui/components/VoiceRecordGesture.kt
package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.core.data.prefs.AppLanguage
import com.example.core.util.FormatUtils
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.CallDanger

/**
 * WhatsApp/Telegram-style hold-to-record microphone button with:
 * - Hold to start recording
 * - Release to stop and send immediately (if held >= 400 ms)
 * - Slide physically LEFT toward the Trash icon to cancel (works in both LTR and RTL)
 * - Slide UP to lock hands-free recording
 */
@Composable
fun HoldToRecordMicButton(
    hasMicPermission: Boolean,
    onPermissionMissing: () -> Unit,
    onStartRecording: () -> Unit,
    onStopAndSend: () -> Unit,
    onCancelRecording: () -> Unit,
    onLockRecording: () -> Unit,
    onDragStateChanged: (isDragging: Boolean, cancelArmed: Boolean, lockProgress: Float) -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    iconTint: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    val cancelThresholdPx = remember(density) { with(density) { 105.dp.toPx() } }
    val lockThresholdPx = remember(density) { with(density) { 82.dp.toPx() } }

    val latestHasPerm by rememberUpdatedState(hasMicPermission)
    val latestOnPermMissing by rememberUpdatedState(onPermissionMissing)
    val latestOnStart by rememberUpdatedState(onStartRecording)
    val latestOnSend by rememberUpdatedState(onStopAndSend)
    val latestOnCancel by rememberUpdatedState(onCancelRecording)
    val latestOnLock by rememberUpdatedState(onLockRecording)
    val latestOnDragState by rememberUpdatedState(onDragStateChanged)

    var isPressed by remember { mutableStateOf(false) }
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }

    val bgColor by animateColorAsState(
        targetValue = if (isPressed) MaterialTheme.colorScheme.primary else containerColor,
        label = "mic_bg",
    )
    val tintColor by animateColorAsState(
        targetValue = if (isPressed) MaterialTheme.colorScheme.onPrimary else iconTint,
        label = "mic_tint",
    )

    Box(
        modifier = modifier
            .size(48.dp)
            .semantics { contentDescription = strings.voiceHoldToRecord }
            .testTag("hold_to_record_mic_button")
            .pointerInput(cancelThresholdPx, lockThresholdPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()

                    if (!latestHasPerm) {
                        latestOnPermMissing()
                        return@awaitEachGesture
                    }

                    val startTimeMs = System.currentTimeMillis()
                    var totalDx = 0f
                    var totalDy = 0f
                    var locked = false
                    var cancelArmed = false

                    isPressed = true
                    dragX = 0f
                    dragY = 0f
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    latestOnStart()
                    latestOnDragState(true, false, 0f)

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                            if (change == null) break

                            if (!change.pressed) {
                                change.consume()
                                break
                            }

                            val delta = change.position - change.previousPosition
                            totalDx += delta.x
                            totalDy += delta.y
                            dragX = totalDx
                            dragY = totalDy
                            change.consume()

                            cancelArmed = totalDx <= -cancelThresholdPx
                            val lockProgress = (-totalDy / lockThresholdPx).coerceIn(0f, 1f)
                            latestOnDragState(true, cancelArmed, lockProgress)

                            if (totalDy <= -lockThresholdPx && !cancelArmed) {
                                locked = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                latestOnLock()
                                break
                            }
                        }
                    } finally {
                        isPressed = false
                        dragX = 0f
                        dragY = 0f
                        latestOnDragState(false, false, 0f)
                    }

                    if (!locked) {
                        val elapsed = System.currentTimeMillis() - startTimeMs
                        if (cancelArmed || elapsed < 400L) {
                            latestOnCancel()
                        } else {
                            latestOnSend()
                        }
                    }
                }
            }
            .graphicsLayer {
                if (isPressed) {
                    translationX = dragX.coerceIn(-cancelThresholdPx * 1.15f, 0f)
                    translationY = dragY.coerceIn(-lockThresholdPx * 1.15f, 0f)
                    scaleX = 1.24f
                    scaleY = 1.24f
                }
            }
            .clip(CircleShape)
            .background(bgColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Mic,
            contentDescription = strings.voiceHoldToRecord,
            tint = tintColor,
            modifier = Modifier.size(24.dp),
        )
    }
}

/**
 * Overlay bar shown during active hold-to-record (LTR physical slide-left-to-trash)
 * or locked hands-free recording (Trash cancel + live timer + Send button).
 */
@Composable
fun VoiceRecordingStatusBar(
    elapsedMs: Long,
    isLocked: Boolean,
    cancelArmed: Boolean,
    lockProgress: Float,
    language: AppLanguage,
    onCancelLocked: () -> Unit,
    onSendLocked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val pulseTransition = rememberInfiniteTransition(label = "rec_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
        label = "rec_dot_alpha",
    )

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            tonalElevation = 2.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (isLocked) {
                    IconButton(
                        onClick = onCancelLocked,
                        modifier = Modifier.testTag("voice_locked_cancel_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = strings.cancel,
                            tint = CallDanger,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .alpha(pulseAlpha)
                                .clip(CircleShape)
                                .background(CallDanger),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = FormatUtils.formatDurationMs(elapsedMs, language),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(
                        onClick = onSendLocked,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .testTag("voice_locked_send_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = strings.sendVoice,
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (cancelArmed) 38.dp else 32.dp)
                                .clip(CircleShape)
                                .background(
                                    if (cancelArmed) CallDanger else CallDanger.copy(alpha = 0.16f),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = strings.voiceSlideLeftCancel,
                                tint = if (cancelArmed) Color.White else CallDanger,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (cancelArmed) strings.voiceReleaseToCancel else strings.voiceSlideLeftCancel,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (cancelArmed) CallDanger else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(end = 10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = strings.voiceSlideUpLock,
                            tint = if (lockProgress > 0.35f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(18.dp)
                                .scale(1f + lockProgress * 0.25f),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .alpha(pulseAlpha)
                                .clip(CircleShape)
                                .background(CallDanger),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = FormatUtils.formatDurationMs(elapsedMs, language),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}
