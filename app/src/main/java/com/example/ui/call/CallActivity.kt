// app/src/main/java/com/example/ui/call/CallActivity.kt
package com.example.ui.call

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainActivity
import com.example.core.call.CallActionReceiver
import com.example.core.call.CallPhase
import com.example.core.call.CallSessionManager
import com.example.core.data.prefs.AppPreferences
import com.example.core.data.prefs.AppSettings
import com.example.core.service.NotificationHelper
import com.example.ui.theme.HamAvaTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import javax.inject.Inject

/**
 * Full-screen voice & video calling activity supporting lock-screen display on incoming calls,
 * hardware-accelerated WebRTC video surfaces, and mid-call voice-to-video permission prompts.
 */
@AndroidEntryPoint
class CallActivity : ComponentActivity() {

    @Inject
    lateinit var callSessionManager: CallSessionManager

    @Inject
    lateinit var appPreferences: AppPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
        )

        val autoAnswerFromNotification = intent?.getBooleanExtra(CallActionReceiver.EXTRA_AUTO_ANSWER, false) == true

        setContent {
            val settings by appPreferences.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())
            val callState by callSessionManager.uiState.collectAsStateWithLifecycle()
            val localVideoTrack by callSessionManager.localVideoTrackFlow.collectAsStateWithLifecycle()
            val remoteVideoTrack by callSessionManager.remoteVideoTrackFlow.collectAsStateWithLifecycle()
            val eglBaseContext = remember { callSessionManager.getEglBaseContext() }

            var pendingCameraPurpose by remember { mutableStateOf<String?>(null) }

            val micPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) { granted ->
                if (granted) {
                    if (callSessionManager.uiState.value.phase == CallPhase.INCOMING_RINGING) {
                        callSessionManager.answerIncomingCall(cameraGranted = false)
                    }
                } else {
                    callSessionManager.onPermissionDenied()
                }
            }

            val answerVideoPermissionsLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions(),
            ) { results ->
                val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
                    hasPermission(Manifest.permission.RECORD_AUDIO)
                val camGranted = results[Manifest.permission.CAMERA] == true ||
                    hasPermission(Manifest.permission.CAMERA)
                if (micGranted) {
                    if (callSessionManager.uiState.value.phase == CallPhase.INCOMING_RINGING) {
                        callSessionManager.answerIncomingCall(cameraGranted = camGranted)
                    }
                } else {
                    callSessionManager.onPermissionDenied()
                }
            }

            val cameraPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) { granted ->
                val purpose = pendingCameraPurpose
                pendingCameraPurpose = null
                if (granted) {
                    when (purpose) {
                        PURPOSE_UPGRADE_REQUEST -> callSessionManager.requestUpgradeToVideo()
                        PURPOSE_UPGRADE_ACCEPT -> callSessionManager.acceptVideoUpgrade()
                        PURPOSE_TOGGLE_CAMERA -> callSessionManager.toggleCamera()
                    }
                } else if (purpose == PURPOSE_UPGRADE_ACCEPT) {
                    callSessionManager.onCameraPermissionDeniedForUpgrade()
                }
            }

            fun performAnswer() {
                val state = callSessionManager.uiState.value
                val hasMic = hasPermission(Manifest.permission.RECORD_AUDIO)
                val hasCam = hasPermission(Manifest.permission.CAMERA)
                if (state.isVideoCall) {
                    if (hasMic && hasCam) {
                        callSessionManager.answerIncomingCall(cameraGranted = true)
                    } else {
                        val needed = mutableListOf<String>()
                        if (!hasMic) needed.add(Manifest.permission.RECORD_AUDIO)
                        if (!hasCam) needed.add(Manifest.permission.CAMERA)
                        answerVideoPermissionsLauncher.launch(needed.toTypedArray())
                    }
                } else {
                    if (hasMic) {
                        callSessionManager.answerIncomingCall(cameraGranted = false)
                    } else {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
            }

            LaunchedEffect(autoAnswerFromNotification) {
                if (autoAnswerFromNotification && callState.phase == CallPhase.INCOMING_RINGING) {
                    performAnswer()
                }
            }

            LaunchedEffect(callState.phase, callState.shouldPromptVoiceMessage) {
                if (callState.phase == CallPhase.IDLE) {
                    finish()
                } else if (callState.phase == CallPhase.ENDED && !callState.shouldPromptVoiceMessage) {
                    delay(1_400L)
                    callSessionManager.dismissEndedState()
                    finish()
                }
            }

            HamAvaTheme(
                darkTheme = true,
                accentColor = settings.accentColor,
                language = settings.language,
            ) {
                CallScreen(
                    state = callState,
                    eglBaseContext = eglBaseContext,
                    localVideoTrack = localVideoTrack,
                    remoteVideoTrack = remoteVideoTrack,
                    onAnswer = { performAnswer() },
                    onDecline = callSessionManager::declineIncomingCall,
                    onHangup = callSessionManager::hangupOrCancel,
                    onToggleMute = callSessionManager::toggleMute,
                    onToggleSpeaker = callSessionManager::toggleSpeaker,
                    onToggleCamera = {
                        if (!callState.isLocalVideoEnabled && !hasPermission(Manifest.permission.CAMERA)) {
                            pendingCameraPurpose = PURPOSE_TOGGLE_CAMERA
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        } else {
                            callSessionManager.toggleCamera()
                        }
                    },
                    onSwitchCamera = callSessionManager::switchCamera,
                    onRequestUpgradeToVideo = {
                        if (hasPermission(Manifest.permission.CAMERA)) {
                            callSessionManager.requestUpgradeToVideo()
                        } else {
                            pendingCameraPurpose = PURPOSE_UPGRADE_REQUEST
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    onAcceptVideoUpgrade = {
                        if (hasPermission(Manifest.permission.CAMERA)) {
                            callSessionManager.acceptVideoUpgrade()
                        } else {
                            pendingCameraPurpose = PURPOSE_UPGRADE_ACCEPT
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    onDeclineVideoUpgrade = callSessionManager::declineVideoUpgrade,
                    onSendVoiceMessage = {
                        val peer = callState.peerCode
                        callSessionManager.dismissEndedState()
                        val mainIntent = Intent(this@CallActivity, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            putExtra(NotificationHelper.EXTRA_NAVIGATE_CHAT_PEER, peer)
                            putExtra(NotificationHelper.EXTRA_START_VOICE, true)
                        }
                        startActivity(mainIntent)
                        finish()
                    },
                    onClose = {
                        callSessionManager.dismissEndedState()
                        finish()
                    },
                )
            }
        }
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    companion object {
        private const val PURPOSE_UPGRADE_REQUEST = "upgrade_request"
        private const val PURPOSE_UPGRADE_ACCEPT = "upgrade_accept"
        private const val PURPOSE_TOGGLE_CAMERA = "toggle_camera"
    }
}
