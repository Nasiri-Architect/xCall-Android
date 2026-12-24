// app/src/main/java/com/example/ui/social/GroupViewModel.kt
package com.example.ui.social

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.audio.OggOpusRecorder
import com.example.core.audio.RecordedVoiceClip
import com.example.core.audio.RecorderState
import com.example.core.audio.VoicePlaybackState
import com.example.core.audio.VoicePlayerController
import com.example.core.crypto.SecureIdentityStore
import com.example.core.data.db.ContactEntity
import com.example.core.data.db.GroupEntity
import com.example.core.data.db.GroupMessageEntity
import com.example.core.data.db.MessageEntity
import com.example.core.data.repository.ContactsRepository
import com.example.core.data.repository.SocialRepository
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

data class GroupChatUiState(
    val groupId: String = "",
    val myCode: String = "",
    val group: GroupEntity? = null,
    val messages: List<GroupMessageEntity> = emptyList(),
    val contacts: List<ContactEntity> = emptyList(),
    val inputText: String = "",
    val isSending: Boolean = false,
    val downloadingIds: Set<Long> = emptySet(),
    val voiceDraft: RecordedVoiceClip? = null,
    val selectedMessageIds: Set<Long> = emptySet(),
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val groupDeleted: Boolean = false,
)

@HiltViewModel
class GroupViewModel @Inject constructor(
    private val socialRepository: SocialRepository,
    private val contactsRepository: ContactsRepository,
    private val identityStore: SecureIdentityStore,
    private val recorder: OggOpusRecorder,
    private val playerController: VoicePlayerController,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        GroupChatUiState(myCode = identityStore.currentIdentity()?.code.orEmpty()),
    )
    val uiState: StateFlow<GroupChatUiState> = _uiState.asStateFlow()

    val recorderState: StateFlow<RecorderState> = recorder.state
    val playbackState: StateFlow<VoicePlaybackState> = playerController.state
    val uploadProgress: StateFlow<Map<Long, Float>> = socialRepository.uploadProgressByLocalId

    private var boundGroupId: String? = null

    fun bindGroup(groupId: String) {
        if (boundGroupId == groupId) {
            viewModelScope.launch { socialRepository.markGroupRead(groupId) }
            return
        }
        boundGroupId = groupId
        _uiState.value = _uiState.value.copy(
            groupId = groupId,
            myCode = identityStore.currentIdentity()?.code.orEmpty(),
        )

        socialRepository.observeGroup(groupId)
            .onEach { group ->
                _uiState.value = _uiState.value.copy(group = group)
            }
            .launchIn(viewModelScope)

        socialRepository.observeGroupMessages(groupId)
            .onEach { list ->
                val validIds = list.mapTo(HashSet()) { it.localId }
                val prunedSelection = _uiState.value.selectedMessageIds.filterTo(HashSet()) { it in validIds }
                _uiState.value = _uiState.value.copy(
                    messages = list,
                    selectedMessageIds = prunedSelection,
                )
            }
            .launchIn(viewModelScope)

        contactsRepository.observeAcceptedContacts()
            .onEach { contacts ->
                _uiState.value = _uiState.value.copy(contacts = contacts)
            }
            .launchIn(viewModelScope)

        viewModelScope.launch { socialRepository.markGroupRead(groupId) }
    }

    fun onInputChanged(value: String) {
        _uiState.value = _uiState.value.copy(inputText = value)
    }

    fun sendText() {
        val groupId = boundGroupId ?: return
        val text = _uiState.value.inputText.trim()
        if (text.isEmpty()) return
        _uiState.value = _uiState.value.copy(inputText = "", isSending = true)
        viewModelScope.launch {
            val res = socialRepository.sendGroupText(groupId, text)
            _uiState.value = _uiState.value.copy(
                isSending = false,
                errorMessage = res.exceptionOrNull()?.message,
            )
        }
    }

    fun sendMediaUri(uri: Uri) {
        val groupId = boundGroupId ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSending = true)
            val res = socialRepository.sendGroupMediaFromUri(groupId, uri)
            _uiState.value = _uiState.value.copy(
                isSending = false,
                errorMessage = res.exceptionOrNull()?.message,
            )
        }
    }

    fun startVoiceRecording(locked: Boolean = false) {
        playerController.pause()
        discardVoiceDraft()
        if (!recorder.startRecording(locked = locked)) {
            _uiState.value = _uiState.value.copy(errorMessage = "Could not start recording.")
        }
    }

    fun lockVoiceRecording() {
        recorder.lockRecording()
    }

    fun stopRecordingForPreview() {
        val clip = recorder.stopAndKeep() ?: return
        _uiState.value = _uiState.value.copy(voiceDraft = clip)
    }

    fun stopAndSendRecording() {
        val groupId = boundGroupId ?: run {
            recorder.cancelRecording()
            return
        }
        val clip = recorder.stopAndKeep() ?: return
        _uiState.value = _uiState.value.copy(isSending = true, voiceDraft = null)
        viewModelScope.launch {
            val res = socialRepository.sendGroupVoice(groupId, clip.file, clip.durationMs)
            clip.file.delete()
            _uiState.value = _uiState.value.copy(
                isSending = false,
                errorMessage = res.exceptionOrNull()?.message,
            )
        }
    }

    fun cancelRecording() {
        recorder.cancelRecording()
    }

    fun toggleDraftPlayback() {
        val draft = _uiState.value.voiceDraft ?: return
        playerController.togglePlay(DRAFT_KEY, draft.file)
    }

    fun discardVoiceDraft() {
        val draft = _uiState.value.voiceDraft ?: return
        if (playerController.state.value.activeKey == DRAFT_KEY) {
            playerController.stop()
        }
        draft.file.delete()
        _uiState.value = _uiState.value.copy(voiceDraft = null)
    }

    fun sendVoiceDraft() {
        val groupId = boundGroupId ?: return
        val draft = _uiState.value.voiceDraft ?: return
        if (playerController.state.value.activeKey == DRAFT_KEY) {
            playerController.stop()
        }
        _uiState.value = _uiState.value.copy(isSending = true, voiceDraft = null)
        viewModelScope.launch {
            val res = socialRepository.sendGroupVoice(groupId, draft.file, draft.durationMs)
            draft.file.delete()
            _uiState.value = _uiState.value.copy(
                isSending = false,
                errorMessage = res.exceptionOrNull()?.message,
            )
        }
    }

    fun playOrDownloadVoice(message: GroupMessageEntity) {
        val file = message.localFilePath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        if (file != null) {
            playerController.togglePlay("gmsg_${message.localId}", file)
            return
        }
        downloadMedia(message.localId, autoPlay = true)
    }

    fun downloadMedia(
        localId: Long,
        autoPlay: Boolean = false,
        autoOpenContext: Context? = null,
        autoOpenDisplayName: String? = null,
        autoOpenMimeType: String? = null,
        forceChooserAllTypes: Boolean = false,
        failedMessage: String = "Could not open file.",
    ) {
        if (_uiState.value.downloadingIds.contains(localId)) return
        _uiState.value = _uiState.value.copy(downloadingIds = _uiState.value.downloadingIds + localId)
        viewModelScope.launch {
            val res = socialRepository.downloadGroupMessageMedia(localId)
            res.onSuccess { file ->
                when {
                    autoPlay -> playerController.togglePlay("gmsg_$localId", file)
                    autoOpenContext != null -> {
                        MediaStorageHelper.openFileExternally(
                            context = autoOpenContext,
                            file = file,
                            displayName = autoOpenDisplayName ?: file.name,
                            mimeType = autoOpenMimeType,
                            forceChooserAllTypes = forceChooserAllTypes,
                        ).onFailure {
                            _uiState.value = _uiState.value.copy(errorMessage = failedMessage)
                        }
                    }
                }
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(errorMessage = err.message)
            }
            _uiState.value = _uiState.value.copy(downloadingIds = _uiState.value.downloadingIds - localId)
        }
    }

    fun editMessage(localId: Long, newText: String) {
        viewModelScope.launch {
            val res = socialRepository.editGroupMessage(localId, newText)
            if (res.isFailure) {
                _uiState.value = _uiState.value.copy(errorMessage = res.exceptionOrNull()?.message)
            }
        }
    }

    fun deleteMessage(localId: Long, forEveryone: Boolean) {
        if (playerController.state.value.activeKey == "gmsg_$localId") {
            playerController.stop()
        }
        viewModelScope.launch {
            socialRepository.deleteGroupMessageCompletely(localId, forEveryone)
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
        if (ids.any { activeKey == "gmsg_$it" }) {
            playerController.stop()
        }
        val snapshotMessages = _uiState.value.messages
        _uiState.value = _uiState.value.copy(selectedMessageIds = emptySet())
        viewModelScope.launch {
            ids.forEach { localId ->
                val msg = snapshotMessages.firstOrNull { it.localId == localId }
                val allowEveryone = forEveryone && (msg?.isOutgoing == true)
                socialRepository.deleteGroupMessageCompletely(localId, allowEveryone)
            }
        }
    }

    fun addMembers(codes: List<String>) {
        val groupId = boundGroupId ?: return
        if (codes.isEmpty()) return
        viewModelScope.launch {
            val res = socialRepository.addMembersToGroup(groupId, codes)
            if (res.isFailure) {
                _uiState.value = _uiState.value.copy(errorMessage = res.exceptionOrNull()?.message)
            }
        }
    }

    fun deleteGroup() {
        val groupId = boundGroupId ?: return
        viewModelScope.launch {
            socialRepository.deleteGroupCompletely(groupId)
            _uiState.value = _uiState.value.copy(groupDeleted = true)
        }
    }

    fun saveMediaToStorage(
        context: Context,
        message: GroupMessageEntity,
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
        message: GroupMessageEntity,
        forceChooserAllTypes: Boolean = false,
        failedMessage: String = "Could not open file.",
        missingMessage: String = "File is missing.",
    ) {
        val file = message.localFilePath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        if (file == null) {
            if (!message.blobId.isNullOrBlank()) {
                downloadMedia(
                    localId = message.localId,
                    autoPlay = message.kind == MessageEntity.KIND_VOICE,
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
        MediaStorageHelper.openFileExternally(
            context = context,
            file = file,
            displayName = message.fileName ?: file.name,
            mimeType = message.mimeType,
            forceChooserAllTypes = forceChooserAllTypes,
        ).onFailure {
            _uiState.value = _uiState.value.copy(errorMessage = failedMessage)
        }
    }

    fun shareMessageFile(
        context: Context,
        message: GroupMessageEntity,
        failedMessage: String = "Could not share file.",
        missingMessage: String = "File is missing.",
    ) {
        val file = message.localFilePath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        if (file == null) {
            _uiState.value = _uiState.value.copy(errorMessage = missingMessage)
            return
        }
        MediaStorageHelper.shareFileExternally(
            context = context,
            file = file,
            displayName = message.fileName ?: file.name,
            mimeType = message.mimeType ?: if (message.kind == MessageEntity.KIND_VOICE) "audio/ogg" else null,
        ).onFailure {
            _uiState.value = _uiState.value.copy(errorMessage = failedMessage)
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
        recorder.cancelRecording()
        super.onCleared()
    }

    companion object {
        const val DRAFT_KEY = "group_voice_draft"
    }
}
