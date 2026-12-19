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
 * Full-screen voice calling activity supporting lock-screen display on incoming calls.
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

            val micPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) { granted ->
                if (granted) {
                    if (callSessionManager.uiState.value.phase == CallPhase.INCOMING_RINGING) {
                        callSessionManager.answerIncomingCall()
                    }
                } else {
                    callSessionManager.onPermissionDenied()
                }
            }

            LaunchedEffect(autoAnswerFromNotification) {
                if (autoAnswerFromNotification && callState.phase == CallPhase.INCOMING_RINGING) {
                    val hasMic = ContextCompat.checkSelfPermission(
                        this@CallActivity,
                        Manifest.permission.RECORD_AUDIO,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasMic) {
                        callSessionManager.answerIncomingCall()
                    } else {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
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
                    onAnswer = {
                        val hasMic = ContextCompat.checkSelfPermission(
                            this@CallActivity,
                            Manifest.permission.RECORD_AUDIO,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasMic) {
                            callSessionManager.answerIncomingCall()
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onDecline = callSessionManager::declineIncomingCall,
                    onHangup = callSessionManager::hangupOrCancel,
                    onToggleMute = callSessionManager::toggleMute,
                    onToggleSpeaker = callSessionManager::toggleSpeaker,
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
}
