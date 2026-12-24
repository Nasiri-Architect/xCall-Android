// app/src/main/java/com/example/ui/chat/ChatScreen.kt
package com.example.ui.chat

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.audio.VoicePlaybackState
import com.example.core.data.db.MessageEntity
import com.example.core.model.UserCode
import com.example.core.util.FormatUtils
import com.example.core.util.MediaStorageHelper
import com.example.ui.components.DonutUploadMiniProgress
import com.example.ui.components.DonutUploadProgressOverlay
import com.example.ui.components.FullScreenAvatarDialog
import com.example.ui.components.FullScreenImageViewerDialog
import com.example.ui.components.HoldToRecordMicButton
import com.example.ui.components.ManagedMediaItem
import com.example.ui.components.MediaManagerSheet
import com.example.ui.components.UserAvatar
import com.example.ui.components.VoiceRecordingStatusBar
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
    onInitiateVideoCall: (String) -> Unit,
    viewModel: ChatViewModel = hiltViewModel(),
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val recorderState by viewModel.recorderState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val uploadProgress by viewModel.uploadProgress.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    var showMicRationale by remember { mutableStateOf(false) }
    var selectedMessageForMenu by remember { mutableStateOf<MessageEntity?>(null) }
    var editingMessage by remember { mutableStateOf<MessageEntity?>(null) }
    var deletingMessage by remember { mutableStateOf<MessageEntity?>(null) }
    var viewingImageMessage by remember { mutableStateOf<MessageEntity?>(null) }
    var showMediaManager by remember { mutableStateOf(false) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    var isVoiceDragging by remember { mutableStateOf(false) }
    var voiceCancelArmed by remember { mutableStateOf(false) }
    var voiceLockProgress by remember { mutableFloatStateOf(0f) }

    val selectedIds = state.selectedMessageIds
    val isSelectionMode = selectedIds.isNotEmpty()
    val selectedMessages = remember(state.messages, selectedIds) {
        state.messages.filter { it.localId in selectedIds }
    }
    val hasCopyableSelection = selectedMessages.any { !it.text.isNullOrBlank() }
    val allSelectedOutgoing = selectedMessages.isNotEmpty() && selectedMessages.all { it.direction == MessageEntity.DIR_OUTGOING }

    BackHandler(enabled = isSelectionMode) {
        viewModel.clearSelection()
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.startVoiceRecording(locked = true)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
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

    LaunchedEffect(state.infoMessage) {
        state.infoMessage?.let { info ->
            snackbarHostState.showSnackbar(info)
            viewModel.clearInfo()
        }
    }

    val peerTitle = state.peerContact?.displayName ?: UserCode.format(peerCode)
    val peerSubtitle = FormatUtils.formatLastSeen(
        online = state.peerContact?.isOnline == true,
        lastSeenMs = state.peerContact?.lastSeen ?: 0L,
        language = language,
    )

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (isSelectionMode) {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = viewModel::clearSelection,
                            modifier = Modifier.testTag("chat_clear_selection_button"),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = strings.close)
                        }
                    },
                    title = {
                        Text(
                            text = FormatUtils.localizeDigits(strings.selectedCount(selectedIds.size), language),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    actions = {
                        IconButton(
                            onClick = viewModel::selectAllMessages,
                            modifier = Modifier.testTag("chat_select_all_button"),
                        ) {
                            Icon(Icons.Rounded.SelectAll, contentDescription = strings.selectAll)
                        }
                        if (hasCopyableSelection) {
                            IconButton(
                                onClick = {
                                    val combined = selectedMessages
                                        .mapNotNull { it.text?.trim()?.takeIf { t -> t.isNotEmpty() } }
                                        .joinToString("\n")
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("xMessenger messages", combined))
                                    Toast.makeText(context, strings.copiedMessagesToast, Toast.LENGTH_SHORT).show()
                                    viewModel.clearSelection()
                                },
                                modifier = Modifier.testTag("chat_copy_selected_button"),
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = strings.copy)
                            }
                        }
                        IconButton(
                            onClick = { showBatchDeleteConfirm = true },
                            modifier = Modifier.testTag("chat_delete_selected_button"),
                        ) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = strings.deleteForMe, tint = CallDanger)
                        }
                    },
                )
            } else {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back)
                        }
                    },
                    title = {
                        val avatarPath = state.peerContact?.remoteAvatarPath
                        val hasPeerAvatar = !avatarPath.isNullOrBlank() && File(avatarPath).exists()
                        var showPeerAvatar by remember(avatarPath) { mutableStateOf(false) }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            UserAvatar(
                                avatarPath = avatarPath,
                                label = peerTitle,
                                size = 38.dp,
                                isOnline = state.peerContact?.isOnline,
                                onClick = if (hasPeerAvatar) ({ showPeerAvatar = true }) else null,
                                modifier = Modifier.testTag("chat_peer_avatar"),
                            )
                            Column {
                                Text(
                                    text = peerTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = peerSubtitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (state.peerContact?.isOnline == true) StatusOnline else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (showPeerAvatar && hasPeerAvatar && avatarPath != null) {
                            FullScreenAvatarDialog(
                                avatarPath = avatarPath,
                                title = peerTitle,
                                closeContentDescription = strings.close,
                                onDismiss = { showPeerAvatar = false },
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showMediaManager = true },
                            modifier = Modifier.testTag("chat_media_manager_button"),
                        ) {
                            Icon(
                                Icons.Rounded.FolderOpen,
                                contentDescription = strings.mediaManager,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { onInitiateVideoCall(peerCode) },
                            modifier = Modifier.testTag("chat_video_call_button"),
                        ) {
                            Icon(Icons.Rounded.Videocam, contentDescription = strings.videoCall, tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(
                            onClick = { onInitiateCall(peerCode) },
                            modifier = Modifier.testTag("chat_call_button"),
                        ) {
                            Icon(Icons.Rounded.Call, contentDescription = strings.voiceCall, tint = MaterialTheme.colorScheme.primary)
                        }
                    },
                )
            }
        },
        bottomBar = {
            if (!isSelectionMode) Column(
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

                AnimatedVisibility(visible = recorderState.isRecording && recorderState.isLocked && !isVoiceDragging) {
                    VoiceRecordingStatusBar(
                        elapsedMs = recorderState.durationMs,
                        isLocked = true,
                        cancelArmed = false,
                        lockProgress = 1f,
                        language = language,
                        onCancelLocked = viewModel::cancelRecording,
                        onSendLocked = viewModel::stopAndSendRecording,
                    )
                }

                if ((!recorderState.isRecording || !recorderState.isLocked || isVoiceDragging) && state.voiceDraft == null) {
                    val originalDirection = LocalLayoutDirection.current
                    val showInlineRecording = isVoiceDragging || (recorderState.isRecording && !recorderState.isLocked)
                    // Keep mic on the physical right edge so sliding left toward Trash works in both LTR and RTL.
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (showInlineRecording) {
                                VoiceRecordingStatusBar(
                                    elapsedMs = recorderState.durationMs,
                                    isLocked = false,
                                    cancelArmed = voiceCancelArmed,
                                    lockProgress = voiceLockProgress,
                                    language = language,
                                    onCancelLocked = viewModel::cancelRecording,
                                    onSendLocked = viewModel::stopAndSendRecording,
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                IconButton(
                                    onClick = {
                                        runCatching { photoPickerLauncher.launch(arrayOf("image/*")) }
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

                                CompositionLocalProvider(LocalLayoutDirection provides originalDirection) {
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
                                }
                            }

                            if (state.inputText.isNotBlank() && !showInlineRecording) {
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
                                val hasMicPerm = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO,
                                ) == PackageManager.PERMISSION_GRANTED
                                HoldToRecordMicButton(
                                    hasMicPermission = hasMicPerm,
                                    onPermissionMissing = { showMicRationale = true },
                                    onStartRecording = { viewModel.startVoiceRecording(locked = false) },
                                    onStopAndSend = viewModel::stopAndSendRecording,
                                    onCancelRecording = viewModel::cancelRecording,
                                    onLockRecording = viewModel::lockVoiceRecording,
                                    onDragStateChanged = { dragging, cancelArmed, lockProgress ->
                                        isVoiceDragging = dragging
                                        voiceCancelArmed = cancelArmed
                                        voiceLockProgress = lockProgress
                                    },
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
                        isSelectionMode = isSelectionMode,
                        isSelected = msg.localId in selectedIds,
                        onToggleSelect = { viewModel.toggleMessageSelection(msg.localId) },
                        uploadFraction = uploadProgress[msg.localId],
                        isDownloading = state.downloadingMessageIds.contains(msg.localId),
                        playbackState = playbackState,
                        onPlayOrDownloadVoice = { viewModel.playOrDownloadVoice(msg) },
                        onDownloadFile = {
                            val isImg = MediaStorageHelper.isImageMedia(msg.mimeType, msg.fileName)
                            val isAud = MediaStorageHelper.isAudioMedia(msg.mimeType, msg.fileName)
                            viewModel.downloadBlob(
                                localId = msg.localId,
                                autoPlayAfter = isAud,
                                autoOpenContext = if (msg.kind == MessageEntity.KIND_FILE && !isImg && !isAud) context else null,
                                autoOpenDisplayName = msg.fileName,
                                autoOpenMimeType = msg.mimeType,
                                failedMessage = strings.fileOpenFailedMsg,
                            )
                        },
                        onOpenFile = {
                            viewModel.openMessageFile(
                                context = context,
                                message = msg,
                                failedMessage = strings.fileOpenFailedMsg,
                                missingMessage = strings.fileMissingMsg,
                            )
                        },
                        onViewImage = { viewingImageMessage = msg },
                        onOpenMenu = { selectedMessageForMenu = msg },
                        onSeekVoice = { pos -> viewModel.seekVoice("msg_${msg.localId}", pos) },
                        onCycleSpeed = viewModel::cyclePlaybackSpeed,
                    )
                }
            }
        }
    }

    selectedMessageForMenu?.let { msg ->
        val localFile = msg.localFilePath?.let { File(it) }?.takeIf { it.exists() }
        val isImage = msg.kind == MessageEntity.KIND_FILE && MediaStorageHelper.isImageMedia(msg.mimeType, msg.fileName)
        val isAudio = msg.kind == MessageEntity.KIND_FILE && MediaStorageHelper.isAudioMedia(msg.mimeType, msg.fileName)
        val isOutgoing = msg.direction == MessageEntity.DIR_OUTGOING

        ModalBottomSheet(onDismissRequest = { selectedMessageForMenu = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
            ) {
                if (localFile == null && msg.kind == MessageEntity.KIND_FILE && !msg.blobId.isNullOrBlank()) {
                    ListItem(
                        headlineContent = { Text(strings.download) },
                        leadingContent = { Icon(Icons.Rounded.Download, contentDescription = null) },
                        modifier = Modifier.clickable {
                            selectedMessageForMenu = null
                            if (isAudio) {
                                viewModel.playOrDownloadVoice(msg)
                            } else {
                                viewModel.openMessageFile(
                                    context = context,
                                    message = msg,
                                    failedMessage = strings.fileOpenFailedMsg,
                                    missingMessage = strings.fileMissingMsg,
                                )
                            }
                        },
                    )
                }
                if (localFile != null && msg.kind != MessageEntity.KIND_TEXT) {
                    val isPlayable = msg.kind == MessageEntity.KIND_VOICE || isAudio
                    ListItem(
                        headlineContent = {
                            Text(if (isPlayable) strings.play else strings.openOrView)
                        },
                        leadingContent = {
                            Icon(
                                if (isPlayable) Icons.Rounded.PlayArrow else Icons.Rounded.OpenInNew,
                                contentDescription = null,
                            )
                        },
                        modifier = Modifier.clickable {
                            selectedMessageForMenu = null
                            when {
                                isPlayable -> viewModel.playOrDownloadVoice(msg)
                                isImage -> viewingImageMessage = msg
                                else -> viewModel.openMessageFile(
                                    context = context,
                                    message = msg,
                                    failedMessage = strings.fileOpenFailedMsg,
                                    missingMessage = strings.fileMissingMsg,
                                )
                            }
                        },
                    )
                    if (msg.kind == MessageEntity.KIND_FILE) {
                        ListItem(
                            headlineContent = { Text(strings.openWith) },
                            leadingContent = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                            modifier = Modifier.clickable {
                                selectedMessageForMenu = null
                                viewModel.openMessageFile(
                                    context = context,
                                    message = msg,
                                    forceChooserAllTypes = true,
                                    failedMessage = strings.fileOpenFailedMsg,
                                    missingMessage = strings.fileMissingMsg,
                                )
                            },
                        )
                    }
                    ListItem(
                        headlineContent = { Text(strings.shareFile) },
                        leadingContent = { Icon(Icons.Rounded.Share, contentDescription = null) },
                        modifier = Modifier.clickable {
                            selectedMessageForMenu = null
                            viewModel.shareMessageFile(
                                context = context,
                                message = msg,
                                failedMessage = strings.fileOpenFailedMsg,
                                missingMessage = strings.fileMissingMsg,
                            )
                        },
                    )
                    ListItem(
                        headlineContent = { Text(strings.saveToStorage) },
                        leadingContent = { Icon(Icons.Rounded.SaveAlt, contentDescription = null) },
                        modifier = Modifier.clickable {
                            selectedMessageForMenu = null
                            viewModel.saveMessageMediaToStorage(
                                context = context,
                                message = msg,
                                savedMessage = strings.savedToStorageMsg,
                                failedMessage = strings.saveFailedMsg,
                            )
                        },
                    )
                }

                if (isOutgoing && (msg.kind == MessageEntity.KIND_TEXT || !msg.text.isNullOrBlank())) {
                    ListItem(
                        headlineContent = { Text(strings.editMessage) },
                        leadingContent = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        modifier = Modifier.clickable {
                            selectedMessageForMenu = null
                            editingMessage = msg
                        },
                    )
                }

                ListItem(
                    headlineContent = { Text(strings.selectMessage) },
                    leadingContent = {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                    },
                    modifier = Modifier.clickable {
                        selectedMessageForMenu = null
                        viewModel.toggleMessageSelection(msg.localId)
                    },
                )

                ListItem(
                    headlineContent = { Text(strings.deleteForMe, color = CallDanger) },
                    leadingContent = {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = CallDanger)
                    },
                    modifier = Modifier.clickable {
                        selectedMessageForMenu = null
                        deletingMessage = msg
                    },
                )
            }
        }
    }

    editingMessage?.let { msg ->
        var draftText by remember(msg.localId) { mutableStateOf(msg.text.orEmpty()) }
        AlertDialog(
            onDismissRequest = { editingMessage = null },
            title = { Text(strings.editMessageTitle) },
            text = {
                OutlinedTextField(
                    value = draftText,
                    onValueChange = { draftText = it },
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth().testTag("edit_message_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.editMessage(msg.localId, draftText)
                        editingMessage = null
                    },
                    enabled = draftText.isNotBlank(),
                ) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { editingMessage = null }) { Text(strings.cancel) }
            },
        )
    }

    deletingMessage?.let { msg ->
        val isOutgoing = msg.direction == MessageEntity.DIR_OUTGOING
        AlertDialog(
            onDismissRequest = { deletingMessage = null },
            title = { Text(strings.deleteMessageTitle) },
            text = { Text(strings.deleteMessageBody) },
            confirmButton = {
                if (isOutgoing) {
                    Button(
                        onClick = {
                            viewModel.deleteMessage(msg.localId, forEveryone = true)
                            deletingMessage = null
                        },
                    ) { Text(strings.deleteForEveryone) }
                } else {
                    Button(
                        onClick = {
                            viewModel.deleteMessage(msg.localId, forEveryone = false)
                            deletingMessage = null
                        },
                    ) { Text(strings.deleteForMe) }
                }
            },
            dismissButton = {
                Row {
                    if (isOutgoing) {
                        TextButton(
                            onClick = {
                                viewModel.deleteMessage(msg.localId, forEveryone = false)
                                deletingMessage = null
                            },
                        ) { Text(strings.deleteForMe) }
                    }
                    TextButton(onClick = { deletingMessage = null }) { Text(strings.cancel) }
                }
            },
        )
    }

    if (showBatchDeleteConfirm && isSelectionMode) {
        AlertDialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            title = {
                Text(FormatUtils.localizeDigits(strings.deleteSelectedTitle(selectedIds.size), language))
            },
            text = { Text(strings.deleteSelectedBody) },
            confirmButton = {
                if (allSelectedOutgoing) {
                    Button(
                        onClick = {
                            viewModel.deleteSelectedMessages(forEveryone = true)
                            showBatchDeleteConfirm = false
                        },
                    ) { Text(strings.deleteForEveryone) }
                } else {
                    Button(
                        onClick = {
                            viewModel.deleteSelectedMessages(forEveryone = false)
                            showBatchDeleteConfirm = false
                        },
                    ) { Text(strings.deleteForMe) }
                }
            },
            dismissButton = {
                Row {
                    if (allSelectedOutgoing) {
                        TextButton(
                            onClick = {
                                viewModel.deleteSelectedMessages(forEveryone = false)
                                showBatchDeleteConfirm = false
                            },
                        ) { Text(strings.deleteForMe) }
                    }
                    TextButton(onClick = { showBatchDeleteConfirm = false }) { Text(strings.cancel) }
                }
            },
        )
    }

    viewingImageMessage?.let { msg ->
        val file = msg.localFilePath?.let { File(it) }?.takeIf { it.exists() }
        if (file != null) {
            FullScreenImageViewerDialog(
                file = file,
                title = msg.fileName ?: strings.photoLabel,
                onSave = {
                    viewModel.saveMessageMediaToStorage(
                        context = context,
                        message = msg,
                        savedMessage = strings.savedToStorageMsg,
                        failedMessage = strings.saveFailedMsg,
                    )
                },
                onDelete = { viewModel.deleteMessage(msg.localId, forEveryone = msg.direction == MessageEntity.DIR_OUTGOING) },
                onDismiss = { viewingImageMessage = null },
            )
        } else {
            viewingImageMessage = null
        }
    }

    if (showMediaManager) {
        val managedItems = remember(state.messages) {
            state.messages
                .filter { it.kind == MessageEntity.KIND_FILE || it.kind == MessageEntity.KIND_VOICE }
                .map { msg ->
                    ManagedMediaItem(
                        id = msg.localId,
                        title = msg.fileName ?: if (msg.kind == MessageEntity.KIND_VOICE) strings.voiceMessageLabel else strings.attachmentLabel,
                        mimeType = msg.mimeType,
                        isVoice = msg.kind == MessageEntity.KIND_VOICE,
                        sizeBytes = msg.sizeBytes,
                        durationMs = msg.durationMs,
                        timestamp = msg.timestamp,
                        localFile = msg.localFilePath?.let { File(it) }?.takeIf { it.exists() },
                    )
                }
                .reversed()
        }
        MediaManagerSheet(
            items = managedItems,
            onViewPhoto = { item ->
                showMediaManager = false
                viewingImageMessage = state.messages.firstOrNull { it.localId == item.id }
            },
            onPlayVoice = { item ->
                showMediaManager = false
                state.messages.firstOrNull { it.localId == item.id }?.let { viewModel.playOrDownloadVoice(it) }
            },
            onOpenFile = { item ->
                state.messages.firstOrNull { it.localId == item.id }?.let {
                    viewModel.openMessageFile(
                        context = context,
                        message = it,
                        failedMessage = strings.fileOpenFailedMsg,
                        missingMessage = strings.fileMissingMsg,
                    )
                }
            },
            onDownload = { item -> viewModel.downloadBlob(item.id) },
            onSaveToStorage = { item ->
                state.messages.firstOrNull { it.localId == item.id }?.let { msg ->
                    viewModel.saveMessageMediaToStorage(
                        context = context,
                        message = msg,
                        savedMessage = strings.savedToStorageMsg,
                        failedMessage = strings.saveFailedMsg,
                    )
                }
            },
            onDeleteCompletely = { item ->
                val msg = state.messages.firstOrNull { it.localId == item.id }
                viewModel.deleteMessage(item.id, forEveryone = msg?.direction == MessageEntity.DIR_OUTGOING)
            },
            onDismiss = { showMediaManager = false },
        )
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatMessageBubble(
    message: MessageEntity,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    uploadFraction: Float?,
    isDownloading: Boolean,
    playbackState: VoicePlaybackState,
    onPlayOrDownloadVoice: () -> Unit,
    onDownloadFile: () -> Unit,
    onOpenFile: () -> Unit,
    onViewImage: () -> Unit,
    onOpenMenu: () -> Unit,
    onSeekVoice: (Long) -> Unit,
    onCycleSpeed: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val isOutgoing = message.direction == MessageEntity.DIR_OUTGOING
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
    val rowBg = if (isSelected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    } else {
        Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(rowBg)
            .combinedClickable(
                onClick = {
                    if (isSelectionMode) {
                        onToggleSelect()
                    } else if (message.kind == MessageEntity.KIND_TEXT) {
                        onOpenMenu()
                    }
                },
                onLongClick = onToggleSelect,
            )
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isSelectionMode) {
            Icon(
                imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = strings.selectMessage,
                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .size(24.dp),
            )
        }
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = if (isOutgoing) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Surface(
                color = containerColor,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .widthIn(max = 290.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .combinedClickable(
                        onClick = {
                            if (isSelectionMode) {
                                onToggleSelect()
                            } else if (message.kind == MessageEntity.KIND_FILE && uploadFraction == null) {
                                val isImage = MediaStorageHelper.isImageMedia(message.mimeType, message.fileName)
                                val isAudio = MediaStorageHelper.isAudioMedia(message.mimeType, message.fileName)
                                val hasFile = message.localFilePath?.let { File(it) }?.exists() == true
                                when {
                                    isImage && hasFile -> onViewImage()
                                    isAudio -> onPlayOrDownloadVoice()
                                    hasFile -> onOpenFile()
                                    !isDownloading -> onDownloadFile()
                                }
                            } else {
                                onOpenMenu()
                            }
                        },
                        onLongClick = onToggleSelect,
                    ),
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
                            if (uploadFraction != null) {
                                DonutUploadMiniProgress(progress = uploadFraction, ringSize = 44.dp)
                            } else {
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
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Slider(
                                    value = if (dur > 0L) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f,
                                    onValueChange = { fraction ->
                                        if (dur > 0L) onSeekVoice((fraction * dur).toLong())
                                    },
                                    enabled = message.localFilePath != null && dur > 0L && uploadFraction == null,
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
                        val isImage = MediaStorageHelper.isImageMedia(message.mimeType, message.fileName)
                        val isAudio = MediaStorageHelper.isAudioMedia(message.mimeType, message.fileName)
                        val localFile = message.localFilePath?.let { File(it) }?.takeIf { it.exists() }
                        when {
                            isImage && localFile != null -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(200.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                ) {
                                    AsyncImage(
                                        model = localFile,
                                        contentDescription = message.fileName ?: strings.photoLabel,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    if (uploadFraction != null) {
                                        DonutUploadProgressOverlay(
                                            progress = uploadFraction,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                            isAudio -> {
                                val playKey = "msg_${message.localId}"
                                val isActive = playbackState.activeKey == playKey
                                val isPlaying = isActive && playbackState.isPlaying
                                val pos = if (isActive) playbackState.positionMs else 0L
                                val dur = if (isActive && playbackState.durationMs > 0L) playbackState.durationMs else message.durationMs ?: 0L
                                val speedLabel = when (playbackState.speed) {
                                    1.5f -> "1.5x"
                                    2.0f -> "2x"
                                    else -> "1x"
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    if (uploadFraction != null) {
                                        DonutUploadMiniProgress(progress = uploadFraction, ringSize = 44.dp)
                                    } else {
                                        IconButton(
                                            onClick = onPlayOrDownloadVoice,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary)
                                                .testTag("audio_play_button_${message.localId}"),
                                        ) {
                                            when {
                                                isDownloading -> CircularProgressIndicator(
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                    strokeWidth = 2.dp,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                localFile == null -> Icon(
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
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(
                                                imageVector = Icons.Rounded.MusicNote,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(15.dp),
                                            )
                                            Text(
                                                text = message.fileName ?: strings.musicFileLabel,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        Text(
                                            text = FormatUtils.formatFileSize(message.sizeBytes),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = contentColor.copy(alpha = 0.7f),
                                        )
                                    }
                                    if (uploadFraction == null) {
                                        IconButton(
                                            onClick = onOpenMenu,
                                            modifier = Modifier.testTag("file_menu_button_${message.localId}"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.MoreVert,
                                                contentDescription = strings.fileActionsDesc,
                                                tint = contentColor.copy(alpha = 0.75f),
                                            )
                                        }
                                    }
                                }
                                Slider(
                                    value = if (dur > 0L) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f,
                                    onValueChange = { fraction ->
                                        if (dur > 0L) onSeekVoice((fraction * dur).toLong())
                                    },
                                    enabled = localFile != null && dur > 0L && uploadFraction == null,
                                    modifier = Modifier.height(24.dp),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = if (isActive && dur > 0L) {
                                            "${FormatUtils.formatDurationMs(pos, language)} / ${FormatUtils.formatDurationMs(dur, language)}"
                                        } else {
                                            FormatUtils.formatDurationMs(dur, language)
                                        },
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
                            else -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    if (uploadFraction != null) {
                                        DonutUploadMiniProgress(progress = uploadFraction)
                                    } else {
                                        Icon(
                                            imageVector = if (isImage) Icons.Rounded.Image else Icons.Rounded.InsertDriveFile,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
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
                                    if (localFile == null && uploadFraction == null) {
                                        if (isDownloading) {
                                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                        } else {
                                            Icon(Icons.Rounded.Download, contentDescription = strings.download)
                                        }
                                    }
                                    if (uploadFraction == null) {
                                        IconButton(
                                            onClick = onOpenMenu,
                                            modifier = Modifier.testTag("file_menu_button_${message.localId}"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.MoreVert,
                                                contentDescription = strings.fileActionsDesc,
                                                tint = contentColor.copy(alpha = 0.75f),
                                            )
                                        }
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
                    if (message.isEdited) {
                        Text(
                            text = strings.editedLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontStyle = FontStyle.Italic,
                            color = contentColor.copy(alpha = 0.6f),
                        )
                    }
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
