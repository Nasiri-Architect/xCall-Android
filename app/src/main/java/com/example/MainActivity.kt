// app/src/main/java/com/example/MainActivity.kt
package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.crypto.SecureIdentityStore
import com.example.core.data.prefs.AppPreferences
import com.example.core.data.prefs.AppSettings
import com.example.core.data.prefs.ThemeMode
import com.example.core.data.repository.CallHistoryRepository
import com.example.core.service.NotificationHelper
import com.example.core.service.RelayConnectionService
import com.example.ui.navigation.HamAvaApp
import com.example.ui.theme.HamAvaTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var identityStore: SecureIdentityStore

    @Inject
    lateinit var appPreferences: AppPreferences

    @Inject
    lateinit var callHistoryRepository: CallHistoryRepository

    private var pendingChatPeer by mutableStateOf<String?>(null)
    private var openVoicemailRequest by mutableStateOf(false)
    private var pendingCallDialogPeer by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
        )
        parseDeepLink(intent)

        if (identityStore.isRegistered()) {
            RelayConnectionService.start(applicationContext)
        }

        setContent {
            val settings by appPreferences.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())
            val identity by identityStore.identityFlow.collectAsStateWithLifecycle()
            val unreadMissed by callHistoryRepository.observeUnreadMissedCount()
                .collectAsStateWithLifecycle(initialValue = 0)

            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            SideEffect {
                val barStyle = if (darkTheme) {
                    SystemBarStyle.dark(Color.Transparent.toArgb())
                } else {
                    SystemBarStyle.light(
                        Color.Transparent.toArgb(),
                        Color.Transparent.toArgb(),
                    )
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle,
                )
            }

            HamAvaTheme(
                darkTheme = darkTheme,
                accentColor = settings.accentColor,
                language = settings.language,
            ) {
                HamAvaApp(
                    isRegistered = identity != null,
                    unreadMissedCount = unreadMissed,
                    pendingChatPeer = pendingChatPeer,
                    openVoicemailRequest = openVoicemailRequest,
                    onConsumeDeepLinks = {
                        pendingChatPeer = null
                        openVoicemailRequest = false
                    },
                    onRegistered = {
                        RelayConnectionService.start(applicationContext)
                    },
                    onInitiateCall = { peerCode ->
                        pendingCallDialogPeer = peerCode
                    },
                    pendingStageFourCallPeer = pendingCallDialogPeer,
                    onDismissStageFourCallNotice = { pendingCallDialogPeer = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        parseDeepLink(intent)
    }

    private fun parseDeepLink(intent: Intent?) {
        if (intent == null) return
        val chatPeer = intent.getStringExtra(NotificationHelper.EXTRA_NAVIGATE_CHAT_PEER)
        if (!chatPeer.isNullOrBlank()) {
            pendingChatPeer = chatPeer
        }
        if (intent.getBooleanExtra(NotificationHelper.EXTRA_NAVIGATE_VOICEMAIL, false)) {
            openVoicemailRequest = true
        }
    }
}
