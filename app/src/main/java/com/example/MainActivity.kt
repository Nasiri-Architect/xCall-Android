// app/src/main/java/com/example/MainActivity.kt
package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.first
import com.example.core.call.CallSessionManager
import com.example.core.crypto.SecureIdentityStore
import com.example.core.data.prefs.AppPreferences
import com.example.core.data.prefs.AppSettings
import com.example.core.data.prefs.ThemeMode
import com.example.core.data.repository.CallHistoryRepository
import com.example.core.data.repository.MessagingRepository
import com.example.core.data.repository.SocialRepository
import com.example.core.service.NotificationHelper
import com.example.core.service.RelayConnectionService
import com.example.ui.call.CallActivity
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

    @Inject
    lateinit var messagingRepository: MessagingRepository

    @Inject
    lateinit var socialRepository: SocialRepository

    @Inject
    lateinit var callSessionManager: CallSessionManager

    private var pendingChatPeer by mutableStateOf<String?>(null)
    private var pendingChatStartVoice by mutableStateOf(false)
    private var openVoicemailRequest by mutableStateOf(false)
    private var pendingCallTargetPeer by mutableStateOf<String?>(null)
    private var pendingCallIsVideo by mutableStateOf(false)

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
            val totalUnreadMessages by messagingRepository.observeTotalUnreadCount()
                .collectAsStateWithLifecycle(initialValue = 0)
            val totalGroupUnread by socialRepository.observeTotalGroupUnread()
                .collectAsStateWithLifecycle(initialValue = 0)
            val activeCallState by callSessionManager.uiState.collectAsStateWithLifecycle()

            val micPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) { granted ->
                val target = pendingCallTargetPeer
                pendingCallTargetPeer = null
                pendingCallIsVideo = false
                if (granted && !target.isNullOrBlank()) {
                    callSessionManager.startOutgoingCall(target, isVideo = false)
                }
            }

            val videoCallPermissionsLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions(),
            ) { results ->
                val target = pendingCallTargetPeer
                val wantsVideo = pendingCallIsVideo
                pendingCallTargetPeer = null
                pendingCallIsVideo = false
                val hasMic = results[Manifest.permission.RECORD_AUDIO] == true ||
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                val hasCam = results[Manifest.permission.CAMERA] == true ||
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                if (hasMic && !target.isNullOrBlank()) {
                    callSessionManager.startOutgoingCall(target, isVideo = wantsVideo && hasCam)
                }
            }

            val initialPermissionsLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions(),
            ) { /* Permission states are re-checked dynamically when needed */ }

            LaunchedEffect(Unit) {
                val persisted = appPreferences.settingsFlow.first()
                if (!persisted.initialPermissionsRequested) {
                    val needed = buildList {
                        if (ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.RECORD_AUDIO,
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            add(Manifest.permission.RECORD_AUDIO)
                        }
                        if (ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.CAMERA,
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            add(Manifest.permission.CAMERA)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.POST_NOTIFICATIONS,
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                    appPreferences.setInitialPermissionsRequested(true)
                    if (needed.isNotEmpty()) {
                        initialPermissionsLauncher.launch(needed.toTypedArray())
                    }
                }
            }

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
                    totalUnreadMessages = totalUnreadMessages + totalGroupUnread,
                    activeCallState = activeCallState,
                    pendingChatPeer = pendingChatPeer,
                    pendingChatStartVoice = pendingChatStartVoice,
                    openVoicemailRequest = openVoicemailRequest,
                    onConsumeDeepLinks = {
                        pendingChatPeer = null
                        pendingChatStartVoice = false
                        openVoicemailRequest = false
                    },
                    onRegistered = {
                        RelayConnectionService.start(applicationContext)
                    },
                    onInitiateCall = { peerCode, isVideo ->
                        val hasMic = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.RECORD_AUDIO,
                        ) == PackageManager.PERMISSION_GRANTED
                        val hasCam = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.CAMERA,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (isVideo) {
                            if (hasMic && hasCam) {
                                callSessionManager.startOutgoingCall(peerCode, isVideo = true)
                            } else {
                                pendingCallTargetPeer = peerCode
                                pendingCallIsVideo = true
                                val needed = mutableListOf<String>()
                                if (!hasMic) needed.add(Manifest.permission.RECORD_AUDIO)
                                if (!hasCam) needed.add(Manifest.permission.CAMERA)
                                videoCallPermissionsLauncher.launch(needed.toTypedArray())
                            }
                        } else {
                            if (hasMic) {
                                callSessionManager.startOutgoingCall(peerCode, isVideo = false)
                            } else {
                                pendingCallTargetPeer = peerCode
                                pendingCallIsVideo = false
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    },
                    onOpenActiveCall = {
                        startActivity(
                            Intent(this@MainActivity, CallActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            },
                        )
                    },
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
            pendingChatStartVoice = intent.getBooleanExtra(NotificationHelper.EXTRA_START_VOICE, false)
        }
        if (intent.getBooleanExtra(NotificationHelper.EXTRA_NAVIGATE_VOICEMAIL, false)) {
            openVoicemailRequest = true
        }
    }
}
