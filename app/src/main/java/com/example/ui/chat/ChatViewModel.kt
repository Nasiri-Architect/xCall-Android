// app/src/main/java/com/example/ui/chat/ChatViewModel.kt
package com.example.ui.chat

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.audio.OggOpusRecorder
import com.example.core.audio.RecordedVoiceClip
import com.example.core.audio.RecorderState
import com.example.core.audio.VoicePlaybackState
import com.example.core.audio.VoicePlayerController
import com.example.core.crypto.CryptoResult
import com.example.core.data.db.ContactEntity
import com.example.core.data.db.MessageEntity
import com.example.core.data.repository.ContactsRepository
import com.example.core.data.repository.MessagingRepository
import com.example.core.data.repository.SendMessageResult
import com.example.core.service.NotificationHelper
import com.example.core.util.FormatUtils
import com.example.core.util.MediaStorageHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

data class ChatUiState(
    val peerCode: String = "",
    val peerContact: ContactEntity? = null,
    val messages: List<MessageEntity> = emptyList(),
    val inputText: String = "",
    val isSending: Boolean = false,
    val downloadingMessageIds: Set<Long> = emptySet(),
    val voiceDraft: RecordedVoiceClip? = null,
    val selectedMessageIds: Set<Long> = emptySet(),
    val errorMessage: String? = null,
    val infoMessage: String? = null,
)

