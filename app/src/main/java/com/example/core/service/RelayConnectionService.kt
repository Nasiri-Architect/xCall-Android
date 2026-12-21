// app/src/main/java/com/example/core/service/RelayConnectionService.kt
package com.example.core.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import com.example.core.crypto.SecureIdentityStore
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Keeps the RelayServer WebSocket connection running without displaying an empty
 * persistent notification in the status bar. Real notifications are shown only
 * for incoming messages, missed calls, contact requests, and active calls.
 */
@AndroidEntryPoint
class RelayConnectionService : Service() {

    @Inject
    lateinit var webSocketManager: RelayWebSocketManager

    @Inject
    lateinit var notificationHelper: NotificationHelper

    @Inject
    lateinit var identityStore: SecureIdentityStore

    override fun onCreate() {
        super.onCreate()
        notificationHelper.ensureChannels()
        notificationHelper.cancelServiceNotification()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        notificationHelper.cancelServiceNotification()
        when (intent?.action) {
            ACTION_STOP -> {
                webSocketManager.stop()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_RECONNECT -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                webSocketManager.forceReconnect()
                return START_STICKY
            }
            else -> {
                if (!identityStore.isRegistered()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                stopForeground(STOP_FOREGROUND_REMOVE)
                webSocketManager.start()
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        webSocketManager.stop()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.aistudio.hamava.action.START_RELAY"
        const val ACTION_STOP = "com.aistudio.hamava.action.STOP_RELAY"
        const val ACTION_RECONNECT = "com.aistudio.hamava.action.RECONNECT_RELAY"

        fun start(context: Context) {
            val intent = Intent(context, RelayConnectionService::class.java).apply {
                action = ACTION_START
            }
            runCatching { context.startService(intent) }
        }

        fun reconnect(context: Context) {
            val intent = Intent(context, RelayConnectionService::class.java).apply {
                action = ACTION_RECONNECT
            }
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, RelayConnectionService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
