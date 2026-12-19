// app/src/main/java/com/example/ui/home/HomeViewModel.kt
package com.example.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.data.db.CallLogEntity
import com.example.core.data.db.ContactEntity
import com.example.core.data.db.ContactRequestEntity
import com.example.core.data.db.MessageEntity
import com.example.core.data.repository.CallHistoryRepository
import com.example.core.data.repository.ContactsRepository
import com.example.core.data.repository.IdentityRepository
import com.example.core.data.repository.MessagingRepository
import com.example.core.model.UserCode
import com.example.core.network.ApiResult
import com.example.core.service.WebSocketSession
import com.example.core.service.WsConnectionState
import com.example.core.util.FormatUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val myCode: String = "",
    val wsState: WsConnectionState = WsConnectionState.Disconnected,
    val contacts: List<ContactEntity> = emptyList(),
    val blockedContacts: List<ContactEntity> = emptyList(),
    val incomingRequests: List<ContactRequestEntity> = emptyList(),
    val outgoingRequests: List<ContactRequestEntity> = emptyList(),
    val lastMessagesByPeer: Map<String, MessageEntity> = emptyMap(),
    val unreadCountsByPeer: Map<String, Int> = emptyMap(),
    val totalUnreadCount: Int = 0,
    val recentCalls: List<CallLogEntity> = emptyList(),
    val pendingOutboxCount: Int = 0,
    val isRefreshing: Boolean = false,
    val statusBanner: String? = null,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val identityRepository: IdentityRepository,
    private val contactsRepository: ContactsRepository,
    private val messagingRepository: MessagingRepository,
    private val callHistoryRepository: CallHistoryRepository,
    private val wsSession: WebSocketSession,
) : ViewModel() {

    private val _isRefreshing = MutableStateFlow(false)
    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    val uiState: StateFlow<HomeUiState> = combine(
        identityRepository.identityFlow,
        wsSession.connectionState,
        contactsRepository.observeAcceptedContacts(),
        contactsRepository.observeBlockedContacts(),
        contactsRepository.observeIncomingRequests(),
        contactsRepository.observeOutgoingRequests(),
        messagingRepository.observeLastMessagesPerPeer(),
        messagingRepository.observeUnreadCountsPerPeer(),
        callHistoryRepository.observeAllCalls(),
        messagingRepository.observePendingOutboxCount(),
        _isRefreshing,
        _statusBanner,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val identity = values[0] as? com.example.core.crypto.StoredIdentity
        val ws = values[1] as WsConnectionState
        @Suppress("UNCHECKED_CAST")
        val contacts = values[2] as List<ContactEntity>
        @Suppress("UNCHECKED_CAST")
        val blocked = values[3] as List<ContactEntity>
        @Suppress("UNCHECKED_CAST")
        val incoming = values[4] as List<ContactRequestEntity>
        @Suppress("UNCHECKED_CAST")
        val outgoing = values[5] as List<ContactRequestEntity>
        @Suppress("UNCHECKED_CAST")
        val lastMsgs = values[6] as List<MessageEntity>
        @Suppress("UNCHECKED_CAST")
        val unreadMap = values[7] as Map<String, Int>
        @Suppress("UNCHECKED_CAST")
        val calls = values[8] as List<CallLogEntity>
        val pendingCount = values[9] as Int
        val refreshing = values[10] as Boolean
        val banner = values[11] as String?

        HomeUiState(
            myCode = identity?.code.orEmpty(),
            wsState = ws,
            contacts = contacts,
            blockedContacts = blocked,
            incomingRequests = incoming,
            outgoingRequests = outgoing,
            lastMessagesByPeer = lastMsgs.associateBy { it.peerCode },
            unreadCountsByPeer = unreadMap,
            totalUnreadCount = unreadMap.values.sum(),
            recentCalls = calls.take(30),
            pendingOutboxCount = pendingCount,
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
    }

    fun refreshContacts() {
        viewModelScope.launch {
            _isRefreshing.value = true
            when (val res = contactsRepository.refreshContactsAndRequests()) {
                is ApiResult.Success -> Unit
                is ApiResult.HttpError -> _statusBanner.value = FormatUtils.formatErrorFa(res.errorCode)
                is ApiResult.NetworkError -> _statusBanner.value = "خطا در به‌روزرسانی لیست مخاطبین"
            }
            _isRefreshing.value = false
        }
    }

    fun sendContactRequest(rawCode: String) {
        val code = UserCode.normalize(rawCode)
        if (!UserCode.isValid(code)) {
            _statusBanner.value = "کد واردشده باید دقیقاً ۵ کاراکتر از حروف و اعداد مجاز باشد."
            return
        }
        if (code == identityRepository.currentIdentity()?.code) {
            _statusBanner.value = "نمی‌توانید کد خودتان را به مخاطبین اضافه کنید."
            return
        }
        viewModelScope.launch {
            when (val res = contactsRepository.sendContactRequest(code)) {
                is ApiResult.Success -> {
                    _statusBanner.value = if (res.data.status == "already_contacts") {
                        "این کاربر از قبل در لیست مخاطبین شما است."
                    } else {
                        "درخواست مخاطب برای $code ارسال شد."
                    }
                }
                is ApiResult.HttpError -> _statusBanner.value = FormatUtils.formatErrorFa(res.errorCode)
                is ApiResult.NetworkError -> _statusBanner.value = "ارسال درخواست ناموفق بود. اینترنت را بررسی کنید."
            }
        }
    }

    fun acceptRequest(code: String) {
        viewModelScope.launch {
            when (val res = contactsRepository.acceptContactRequest(code)) {
                is ApiResult.Success -> _statusBanner.value = "مخاطب $code تأیید و اضافه شد."
                is ApiResult.HttpError -> _statusBanner.value = FormatUtils.formatErrorFa(res.errorCode)
                is ApiResult.NetworkError -> _statusBanner.value = "خطای شبکه هنگام قبول درخواست."
            }
        }
    }

    fun rejectRequest(code: String) {
        viewModelScope.launch {
            when (val res = contactsRepository.rejectContactRequest(code)) {
                is ApiResult.Success -> _statusBanner.value = "درخواست $code رد شد."
                is ApiResult.HttpError -> _statusBanner.value = FormatUtils.formatErrorFa(res.errorCode)
                is ApiResult.NetworkError -> _statusBanner.value = "خطای شبکه هنگام رد درخواست."
            }
        }
    }

    fun setLocalAlias(code: String, alias: String) {
        viewModelScope.launch {
            contactsRepository.setLocalAlias(code, alias)
            _statusBanner.value = "نام محلی مخاطب ذخیره شد (فقط روی این گوشی)."
        }
    }

    fun deleteContact(code: String) {
        viewModelScope.launch {
            when (val res = contactsRepository.deleteContact(code)) {
                is ApiResult.Success -> _statusBanner.value = "مخاطب $code حذف شد."
                is ApiResult.HttpError -> _statusBanner.value = FormatUtils.formatErrorFa(res.errorCode)
                is ApiResult.NetworkError -> _statusBanner.value = "خطای شبکه هنگام حذف مخاطب."
            }
        }
    }

    fun blockContact(code: String) {
        viewModelScope.launch {
            when (val res = contactsRepository.blockContact(code)) {
                is ApiResult.Success -> _statusBanner.value = "کاربر $code مسدود شد."
                is ApiResult.HttpError -> _statusBanner.value = FormatUtils.formatErrorFa(res.errorCode)
                is ApiResult.NetworkError -> _statusBanner.value = "خطای شبکه هنگام مسدودسازی."
            }
        }
    }

    fun unblockContact(code: String) {
        viewModelScope.launch {
            when (val res = contactsRepository.unblockContact(code)) {
                is ApiResult.Success -> _statusBanner.value = "مسدودیت کاربر $code برداشته شد."
                is ApiResult.HttpError -> _statusBanner.value = FormatUtils.formatErrorFa(res.errorCode)
                is ApiResult.NetworkError -> _statusBanner.value = "خطای شبکه هنگام رفع مسدودیت."
            }
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }
}