@HiltViewModel
class ChatViewModel @Inject constructor(
    private val messagingRepository: MessagingRepository,
    private val contactsRepository: ContactsRepository,
    private val recorder: OggOpusRecorder,
    private val playerController: VoicePlayerController,
    private val notificationHelper: NotificationHelper,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    val recorderState: StateFlow<RecorderState> = recorder.state
    val playbackState: StateFlow<VoicePlaybackState> = playerController.state
    val uploadProgress: StateFlow<Map<Long, Float>> = messagingRepository.uploadProgressByLocalId

    private var boundPeerCode: String? = null

    fun bindPeer(peerCode: String) {
        messagingRepository.activeChatPeer = peerCode
        notificationHelper.cancelMessageNotification(peerCode)
        if (boundPeerCode == peerCode) {
            viewModelScope.launch { messagingRepository.markConversationRead(peerCode) }
            return
        }
        boundPeerCode = peerCode
        _uiState.value = _uiState.value.copy(peerCode = peerCode)

        contactsRepository.observeContact(peerCode)
            .onEach { contact ->
                _uiState.value = _uiState.value.copy(peerContact = contact)
            }
            .launchIn(viewModelScope)

        messagingRepository.observeConversation(peerCode)
            .onEach { list ->
                val validIds = list.mapTo(HashSet()) { it.localId }
                val prunedSelection = _uiState.value.selectedMessageIds.filterTo(HashSet()) { it in validIds }
                _uiState.value = _uiState.value.copy(
                    messages = list,
                    selectedMessageIds = prunedSelection,
                )
                if (list.any { it.direction == MessageEntity.DIR_INCOMING && !it.isRead }) {
                    messagingRepository.markConversationRead(peerCode)
                    notificationHelper.cancelMessageNotification(peerCode)
                }
            }
            .launchIn(viewModelScope)

        viewModelScope.launch {
            messagingRepository.markConversationRead(peerCode)
        }
    }

    fun onChatVisible(peerCode: String) {
        messagingRepository.activeChatPeer = peerCode
        notificationHelper.cancelMessageNotification(peerCode)
    }

    fun onChatHidden(peerCode: String) {
        if (messagingRepository.activeChatPeer == peerCode) {
            messagingRepository.activeChatPeer = null
        }
    }

    fun onInputChanged(value: String) {
        _uiState.value = _uiState.value.copy(inputText = value)
    }

    fun sendText() {
        val peer = boundPeerCode ?: return
        val text = _uiState.value.inputText.trim()
        if (text.isEmpty()) return
        _uiState.value = _uiState.value.copy(inputText = "", isSending = true)

        viewModelScope.launch {
            when (val res = messagingRepository.sendTextMessage(peer, text)) {
                is SendMessageResult.Failed -> {
                    _uiState.value = _uiState.value.copy(
                        isSending = false,
                        errorMessage = FormatUtils.formatErrorFa(res.errorCode),
                    )
                }
                else -> {
                    _uiState.value = _uiState.value.copy(isSending = false)
                }
            }
        }
    }

    fun sendMediaUri(uri: Uri) {
        val peer = boundPeerCode ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSending = true)
            when (val res = messagingRepository.sendFileOrImageFromUri(peer, uri)) {
                is SendMessageResult.Failed -> {
                    _uiState.value = _uiState.value.copy(
                        isSending = false,
                        errorMessage = FormatUtils.formatErrorFa(res.errorCode),
                    )
                }
                else -> _uiState.value = _uiState.value.copy(isSending = false)
            }
        }
    }

    fun editMessage(localId: Long, newText: String) {
        viewModelScope.launch {
            val res = messagingRepository.editMessage(localId, newText)
            if (res.isFailure) {
                _uiState.value = _uiState.value.copy(
                    errorMessage = res.exceptionOrNull()?.message ?: "edit_failed",
                )
            }
        }
    }

    fun deleteMessage(localId: Long, forEveryone: Boolean) {
        if (playerController.state.value.activeKey == "msg_$localId") {
            playerController.stop()
        }
        viewModelScope.launch {
            messagingRepository.deleteMessageCompletely(localId, forEveryone = forEveryone)
        }
    }

    fun toggleMessageSelection(localId: Long) {
        val current = _uiState.value.selectedMessageIds
        val updated = if (localId in current) current - localId else current + localId
        _uiState.value = _uiState.value.copy(selectedMessageIds = updated)
    }

    fun selectAllMessages() {
        val allIds = _uiState.value.messages.mapTo(LinkedHashSet()) { it.localId }
        val updated = if (_uiState.value.selectedMessageIds.size == allIds.size && allIds.isNotEmpty()) {
            emptySet()
        } else {
            allIds
        }
        _uiState.value = _uiState.value.copy(selectedMessageIds = updated)
    }

    fun clearSelection() {
        if (_uiState.value.selectedMessageIds.isNotEmpty()) {
            _uiState.value = _uiState.value.copy(selectedMessageIds = emptySet())
        }
    }

    fun deleteSelectedMessages(forEveryone: Boolean) {
        val ids = _uiState.value.selectedMessageIds.toList()
        if (ids.isEmpty()) return
        val activeKey = playerController.state.value.activeKey
        if (ids.any { activeKey == "msg_$it" }) {
            playerController.stop()
        }
        val snapshotMessages = _uiState.value.messages
        _uiState.value = _uiState.value.copy(selectedMessageIds = emptySet())
        viewModelScope.launch {
            ids.forEach { localId ->
                val msg = snapshotMessages.firstOrNull { it.localId == localId }
                val allowEveryone = forEveryone && (msg?.direction == MessageEntity.DIR_OUTGOING)
                messagingRepository.deleteMessageCompletely(localId, forEveryone = allowEveryone)
            }
        }
    }

    fun saveMessageMediaToStorage(
        context: Context,
        message: MessageEntity,
        savedMessage: (String) -> String,
        failedMessage: String,
    ) {
        val path = message.localFilePath ?: return
        val file = File(path)
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                MediaStorageHelper.saveToDeviceStorage(
                    context = context,
                    sourceFile = file,
                    displayName = message.fileName ?: file.name,
                    mimeType = message.mimeType ?: if (message.kind == MessageEntity.KIND_VOICE) "audio/ogg" else null,
                )
            }
            res.onSuccess { location ->
                _uiState.value = _uiState.value.copy(infoMessage = savedMessage(location))
            }.onFailure {
                _uiState.value = _uiState.value.copy(errorMessage = failedMessage)
            }
        }
    }

    fun openMessageFile(
        context: Context,
        message: MessageEntity,
        forceChooserAllTypes: Boolean = false,
        failedMessage: String = "Could not open file.",
        missingMessage: String = "File is missing.",
    ) {
        val file = message.localFilePath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        if (file == null) {
            if (!message.blobId.isNullOrBlank()) {
                downloadBlob(
                    localId = message.localId,
                    autoPlayAfter = message.kind == MessageEntity.KIND_VOICE,
                    autoOpenContext = if (message.kind == MessageEntity.KIND_FILE) context else null,
                    autoOpenDisplayName = message.fileName,
                    autoOpenMimeType = message.mimeType,
                    forceChooserAllTypes = forceChooserAllTypes,
                    failedMessage = failedMessage,
                )
            } else {
                _uiState.value = _uiState.value.copy(errorMessage = missingMessage)
            }
            return
        }
        val res = MediaStorageHelper.openFileExternally(
            context = context,
            file = file,
            displayName = message.fileName ?: file.name,
            mimeType = message.mimeType,
            forceChooserAllTypes = forceChooserAllTypes,
        )
        res.onFailure {
            _uiState.value = _uiState.value.copy(errorMessage = failedMessage)
        }
    }

    fun shareMessageFile(
        context: Context,
        message: MessageEntity,
        failedMessage: String = "Could not share file.",
        missingMessage: String = "File is missing.",
    ) {
        val file = message.localFilePath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        if (file == null) {
            _uiState.value = _uiState.value.copy(errorMessage = missingMessage)
            return
        }
        val res = MediaStorageHelper.shareFileExternally(
            context = context,
            file = file,
            displayName = message.fileName ?: file.name,
            mimeType = message.mimeType ?: if (message.kind == MessageEntity.KIND_VOICE) "audio/ogg" else null,
        )
        res.onFailure {
            _uiState.value = _uiState.value.copy(errorMessage = failedMessage)
        }
    }

    fun startVoiceRecording(locked: Boolean = false) {
        playerController.pause()
        discardVoiceDraft()
        val ok = recorder.startRecording(locked = locked)
        if (!ok) {
            _uiState.value = _uiState.value.copy(errorMessage = "Could not start recording. Check microphone permission.")
        }
    }

    fun lockVoiceRecording() {
        recorder.lockRecording()
    }

    fun stopRecordingForPreview() {
        val clip = recorder.stopAndKeep()
        if (clip != null) {
            _uiState.value = _uiState.value.copy(voiceDraft = clip)
        }
    }

    fun stopAndSendRecording() {
        val peer = boundPeerCode ?: run {
            recorder.cancelRecording()
            return
        }
        val clip = recorder.stopAndKeep() ?: return
        _uiState.value = _uiState.value.copy(isSending = true, voiceDraft = null)
        viewModelScope.launch {
            val res = messagingRepository.sendVoiceMessage(peer, clip.file, clip.durationMs)
            clip.file.delete()
            if (res is SendMessageResult.Failed) {
                _uiState.value = _uiState.value.copy(
                    isSending = false,
                    errorMessage = FormatUtils.formatErrorFa(res.errorCode),
                )
            } else {
                _uiState.value = _uiState.value.copy(isSending = false)
            }
        }
    }

    fun cancelRecording() {
        recorder.cancelRecording()
    }

    fun toggleDraftPlayback() {
        val draft = _uiState.value.voiceDraft ?: return
        playerController.togglePlay(DRAFT_PLAY_KEY, draft.file)
    }

    fun discardVoiceDraft() {
        val currentDraft = _uiState.value.voiceDraft ?: return
        if (playerController.state.value.activeKey == DRAFT_PLAY_KEY) {
            playerController.stop()
        }
        currentDraft.file.delete()
        _uiState.value = _uiState.value.copy(voiceDraft = null)
    }

    fun sendVoiceDraft() {
        val peer = boundPeerCode ?: return
        val draft = _uiState.value.voiceDraft ?: return
        if (playerController.state.value.activeKey == DRAFT_PLAY_KEY) {
            playerController.stop()
        }
        _uiState.value = _uiState.value.copy(isSending = true, voiceDraft = null)

        viewModelScope.launch {
            val res = messagingRepository.sendVoiceMessage(peer, draft.file, draft.durationMs)
            draft.file.delete()
            if (res is SendMessageResult.Failed) {
                _uiState.value = _uiState.value.copy(
                    isSending = false,
                    errorMessage = FormatUtils.formatErrorFa(res.errorCode),
                )
            } else {
                _uiState.value = _uiState.value.copy(isSending = false)
            }
        }
    }

    fun playOrDownloadVoice(message: MessageEntity) {
        val localFile = message.localFilePath?.let { File(it) }
        if (localFile != null && localFile.exists() && localFile.length() > 0L) {
            playerController.togglePlay("msg_${message.localId}", localFile)
            return
        }
        downloadBlob(message.localId, autoPlayAfter = true)
    }

    fun downloadBlob(
        localId: Long,
        autoPlayAfter: Boolean = false,
        autoOpenContext: Context? = null,
        autoOpenDisplayName: String? = null,
        autoOpenMimeType: String? = null,
        forceChooserAllTypes: Boolean = false,
        failedMessage: String = "Could not open file.",
    ) {
        if (_uiState.value.downloadingMessageIds.contains(localId)) return
        _uiState.value = _uiState.value.copy(
            downloadingMessageIds = _uiState.value.downloadingMessageIds + localId,
        )
        viewModelScope.launch {
            when (val res = messagingRepository.downloadAndDecryptBlob(localId)) {
                is CryptoResult.Success -> {
                    when {
                        autoPlayAfter -> playerController.togglePlay("msg_$localId", res.value)
                        autoOpenContext != null -> {
                            MediaStorageHelper.openFileExternally(
                                context = autoOpenContext,
                                file = res.value,
                                displayName = autoOpenDisplayName ?: res.value.name,
                                mimeType = autoOpenMimeType,
                                forceChooserAllTypes = forceChooserAllTypes,
                            ).onFailure {
                                _uiState.value = _uiState.value.copy(errorMessage = failedMessage)
                            }
                        }
                    }
                }
                is CryptoResult.Failure -> {
                    _uiState.value = _uiState.value.copy(
                        errorMessage = FormatUtils.formatErrorFa(res.reason),
                    )
                }
            }
            _uiState.value = _uiState.value.copy(
                downloadingMessageIds = _uiState.value.downloadingMessageIds - localId,
            )
        }
    }

    fun seekVoice(key: String, positionMs: Long) {
        playerController.seekTo(key, positionMs)
    }

    fun cyclePlaybackSpeed() {
        playerController.cycleSpeed()
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    fun clearInfo() {
        _uiState.value = _uiState.value.copy(infoMessage = null)
    }

    override fun onCleared() {
        boundPeerCode?.let { code ->
            if (messagingRepository.activeChatPeer == code) {
                messagingRepository.activeChatPeer = null
            }
        }
        recorder.cancelRecording()
        super.onCleared()
    }

    companion object {
        const val DRAFT_PLAY_KEY = "voice_draft_preview"
    }
}
