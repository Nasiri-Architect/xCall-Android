// app/src/main/java/com/example/core/call/CallForegroundService.kt
package com.example.core.call

import android.Manifest
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.core.data.prefs.AppLanguage
import com.example.core.data.prefs.AppPreferences
import com.example.core.service.NotificationHelper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Keeps voice call audio alive in the background with a phoneCall/microphone foreground notification.
 */
@AndroidEntryPoint
class CallForegroundService : Service() {

    @Inject
    lateinit var callSessionManager: CallSessionManager

    @Inject
    lateinit var notificationHelper: NotificationHelper

    @Inject
    lateinit var appPreferences: AppPreferences

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val mode = intent?.getStringExtra(EXTRA_MODE) ?: MODE_ACTIVE
        val state = callSessionManager.uiState.value
        val displayName = state.peerDisplayName.ifBlank { state.peerCode.ifBlank { "xMessenger" } }

        val hasMicPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        val hasCameraPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
            if (mode == MODE_ACTIVE && hasMicPermission) {
                type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            if (mode == MODE_ACTIVE && state.isVideoCall && hasCameraPermission) {
                type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            }
            type
        } else {
            0
        }

        val initialNotification = if (mode == MODE_INCOMING) {
            notificationHelper.buildIncomingCallNotification(
                callId = state.callId.orEmpty(),
                callerDisplayName = displayName,
                callerCode = state.peerCode,
                isVideo = state.isVideoCall,
                language = AppLanguage.EN,
            )
        } else {
            notificationHelper.buildActiveCallNotification(
                peerDisplayName = displayName,
                statusLabel = if (state.isVideoCall) "Active video call" else "Active call",
                language = AppLanguage.EN,
            )
        }

        val notificationId = if (mode == MODE_INCOMING) {
            NotificationHelper.NOTIFICATION_ID_INCOMING_CALL
        } else {
            NotificationHelper.NOTIFICATION_ID_ACTIVE_CALL
        }

        runCatching {
            ServiceCompat.startForeground(this, notificationId, initialNotification, fgsType)
        }.onFailure {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching {
                    ServiceCompat.startForeground(
                        this,
                        notificationId,
                        initialNotification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL,
                    )
                }
            }
        }

        serviceScope.launch {
            val language = runCatching { appPreferences.settingsFlow.first().language }
                .getOrDefault(AppLanguage.EN)
            val updated = if (mode == MODE_INCOMING) {
                notificationHelper.buildIncomingCallNotification(
                    callId = state.callId.orEmpty(),
                    callerDisplayName = displayName,
                    callerCode = state.peerCode,
                    isVideo = state.isVideoCall,
                    language = language,
                )
            } else {
                val statusLabel = when (state.phase) {
                    CallPhase.OUTGOING_PREPARING,
                    CallPhase.OUTGOING_RINGING,
                    -> if (language == AppLanguage.FA) "در حال تماس..." else "Calling..."
                    CallPhase.CONNECTING -> if (language == AppLanguage.FA) "در حال اتصال..." else "Connecting..."
                    else -> when {
                        state.isVideoCall && language == AppLanguage.FA -> "تماس تصویری فعال"
                        state.isVideoCall -> "Video call active"
                        language == AppLanguage.FA -> "تماس صوتی فعال"
                        else -> "Voice call active"
                    }
                }
                notificationHelper.buildActiveCallNotification(
                    peerDisplayName = displayName,
                    statusLabel = statusLabel,
                    language = language,
                )
            }
            runCatching {
                ServiceCompat.startForeground(this@CallForegroundService, notificationId, updated, fgsType)
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val MODE_INCOMING = "incoming"
        const val MODE_ACTIVE = "active"
        private const val EXTRA_MODE = "extra_mode"

        fun startOrUpdate(context: Context, mode: String) {
            val intent = Intent(context, CallForegroundService::class.java).apply {
                putExtra(EXTRA_MODE, mode)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, CallForegroundService::class.java))
            }
        }
    }
}
