// app/src/main/java/com/example/ui/chat/ChatScreen.kt
package com.example.ui.chat

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.audio.VoicePlaybackState
import com.example.core.data.db.MessageEntity
import com.example.core.util.FormatUtils
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.CallDanger
import com.example.ui.theme.StatusOnline
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    peerCode: String,
    startVoiceRecord: Boolean,
    onBack: () -> Unit,
    onInitiateCall: (String) -> Unit,
    viewModel: ChatViewModel = hiltViewModel(),
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val recorderState by viewModel.recorderState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    var showMicRationale by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.startVoiceRecording(locked = true)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) viewModel.sendMediaUri(uri)
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.sendMediaUri(uri)
    }

    LaunchedEffect(peerCode) {
        viewModel.bindPeer(peerCode)
    }

    DisposableEffect(peerCode) {
        viewModel.onChatVisible(peerCode)
        onDispose {
            viewModel.onChatHidden(peerCode)
        }
    }

    LaunchedEffect(startVoiceRecord) {
        if (startVoiceRecord) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.startVoiceRecording(locked = true)
            } else {
                showMicRationale = true
            }
        }
    }

    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let { err ->
            snackbarHostState.showSnackbar(err)
            viewModel.clearError()
        }
    }

    val peerTitle = state.peerContact?.displayName ?: peerCode
    val peerSubtitle = FormatUtils.formatLastSeen(
        online = state.peerContact?.isOnline == true,
        lastSeenMs = state.peerContact?.lastSeen ?: 0L,
        language = language,
    )

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back)
                    }
                },
                title = {
                    Column {
                        Text(peerTitle, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        Text(
                            text = peerSubtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (state.peerContact?.isOnline == true) StatusOnline else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { onInitiateCall(peerCode) },
                        modifier = Modifier.testTag("chat_call_button"),
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = strings.voiceCall, tint = MaterialTheme.colorScheme.primary)
                    }
                },
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                AnimatedVisibility(visible = state.voiceDraft != null) {
                    val draft = state.voiceDraft
                    if (draft != null) {
                        val isDraftActive = playbackState.activeKey == ChatViewModel.DRAFT_PLAY_KEY
                        VoiceDraftPreviewBar(
                            durationMs = draft.durationMs,
                            isPlaying = isDraftActive && playbackState.isPlaying,
                            positionMs = if (isDraftActive) playbackState.positionMs else 0L,
                            isSending = state.isSending,
                            onTogglePlay = viewModel::toggleDraftPlayback,
                            onDiscard = viewModel::discardVoiceDraft,
                            onSend = viewModel::sendVoiceDraft,
                        )
                    }
                }

                AnimatedVisibility(visible = recorderState.isRecording) {
                    RecordingControlBar(
                        durationMs = recorderState.durationMs,
                        amplitude = recorderState.amplitude,
                        isLocked = recorderState.isLocked,
                        onLock = viewModel::lockVoiceRecording,
                        onCancel = viewModel::cancelRecording,
                        onStopAndPreview = viewModel::stopRecordingForPreview,
                    )
                }

                if (!recorderState.isRecording && state.voiceDraft == null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            modifier = Modifier.testTag("pick_image_button"),
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = strings.sendPhoto, tint = MaterialTheme.colorScheme.primary)
                        }

                        IconButton(
                            onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier.testTag("pick_file_button"),
                        ) {
                            Icon(Icons.Rounded.AttachFile, contentDescription = strings.sendFile, tint = MaterialTheme.colorScheme.primary)
                        }

                        OutlinedTextField(
                            value = state.inputText,
                            onValueChange = viewModel::onInputChanged,
                            placeholder = { Text(strings.messagePlaceholder) },
                            shape = RoundedCornerShape(24.dp),
                            maxLines = 4,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_message_input"),
                        )

                        if (state.inputText.isNotBlank()) {
                            IconButton(
                                onClick = viewModel::sendText,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .testTag("send_message_button"),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = strings.send,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                )
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO,
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        viewModel.startVoiceRecording(locked = true)
                                    } else {
                                        showMicRationale = true
                                    }
                                },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .testTag("record_voice_button"),
                            ) {
                                Icon(
                                    Icons.Rounded.Mic,
                                    contentDescription = strings.recordVoice,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        if (state.messages.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = strings.chatEmptyPrivacy,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .testTag("chat_messages_list"),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.messages, key = { it.localId }) { msg ->
                    ChatMessageBubble(
                        message = msg,
                        isDownloading = state.downloadingMessageIds.contains(msg.localId),
                        playbackState = playbackState,
                        onPlayOrDownloadVoice = { viewModel.playOrDownloadVoice(msg) },
                        onDownloadFile = { viewModel.downloadBlob(msg.localId) },
                        onSeekVoice = { pos -> viewModel.seekVoice("msg_${msg.localId}", pos) },
                        onCycleSpeed = viewModel::cyclePlaybackSpeed,
                    )
                }
            }
        }
    }

    if (showMicRationale) {
        AlertDialog(
            onDismissRequest = { showMicRationale = false },
            title = { Text(strings.micPermissionTitle) },
            text = { Text(strings.micPermissionBody) },
            confirmButton = {
                Button(
                    onClick = {
                        showMicRationale = false
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                ) { Text(strings.allow) }
            },
            dismissButton = {
                TextButton(onClick = { showMicRationale = false }) { Text(strings.cancel) }
            },
        )
    }
}

