// app/src/main/java/com/example/core/service/RelayWebSocketManager.kt
package com.example.core.service

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.PowerManager
import com.example.core.call.CallSessionManager
import com.example.core.crypto.SecureIdentityStore
import com.example.core.data.db.MessageEntity
import com.example.core.data.prefs.AppLanguage
import com.example.core.data.prefs.AppPreferences
import com.example.core.data.repository.CallHistoryRepository
import com.example.core.data.repository.ContactsRepository
import com.example.core.data.repository.IncomingMessageOutcome
import com.example.core.data.repository.MessagingRepository
import com.example.core.data.repository.SocialRepository
import com.example.core.model.UserCode
import com.example.core.model.WsClientFrame
import com.example.core.model.WsFrameCodec
import com.example.core.model.WsServerFrame
import com.example.core.network.ServerUrlValidator
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import kotlin.math.min
import kotlin.random.Random

/**
 * Maintains the persistent RelayServer v1.1.0 WebSocket connection without FCM.
 *
 * Features:
 * - Authorization: Bearer <auth_token> header (preferred per server spec).
 * - Periodic JSON keepalive ping every 25s (plus OkHttp WS ping frame every 25s).
 * - Automatic reconnect with Exponential Backoff + jitter.
 * - Instant reconnect trigger via ConnectivityManager.NetworkCallback.
 * - Immediate flush of queued event/message acks and offline outbox on connect.
 */
