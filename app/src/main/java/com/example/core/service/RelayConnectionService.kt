// app/src/main/java/com/example/core/service/RelayConnectionService.kt
package com.example.core.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.core.crypto.SecureIdentityStore
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Low-priority Foreground Service that keeps the RelayServer WebSocket connection
 * alive in the background without relying on FCM or Google Play Push services.
 */
@AndroidEntryPoint
class RelayConnectionService : Service() {

    @Inject
    lateinit var webSocketManager: RelayWebSocketManager

    @Inject
    lateinit var notificationHelper: NotificationHelper

    @Inject
    lateinit var identityStore: SecureIdentityStore

    @Inject
    lateinit var wsSession: WebSocketSession

    override fun onCreate() {
        super.onCreate()
        notificationHelper.ensureChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                webSocketManager.stop()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_RECONNECT -> {
                promoteToForeground()
                webSocketManager.forceReconnect()
                return START_STICKY
            }
            else -> {
                if (!identityStore.isRegistered()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                promoteToForeground()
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

    private fun promoteToForeground() {
        val notification = notificationHelper.buildServiceNotification(wsSession.connectionState.value)
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            NotificationHelper.NOTIFICATION_ID_SERVICE,
            notification,
            serviceType,
        )
    }

    companion object {
        const val ACTION_START = "com.aistudio.hamava.action.START_RELAY"
        const val ACTION_STOP = "com.aistudio.hamava.action.STOP_RELAY"
        const val ACTION_RECONNECT = "com.aistudio.hamava.action.RECONNECT_RELAY"

        fun start(context: Context) {
            val intent = Intent(context, RelayConnectionService::class.java).apply {
                action = ACTION_START
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun reconnect(context: Context) {
            val intent = Intent(context, RelayConnectionService::class.java).apply {
                action = ACTION_RECONNECT
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, RelayConnectionService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