@Composable
private fun ChatMessageBubble(
    message: MessageEntity,
    isDownloading: Boolean,
    playbackState: VoicePlaybackState,
    onPlayOrDownloadVoice: () -> Unit,
    onDownloadFile: () -> Unit,
    onSeekVoice: (Long) -> Unit,
    onCycleSpeed: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val isOutgoing = message.direction == MessageEntity.DIR_OUTGOING
    val align = if (isOutgoing) Alignment.End else Alignment.Start
    val containerColor = if (isOutgoing) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = if (isOutgoing) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = align,
    ) {
        Surface(
            color = containerColor,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.widthIn(max = 290.dp),
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                when (message.kind) {
                    MessageEntity.KIND_VOICE -> {
                        val playKey = "msg_${message.localId}"
                        val isActive = playbackState.activeKey == playKey
                        val isPlaying = isActive && playbackState.isPlaying
                        val pos = if (isActive) playbackState.positionMs else 0L
                        val dur = (if (isActive && playbackState.durationMs > 0L) playbackState.durationMs else message.durationMs ?: 0L)
                        val speedLabel = when (playbackState.speed) {
                            1.5f -> "1.5x"
                            2.0f -> "2x"
                            else -> "1x"
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            IconButton(
                                onClick = onPlayOrDownloadVoice,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                            ) {
                                when {
                                    isDownloading -> CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    message.localFilePath == null -> Icon(
                                        Icons.Rounded.Download,
                                        contentDescription = strings.download,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                    )
                                    isPlaying -> Icon(
                                        Icons.Rounded.Pause,
                                        contentDescription = strings.pause,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                    )
                                    else -> Icon(
                                        Icons.Rounded.PlayArrow,
                                        contentDescription = strings.play,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Slider(
                                    value = if (dur > 0L) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f,
                                    onValueChange = { fraction ->
                                        if (dur > 0L) onSeekVoice((fraction * dur).toLong())
                                    },
                                    enabled = message.localFilePath != null && dur > 0L,
                                    modifier = Modifier.height(24.dp),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = FormatUtils.formatDurationMs(if (isActive && pos > 0L) pos else dur, language),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = contentColor.copy(alpha = 0.8f),
                                    )
                                    Text(
                                        text = speedLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(onClick = onCycleSpeed)
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }

                    MessageEntity.KIND_FILE -> {
                        val isImage = message.mimeType?.startsWith("image/") == true
                        val localFile = message.localFilePath?.let { File(it) }?.takeIf { it.exists() }
                        if (isImage && localFile != null) {
                            AsyncImage(
                                model = localFile,
                                contentDescription = message.fileName ?: strings.photoLabel,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(190.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = localFile == null && !isDownloading, onClick = onDownloadFile),
                            ) {
                                Icon(
                                    imageVector = if (isImage) Icons.Rounded.Image else Icons.Rounded.InsertDriveFile,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = message.fileName ?: strings.attachmentLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = FormatUtils.formatFileSize(message.sizeBytes),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = contentColor.copy(alpha = 0.7f),
                                    )
                                }
                                if (localFile == null) {
                                    if (isDownloading) {
                                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                    } else {
                                        Icon(Icons.Rounded.Download, contentDescription = strings.download)
                                    }
                                }
                            }
                        }
                        if (!message.text.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(text = message.text, style = MaterialTheme.typography.bodyLarge, color = contentColor)
                        }
                    }

                    else -> {
                        val display = when (message.status) {
                            MessageEntity.STATUS_FAILED -> message.text ?: strings.messageErrorFallback
                            else -> message.text.orEmpty()
                        }
                        Text(text = display, style = MaterialTheme.typography.bodyLarge, color = contentColor)
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = FormatUtils.formatTimeShort(message.timestamp, language),
                        style = MaterialTheme.typography.labelMedium,
                        color = contentColor.copy(alpha = 0.65f),
                    )
                    if (isOutgoing) {
                        val (icon, tint) = when (message.status) {
                            MessageEntity.STATUS_DELIVERED -> Icons.Rounded.DoneAll to StatusOnline
                            MessageEntity.STATUS_SENT -> Icons.Rounded.Check to contentColor.copy(alpha = 0.75f)
                            MessageEntity.STATUS_FAILED -> Icons.Rounded.ErrorOutline to CallDanger
                            else -> Icons.Rounded.Schedule to contentColor.copy(alpha = 0.6f)
                        }
                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordingControlBar(
    durationMs: Long,
    amplitude: Float,
    isLocked: Boolean,
    onLock: () -> Unit,
    onCancel: () -> Unit,
    onStopAndPreview: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    Surface(
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onCancel) {
                Icon(Icons.Rounded.Delete, contentDescription = strings.cancel, tint = CallDanger)
            }
            Icon(
                Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = CallDanger,
                modifier = Modifier.size((18 + (amplitude * 10)).dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = strings.recordingLabel(FormatUtils.formatDurationMs(durationMs, language)),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
            if (!isLocked) {
                IconButton(onClick = onLock) {
                    Icon(Icons.Rounded.Lock, contentDescription = strings.lockRecording)
                }
            }
            IconButton(
                onClick = onStopAndPreview,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            ) {
                Icon(Icons.Rounded.Stop, contentDescription = strings.stopAndPreview, tint = MaterialTheme.colorScheme.onPrimary)
            }
        }
    }
}

@Composable
private fun VoiceDraftPreviewBar(
    durationMs: Long,
    isPlaying: Boolean,
    positionMs: Long,
    isSending: Boolean,
    onTogglePlay: () -> Unit,
    onDiscard: () -> Unit,
    onSend: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onDiscard) {
                Icon(Icons.Rounded.Close, contentDescription = strings.discardPreview, tint = CallDanger)
            }
            IconButton(onClick = onTogglePlay) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) strings.pause else strings.play,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                text = strings.voicePreviewLabel(FormatUtils.formatDurationMs(if (isPlaying) positionMs else durationMs, language)),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onSend,
                enabled = !isSending,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            ) {
                if (isSending) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Icon(
                        Icons.AutoMirrored.Rounded.Send,
                        contentDescription = strings.sendVoiceMessage,
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
    }
}