@Singleton
class RelayWebSocketManager @Inject constructor(
    @ApplicationContext private val context: Context,
    @Named("websocket") private val wsOkHttpClient: OkHttpClient,
    private val identityStore: SecureIdentityStore,
    private val wsFrameCodec: WsFrameCodec,
    private val wsSession: WebSocketSession,
    private val messagingRepository: MessagingRepository,
    private val contactsRepository: ContactsRepository,
    private val callHistoryRepository: CallHistoryRepository,
    private val notificationHelper: NotificationHelper,
    private val appPreferences: AppPreferences,
    private val callSessionManager: CallSessionManager,
    private val socialRepository: SocialRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val isRunning = AtomicBoolean(false)
    private val reconnectAttempt = AtomicInteger(0)

    @Volatile
    private var activeSocket: WebSocket? = null
    private var pingJob: Job? = null
    private var reconnectJob: Job? = null
    private var networkCallbackRegistered = false

    private val connectivityManager: ConnectivityManager by lazy {
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    }

    private val powerManager: PowerManager by lazy {
        context.getSystemService(Context.POWER_SERVICE) as PowerManager
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            if (isRunning.get() && !wsSession.isConnected()) {
                reconnectAttempt.set(0)
                scheduleReconnect(immediate = true)
            }
        }
    }

    fun start() {
        if (!identityStore.isRegistered()) return
        if (!isRunning.compareAndSet(false, true)) {
            if (!wsSession.isConnected() && activeSocket == null) {
                connect()
            }
            return
        }
        registerNetworkCallback()
        wsSession.attachSender { frame -> sendInternal(frame) }
        connect()
    }

    fun stop() {
        if (!isRunning.compareAndSet(true, false)) return
        unregisterNetworkCallback()
        pingJob?.cancel()
        reconnectJob?.cancel()
        wsSession.detachSender()
        activeSocket?.close(NORMAL_CLOSE_CODE, "service_stopped")
        activeSocket = null
        wsSession.updateState(WsConnectionState.Disconnected)
    }

    fun forceReconnect() {
        if (!isRunning.get()) {
            start()
            return
        }
        reconnectAttempt.set(0)
        activeSocket?.cancel()
        activeSocket = null
        connect()
    }

    private fun connect() {
        if (!isRunning.get()) return
        val identity = identityStore.currentIdentity() ?: run {
            stop()
            return
        }
        val wsUrl = ServerUrlValidator.toWebSocketUrl(identityStore.getServerBaseUrl()) ?: return

        wsSession.updateState(WsConnectionState.Connecting)

        val request = Request.Builder()
            .url(wsUrl)
            .header("Authorization", "Bearer ${identity.authToken}")
            .build()

        activeSocket?.cancel()
        activeSocket = wsOkHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (webSocket !== activeSocket) return
                reconnectAttempt.set(0)
                reconnectJob?.cancel()
                wsSession.updateState(WsConnectionState.Connected)
                startPingLoop()
                scope.launch {
                    messagingRepository.flushPendingAcksAndOutbox()
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (webSocket !== activeSocket) return
                val frame = wsFrameCodec.decode(text)
                wsSession.emitFrame(frame)
                scope.launch {
                    handleServerFrame(frame)
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (webSocket !== activeSocket) return
                onSocketLost()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (webSocket !== activeSocket) return
                onSocketLost()
            }
        })
    }

    private fun onSocketLost() {
        pingJob?.cancel()
        activeSocket = null
        if (!isRunning.get()) {
            wsSession.updateState(WsConnectionState.Disconnected)
            return
        }
        scheduleReconnect(immediate = false)
    }

    private fun scheduleReconnect(immediate: Boolean) {
        reconnectJob?.cancel()
        if (!isRunning.get()) return

        val attempt = if (immediate) 1 else reconnectAttempt.incrementAndGet()
        val delayMs = if (immediate) {
            250L
        } else {
            val base = min(MAX_BACKOFF_MS, INITIAL_BACKOFF_MS * (1L shl min(attempt - 1, 5)))
            val jitter = Random.nextLong(0L, 450L)
            base + jitter
        }

        val state = WsConnectionState.Reconnecting(attempt = attempt, nextRetryMs = delayMs)
        wsSession.updateState(state)

        reconnectJob = scope.launch {
            delay(delayMs)
            if (isRunning.get()) {
                connect()
            }
        }
    }

    private fun startPingLoop() {
        pingJob?.cancel()
        pingJob = scope.launch {
            while (isActive && wsSession.isConnected()) {
                delay(PING_INTERVAL_MS)
                if (wsSession.isConnected()) {
                    sendInternal(WsClientFrame.Ping)
                }
            }
        }
    }

    private fun sendInternal(frame: WsClientFrame): Boolean {
        val socket = activeSocket ?: return false
        val encoded = wsFrameCodec.encode(frame)
        return socket.send(encoded)
    }

    private suspend fun handleServerFrame(frame: WsServerFrame) {
        when (frame) {
            is WsServerFrame.Pong -> Unit
            is WsServerFrame.PresenceSnapshot -> {
                contactsRepository.applyPresenceSnapshot(frame.contacts)
            }
            is WsServerFrame.Presence -> {
                contactsRepository.applyPresenceUpdate(frame.code, frame.online, frame.ts)
            }
            is WsServerFrame.ContactRequest -> {
                contactsRepository.handleIncomingContactRequest(
                    from = frame.from,
                    ts = frame.ts,
                    senderName = frame.senderName,
                    senderBio = frame.senderBio,
                )
                if (notificationsEnabled()) {
                    val formattedFrom = UserCode.format(frame.from)
                    val label = frame.senderName?.takeIf { it.isNotBlank() }?.let { "$it ($formattedFrom)" } ?: formattedFrom
                    notificationHelper.showContactRequestNotification(label, currentLanguage())
                }
            }
            is WsServerFrame.ContactAccepted -> {
                contactsRepository.handleContactAccepted(frame.code, frame.online, frame.ts)
                scope.launch {
                    runCatching { messagingRepository.shareMyProfileWithPeer(frame.code) }
                }
            }
            is WsServerFrame.MessageSent -> {
                messagingRepository.handleMessageSent(frame)
            }
            is WsServerFrame.MessageReceive -> {
                withShortWakeLock {
                    when (val outcome = messagingRepository.handleIncomingMessage(frame)) {
                        IncomingMessageOutcome.Ignored -> Unit
                        is IncomingMessageOutcome.ControlEnvelope -> {
                            val notifyText = socialRepository.handleIncomingControlEnvelope(
                                senderCode = outcome.senderCode,
                                envelope = outcome.envelope,
                                blobId = outcome.blobId,
                                ts = outcome.ts,
                            )
                            if (notifyText != null && notificationsEnabled()) {
                                val contact = contactsRepository.getContact(frame.from)
                                notificationHelper.showIncomingMessageNotification(
                                    peerDisplayName = contact?.displayName ?: frame.from,
                                    peerCode = frame.from,
                                    preview = notifyText,
                                    unreadCount = 1,
                                )
                            }
                        }
                        is IncomingMessageOutcome.SavedChatMessage -> {
                            val saved = outcome.message
                            val isViewingSender = messagingRepository.activeChatPeer == frame.from
                            if (!isViewingSender && notificationsEnabled()) {
                                val contact = contactsRepository.getContact(frame.from)
                                val name = contact?.displayName ?: frame.from
                                val lang = currentLanguage()
                                val preview = when {
                                    saved.status == MessageEntity.STATUS_FAILED ->
                                        if (lang == AppLanguage.FA) "پیام رمزنگاری‌شده دریافت شد" else "New encrypted message"
                                    saved.kind == MessageEntity.KIND_VOICE ->
                                        if (lang == AppLanguage.FA) "پیام صوتی جدید" else "New voice message"
                                    saved.kind == MessageEntity.KIND_FILE ->
                                        if (lang == AppLanguage.FA) "فایل پیوست جدید" else (saved.fileName ?: "New attachment")
                                    else -> saved.text ?: if (lang == AppLanguage.FA) "پیام جدید" else "New message"
                                }
                                val unreadCount = messagingRepository.getUnreadCountForPeer(frame.from)
                                notificationHelper.showIncomingMessageNotification(name, frame.from, preview, unreadCount)
                            }
                        }
                    }
                }
            }
            is WsServerFrame.MessageDelivered -> {
                messagingRepository.handleMessageDelivered(frame)
            }
            is WsServerFrame.MissedCall -> {
                withShortWakeLock {
                    callHistoryRepository.persistMissedCallAndQueueAck(
                        eventId = frame.eventId,
                        callId = frame.callId,
                        fromCode = frame.from,
                        reason = frame.reason,
                        ts = frame.ts,
                    )
                    messagingRepository.flushPendingAcksAndOutbox()
                    if (notificationsEnabled()) {
                        val contact = contactsRepository.getContact(frame.from)
                        notificationHelper.showMissedCallNotification(
                            peerDisplayName = contact?.displayName ?: frame.from,
                            peerCode = frame.from,
                            reason = frame.reason,
                            language = currentLanguage(),
                        )
                    }
                }
            }
            is WsServerFrame.Error -> {
                messagingRepository.handleWsError(frame.error, frame.ref)
            }
            is WsServerFrame.CallInvite,
            is WsServerFrame.CallRinging,
            is WsServerFrame.CallAccept,
            is WsServerFrame.CallReject,
            is WsServerFrame.CallBusy,
            is WsServerFrame.CallCancel,
            is WsServerFrame.CallEnd,
            is WsServerFrame.IceCandidate,
            is WsServerFrame.CallMissed,
            -> {
                callSessionManager.handleServerSignal(frame)
            }
            is WsServerFrame.Unknown -> Unit
        }
    }

    private suspend fun notificationsEnabled(): Boolean =
        runCatching { appPreferences.settingsFlow.first().notificationsEnabled }.getOrDefault(true)

    private suspend fun currentLanguage(): AppLanguage =
        runCatching { appPreferences.settingsFlow.first().language }.getOrDefault(AppLanguage.EN)

    private inline fun withShortWakeLock(block: () -> Unit) {
        val wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "hamava:ws_event")
        try {
            wakeLock.acquire(5_000L)
            block()
        } finally {
            if (wakeLock.isHeld) wakeLock.release()
        }
    }

    private fun registerNetworkCallback() {
        if (networkCallbackRegistered) return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching {
            connectivityManager.registerNetworkCallback(request, networkCallback)
            networkCallbackRegistered = true
        }
    }

    private fun unregisterNetworkCallback() {
        if (!networkCallbackRegistered) return
        runCatching {
            connectivityManager.unregisterNetworkCallback(networkCallback)
        }
        networkCallbackRegistered = false
    }

    companion object {
        private const val NORMAL_CLOSE_CODE = 1000
        private const val PING_INTERVAL_MS = 25_000L
        private const val INITIAL_BACKOFF_MS = 1_000L
        private const val MAX_BACKOFF_MS = 30_000L
    }
}
