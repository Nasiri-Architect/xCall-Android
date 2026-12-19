// app/src/main/java/com/example/ui/voicemail/VoicemailViewModel.kt
package com.example.ui.voicemail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.audio.VoicePlaybackState
import com.example.core.audio.VoicePlayerController
import com.example.core.crypto.CryptoResult
import com.example.core.data.db.CallLogEntity
import com.example.core.data.db.ContactEntity
import com.example.core.data.db.MessageEntity
import com.example.core.data.repository.CallHistoryRepository
import com.example.core.data.repository.ContactsRepository
import com.example.core.data.repository.MessagingRepository
import com.example.core.util.FormatUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

sealed interface VoicemailItem {
    val key: String
    val timestamp: Long
    val peerCode: String

    data class VoiceMessage(
        val message: MessageEntity,
        val displayName: String,
    ) : VoicemailItem {
        override val key: String = "v_${message.localId}"
        override val timestamp: Long = message.timestamp
        override val peerCode: String = message.peerCode
    }

    data class MissedCall(
        val callLog: CallLogEntity,
        val displayName: String,
    ) : VoicemailItem {
        override val key: String = "m_${callLog.callId}"
        override val timestamp: Long = callLog.timestamp
        override val peerCode: String = callLog.peerCode
    }
}

@HiltViewModel
class VoicemailViewModel @Inject constructor(
    private val messagingRepository: MessagingRepository,
    private val callHistoryRepository: CallHistoryRepository,
    contactsRepository: ContactsRepository,
    private val playerController: VoicePlayerController,
) : ViewModel() {

    val playbackState: StateFlow<VoicePlaybackState> = playerController.state

    private val _downloadingIds = MutableStateFlow<Set<Long>>(emptySet())
    val downloadingIds: StateFlow<Set<Long>> = _downloadingIds.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    val items: StateFlow<List<VoicemailItem>> = combine(
        messagingRepository.observeVoiceMessages(),
        callHistoryRepository.observeMissedCalls(),
        contactsRepository.observeAllContacts(),
    ) { voiceMsgs, missedCalls, allContacts ->
        val nameMap = allContacts.associateBy(ContactEntity::code)
        val voices = voiceMsgs.map {
            VoicemailItem.VoiceMessage(it, nameMap[it.peerCode]?.displayName ?: it.peerCode)
        }
        val missed = missedCalls.map {
            VoicemailItem.MissedCall(it, nameMap[it.peerCode]?.displayName ?: it.peerCode)
        }
        (voices + missed).sortedByDescending { it.timestamp }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    init {
        viewModelScope.launch {
            callHistoryRepository.markAllRead()
        }
    }

    fun playOrDownload(message: MessageEntity) {
        val localFile = message.localFilePath?.let { File(it) }
        if (localFile != null && localFile.exists() && localFile.length() > 0L) {
            playerController.togglePlay("vm_${message.localId}", localFile)
            return
        }
        if (_downloadingIds.value.contains(message.localId)) return
        _downloadingIds.value = _downloadingIds.value + message.localId
        viewModelScope.launch {
            when (val res = messagingRepository.downloadAndDecryptBlob(message.localId)) {
                is CryptoResult.Success -> playerController.togglePlay("vm_${message.localId}", res.value)
                is CryptoResult.Failure -> _error.value = FormatUtils.formatErrorFa(res.reason)
            }
            _downloadingIds.value = _downloadingIds.value - message.localId
        }
    }

    fun seekTo(key: String, posMs: Long) {
        playerController.seekTo(key, posMs)
    }

    fun cycleSpeed() {
        playerController.cycleSpeed()
    }

    fun clearError() {
        _error.value = null
    }
}
