// app/src/main/java/com/example/ui/home/HomeViewModel.kt
package com.example.ui.home

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.crypto.StoredIdentity
import com.example.core.data.db.CallLogEntity
import com.example.core.data.db.ContactEntity
import com.example.core.data.db.ContactRequestEntity
import com.example.core.data.db.GroupEntity
import com.example.core.data.db.MessageEntity
import com.example.core.data.db.StoryEntity
import com.example.core.data.prefs.AppPreferences
import com.example.core.data.prefs.AppSettings
import com.example.core.data.repository.CallHistoryRepository
import com.example.core.data.repository.ContactsRepository
import com.example.core.data.repository.IdentityRepository
import com.example.core.data.repository.MessagingRepository
import com.example.core.data.repository.SocialRepository
import com.example.core.model.UserCode
import com.example.core.network.ApiResult
import com.example.core.service.WebSocketSession
import com.example.core.service.WsConnectionState
import com.example.core.util.AvatarStorageHelper
import com.example.core.util.FormatUtils
import com.example.core.util.MediaStorageHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

data class HomeUiState(
    val myCode: String = "",
    val myFirstName: String = "",
    val myLastName: String = "",
    val myBio: String = "",
    val myDisplayName: String = "",
    val myAvatarPath: String = "",
    val wsState: WsConnectionState = WsConnectionState.Disconnected,
    val contacts: List<ContactEntity> = emptyList(),
    val blockedContacts: List<ContactEntity> = emptyList(),
    val incomingRequests: List<ContactRequestEntity> = emptyList(),
    val outgoingRequests: List<ContactRequestEntity> = emptyList(),
    val lastMessagesByPeer: Map<String, MessageEntity> = emptyMap(),
    val unreadCountsByPeer: Map<String, Int> = emptyMap(),
    val totalUnreadCount: Int = 0,
    val groups: List<GroupEntity> = emptyList(),
    val activeStories: List<StoryEntity> = emptyList(),
    val totalGroupUnread: Int = 0,
    val recentCalls: List<CallLogEntity> = emptyList(),
    val pendingOutboxCount: Int = 0,
    val isRefreshing: Boolean = false,
    val statusBanner: String? = null,
)

private data class HomeCoreData(
    val identity: StoredIdentity?,
    val ws: WsConnectionState,
    val contacts: List<ContactEntity>,
    val blocked: List<ContactEntity>,
    val incoming: List<ContactRequestEntity>,
    val outgoing: List<ContactRequestEntity>,
)

