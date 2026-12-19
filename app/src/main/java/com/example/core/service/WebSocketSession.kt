// app/src/main/java/com/example/core/service/WebSocketSession.kt
package com.example.core.service

import com.example.core.model.WsClientFrame
import com.example.core.model.WsServerFrame
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

sealed interface WsConnectionState {
    data object Disconnected : WsConnectionState
    data object Connecting : WsConnectionState
    data object Connected : WsConnectionState
    data class Reconnecting(val attempt: Int, val nextRetryMs: Long) : WsConnectionState
}

/**
 * Decoupled reactive bus between the persistent WebSocket engine and repositories/WebRTC.
 */
@Singleton
class WebSocketSession @Inject constructor() {

    private val _connectionState = MutableStateFlow<WsConnectionState>(WsConnectionState.Disconnected)
    val connectionState: StateFlow<WsConnectionState> = _connectionState.asStateFlow()

    private val _incomingFrames = MutableSharedFlow<WsServerFrame>(extraBufferCapacity = 128)
    val incomingFrames: SharedFlow<WsServerFrame> = _incomingFrames.asSharedFlow()

    @Volatile
    private var sender: ((WsClientFrame) -> Boolean)? = null

    fun attachSender(block: (WsClientFrame) -> Boolean) {
        sender = block
    }

    fun detachSender() {
        sender = null
    }

    fun updateState(state: WsConnectionState) {
        _connectionState.value = state
    }

    fun emitFrame(frame: WsServerFrame) {
        _incomingFrames.tryEmit(frame)
    }

    fun send(frame: WsClientFrame): Boolean {
        val currentSender = sender ?: return false
        return if (_connectionState.value is WsConnectionState.Connected) {
            currentSender(frame)
        } else {
            false
        }
    }

    fun isConnected(): Boolean = _connectionState.value is WsConnectionState.Connected
}