private data class HomeSocialData(
    val lastMsgs: List<MessageEntity>,
    val unreadMap: Map<String, Int>,
    val groups: List<GroupEntity>,
    val stories: List<StoryEntity>,
    val calls: List<CallLogEntity>,
    val pendingCount: Int,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val identityRepository: IdentityRepository,
    private val contactsRepository: ContactsRepository,
    private val messagingRepository: MessagingRepository,
    private val socialRepository: SocialRepository,
    private val callHistoryRepository: CallHistoryRepository,
    private val wsSession: WebSocketSession,
    private val appPreferences: AppPreferences,
) : ViewModel() {

    private val _isRefreshing = MutableStateFlow(false)
    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val coreFlow = combine(
        identityRepository.identityFlow,
        wsSession.connectionState,
        contactsRepository.observeAcceptedContacts(),
        contactsRepository.observeBlockedContacts(),
        contactsRepository.observeIncomingRequests(),
        contactsRepository.observeOutgoingRequests(),
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        HomeCoreData(
            identity = values[0] as? StoredIdentity,
            ws = values[1] as WsConnectionState,
            contacts = values[2] as List<ContactEntity>,
            blocked = values[3] as List<ContactEntity>,
            incoming = values[4] as List<ContactRequestEntity>,
            outgoing = values[5] as List<ContactRequestEntity>,
        )
    }

    private val socialFlow = combine(
        messagingRepository.observeLastMessagesPerPeer(),
        messagingRepository.observeUnreadCountsPerPeer(),
        socialRepository.observeGroups(),
        socialRepository.observeActiveStories(),
        callHistoryRepository.observeAllCalls(),
        messagingRepository.observePendingOutboxCount(),
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        HomeSocialData(
            lastMsgs = values[0] as List<MessageEntity>,
            unreadMap = values[1] as Map<String, Int>,
            groups = values[2] as List<GroupEntity>,
            stories = values[3] as List<StoryEntity>,
            calls = values[4] as List<CallLogEntity>,
            pendingCount = values[5] as Int,
        )
    }

    val uiState: StateFlow<HomeUiState> = combine(
        coreFlow,
        socialFlow,
        appPreferences.settingsFlow,
        _isRefreshing,
        _statusBanner,
    ) { core, social, settings: AppSettings, refreshing, banner ->
        HomeUiState(
            myCode = core.identity?.code.orEmpty(),
            myFirstName = settings.firstName,
            myLastName = settings.lastName,
            myBio = settings.bio,
            myDisplayName = settings.fullName,
            myAvatarPath = settings.avatarPath,
            wsState = core.ws,
            contacts = core.contacts,
            blockedContacts = core.blocked,
            incomingRequests = core.incoming,
            outgoingRequests = core.outgoing,
            lastMessagesByPeer = social.lastMsgs.associateBy { it.peerCode },
            unreadCountsByPeer = social.unreadMap,
            totalUnreadCount = social.unreadMap.values.sum(),
            groups = social.groups,
            activeStories = social.stories,
            totalGroupUnread = social.groups.sumOf { it.unreadCount },
            recentCalls = social.calls.take(30),
            pendingOutboxCount = social.pendingCount,
            isRefreshing = refreshing,
            statusBanner = banner,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(myCode = identityRepository.currentIdentity()?.code.orEmpty()),
    )

    init {
        refreshContacts()
        purgeExpiredStories()
    }

    fun refreshContacts() {
        viewModelScope.launch {
            _isRefreshing.value = true
            when (val res = contactsRepository.refreshContactsAndRequests()) {
                is ApiResult.Success -> Unit
                is ApiResult.HttpError -> _statusBanner.value = FormatUtils.formatErrorFa(res.errorCode)
                is ApiResult.NetworkError -> _statusBanner.value = "Could not refresh contacts."
            }
            _isRefreshing.value = false
        }
    }

    fun purgeExpiredStories() {
        viewModelScope.launch { socialRepository.purgeExpiredStories() }
    }

    fun createGroupOrChannel(
        name: String,
        description: String,
        isChannel: Boolean,
        selectedMemberCodes: List<String>,
        onCreated: (String) -> Unit,
    ) {
        viewModelScope.launch {
            val res = socialRepository.createGroupOrChannel(name, description, isChannel, selectedMemberCodes)
            res.onSuccess { group -> onCreated(group.groupId) }
                .onFailure { err -> _statusBanner.value = err.message ?: "create_group_failed" }
        }
    }

    fun postTextStory(text: String, bgColorHex: String) {
        viewModelScope.launch {
            val res = socialRepository.postTextStory(text, bgColorHex)
            res.onFailure { _statusBanner.value = it.message ?: "post_story_failed" }
        }
    }

    fun postPhotoStory(uri: Uri, caption: String?) {
        viewModelScope.launch {
            val res = socialRepository.postPhotoStory(uri, caption)
            res.onFailure { _statusBanner.value = it.message ?: "post_story_failed" }
        }
    }

    fun markStoryViewed(storyId: String) {
        viewModelScope.launch { socialRepository.markStoryViewed(storyId) }
    }

    fun deleteStory(storyId: String) {
        viewModelScope.launch { socialRepository.deleteStoryCompletely(storyId, notifyContacts = true) }
    }

    fun saveStoryPhotoToStorage(
        context: Context,
        story: StoryEntity,
        savedMessage: (String) -> String,
        failedMessage: String,
    ) {
        val path = story.localFilePath ?: return
        val file = File(path)
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                MediaStorageHelper.saveToDeviceStorage(
                    context = context,
                    sourceFile = file,
                    displayName = "story_${story.storyId}.jpg",
                    mimeType = story.mimeType ?: "image/jpeg",
                )
            }
            res.onSuccess { _statusBanner.value = savedMessage(it) }
                .onFailure { _statusBanner.value = failedMessage }
        }
    }

    fun sendContactRequest(rawCode: String) {
        val code = UserCode.normalize(rawCode)
        if (!UserCode.isValid(code)) {
            _statusBanner.value = "ID must be 5 valid characters."
            return
        }
        if (code == identityRepository.currentIdentity()?.code) {
            _statusBanner.value = "You cannot add your own ID."
            return
        }
        viewModelScope.launch {
            when (val res = contactsRepository.sendContactRequest(code)) {
                is ApiResult.Success -> {
                    _statusBanner.value = if (res.data.status == "already_contacts") {
                        "Already in your contacts."
                    } else {
                        "Request sent to $code."
                    }
                }
                is ApiResult.HttpError -> _statusBanner.value = FormatUtils.formatErrorFa(res.errorCode)
                is ApiResult.NetworkError -> _statusBanner.value = "Failed to send request. Check connection."
            }
        }
    }

    fun acceptRequest(code: String) {
        viewModelScope.launch {
            when (val res = contactsRepository.acceptContactRequest(code)) {
                is ApiResult.Success -> {
                    messagingRepository.shareMyProfileWithPeer(code)
                    _statusBanner.value = "$code added to contacts."
                }
                is ApiResult.HttpError -> _statusBanner.value = FormatUtils.formatErrorFa(res.errorCode)
                is ApiResult.NetworkError -> _statusBanner.value = "Network error while accepting."
            }
        }
    }

    fun rejectRequest(code: String) {
        viewModelScope.launch {
            when (val res = contactsRepository.rejectContactRequest(code)) {
                is ApiResult.Success -> _statusBanner.value = "Request from $code declined."
                is ApiResult.HttpError -> _statusBanner.value = FormatUtils.formatErrorFa(res.errorCode)
                is ApiResult.NetworkError -> _statusBanner.value = "Network error while declining."
            }
        }
    }

    fun setLocalAlias(code: String, alias: String) {
        viewModelScope.launch {
            contactsRepository.setLocalAlias(code, alias)
            _statusBanner.value = "Local name saved on this device."
        }
    }

    fun deleteContact(code: String) {
        viewModelScope.launch {
            when (val res = contactsRepository.deleteContact(code)) {
                is ApiResult.Success -> _statusBanner.value = "$code removed."
                is ApiResult.HttpError -> _statusBanner.value = FormatUtils.formatErrorFa(res.errorCode)
                is ApiResult.NetworkError -> _statusBanner.value = "Network error while removing contact."
            }
        }
    }

    fun blockContact(code: String) {
        viewModelScope.launch {
            when (val res = contactsRepository.blockContact(code)) {
                is ApiResult.Success -> _statusBanner.value = "$code blocked."
                is ApiResult.HttpError -> _statusBanner.value = FormatUtils.formatErrorFa(res.errorCode)
                is ApiResult.NetworkError -> _statusBanner.value = "Network error while blocking."
            }
        }
    }

    fun unblockContact(code: String) {
        viewModelScope.launch {
            when (val res = contactsRepository.unblockContact(code)) {
                is ApiResult.Success -> _statusBanner.value = "$code unblocked."
                is ApiResult.HttpError -> _statusBanner.value = FormatUtils.formatErrorFa(res.errorCode)
                is ApiResult.NetworkError -> _statusBanner.value = "Network error while unblocking."
            }
        }
    }

    fun saveMyProfile(firstName: String, lastName: String, bio: String, savedMessage: String) {
        viewModelScope.launch {
            appPreferences.updateProfile(firstName, lastName, bio)
            messagingRepository.broadcastMyProfileToAllContacts()
            _statusBanner.value = savedMessage
        }
    }

    fun setMyAvatar(uri: Uri, updatedMessage: String, failedMessage: String) {
        viewModelScope.launch {
            val savedFile = withContext(Dispatchers.IO) {
                AvatarStorageHelper.saveAvatarFromUri(
                    context = context,
                    uri = uri,
                    prefix = AvatarStorageHelper.myAvatarPrefix(),
                ).getOrNull()
            }
            if (savedFile == null) {
                _statusBanner.value = failedMessage
                return@launch
            }
            val oldPath = runCatching { appPreferences.settingsFlow.first().avatarPath }.getOrNull()
            appPreferences.setAvatarPath(savedFile.absolutePath)
            if (!oldPath.isNullOrBlank() && oldPath != savedFile.absolutePath) {
                withContext(Dispatchers.IO) { AvatarStorageHelper.deleteAvatar(oldPath) }
            }
            messagingRepository.broadcastMyProfileToAllContacts()
            _statusBanner.value = updatedMessage
        }
    }

    fun removeMyAvatar(removedMessage: String) {
        viewModelScope.launch {
            val oldPath = runCatching { appPreferences.settingsFlow.first().avatarPath }.getOrNull()
            appPreferences.setAvatarPath("")
            if (!oldPath.isNullOrBlank()) {
                withContext(Dispatchers.IO) { AvatarStorageHelper.deleteAvatar(oldPath) }
            }
            messagingRepository.broadcastMyProfileToAllContacts(avatarRemoved = true)
            _statusBanner.value = removedMessage
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }
}
