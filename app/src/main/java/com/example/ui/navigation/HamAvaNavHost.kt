// app/src/main/java/com/example/ui/navigation/HamAvaNavHost.kt
package com.example.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Voicemail
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Voicemail
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.core.call.CallPhase
import com.example.core.call.CallUiState
import com.example.core.model.UserCode
import com.example.core.util.FormatUtils
import com.example.ui.chat.ChatScreen
import com.example.ui.dialer.DialerScreen
import com.example.ui.home.HomeScreen
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.onboarding.OnboardingScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.social.GroupChatScreen
import com.example.ui.theme.StatusOnline
import com.example.ui.voicemail.VoicemailScreen

object HamAvaRoutes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val DIALER = "dialer"
    const val VOICEMAIL = "voicemail"
    const val SETTINGS = "settings"
    const val CHAT = "chat/{peerCode}?voice={voice}"
    const val GROUP_CHAT = "group/{groupId}"

    fun chatRoute(peerCode: String, startVoiceRecord: Boolean = false): String =
        "chat/$peerCode?voice=$startVoiceRecord"

    fun groupRoute(groupId: String): String = "group/$groupId"
}

private data class MainTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

@Composable
fun HamAvaApp(
    isRegistered: Boolean,
    unreadMissedCount: Int,
    totalUnreadMessages: Int,
    activeCallState: CallUiState,
    pendingChatPeer: String?,
    pendingChatStartVoice: Boolean,
    openVoicemailRequest: Boolean,
    onConsumeDeepLinks: () -> Unit,
    onRegistered: () -> Unit,
    onInitiateCall: (peerCode: String, isVideo: Boolean) -> Unit,
    onOpenActiveCall: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val mainTabs = listOf(
        MainTab(HamAvaRoutes.HOME, strings.navHome, Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
        MainTab(HamAvaRoutes.DIALER, strings.navDialer, Icons.Rounded.Dialpad, Icons.Outlined.Dialpad, "nav_dialer"),
        MainTab(HamAvaRoutes.VOICEMAIL, strings.navVoicemail, Icons.Rounded.Voicemail, Icons.Outlined.Voicemail, "nav_voicemail"),
        MainTab(HamAvaRoutes.SETTINGS, strings.navSettings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings"),
    )

    val showChrome = currentRoute in mainTabs.map { it.route }

    LaunchedEffect(isRegistered, pendingChatPeer, pendingChatStartVoice, openVoicemailRequest) {
        if (!isRegistered) return@LaunchedEffect
        when {
            !pendingChatPeer.isNullOrBlank() -> {
                navController.navigate(HamAvaRoutes.chatRoute(pendingChatPeer, pendingChatStartVoice))
                onConsumeDeepLinks()
            }
            openVoicemailRequest -> {
                navController.navigate(HamAvaRoutes.VOICEMAIL) {
                    launchSingleTop = true
                }
                onConsumeDeepLinks()
            }
        }
    }

    val startDestination = if (isRegistered) HamAvaRoutes.HOME else HamAvaRoutes.ONBOARDING

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            bottomBar = {
                if (showChrome && !useRail) {
                    NavigationBar {
                        mainTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            val badgeCount = when (tab.route) {
                                HamAvaRoutes.HOME -> totalUnreadMessages
                                HamAvaRoutes.VOICEMAIL -> unreadMissedCount
                                else -> 0
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (badgeCount > 0) {
                                                Badge {
                                                    Text(if (badgeCount > 99) "99+" else badgeCount.toString())
                                                }
                                            }
                                        },
                                    ) {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                        )
                                    }
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                AnimatedVisibility(visible = activeCallState.isOngoing) {
                    val peerName = activeCallState.peerDisplayName.ifBlank { UserCode.format(activeCallState.peerCode) }
                    val tail = if (activeCallState.phase == CallPhase.ACTIVE) {
                        " • ${FormatUtils.formatDurationSeconds(activeCallState.durationSeconds, language)}"
                    } else {
                        ""
                    }
                    Surface(
                        color = StatusOnline,
                        contentColor = Color.White,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenActiveCall)
                            .testTag("active_call_banner"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = if (activeCallState.isVideoCall) Icons.Rounded.Videocam else Icons.Rounded.Call,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = strings.activeCallBanner(peerName) + tail,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                Row(modifier = Modifier.weight(1f)) {
                    if (showChrome && useRail) {
                        NavigationRail {
                            mainTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                val badgeCount = when (tab.route) {
                                    HamAvaRoutes.HOME -> totalUnreadMessages
                                    HamAvaRoutes.VOICEMAIL -> unreadMissedCount
                                    else -> 0
                                }
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        BadgedBox(
                                            badge = {
                                                if (badgeCount > 0) {
                                                    Badge {
                                                        Text(if (badgeCount > 99) "99+" else badgeCount.toString())
                                                    }
                                                }
                                            },
                                        ) {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label,
                                            )
                                        }
                                    },
                                    label = { Text(tab.label) },
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        NavHost(
                            navController = navController,
                            startDestination = startDestination,
                        ) {
                            composable(HamAvaRoutes.ONBOARDING) {
                                OnboardingScreen(
                                    onRegistered = {
                                        onRegistered()
                                        navController.navigate(HamAvaRoutes.HOME) {
                                            popUpTo(HamAvaRoutes.ONBOARDING) { inclusive = true }
                                        }
                                    },
                                )
                            }

                            composable(HamAvaRoutes.HOME) {
                                HomeScreen(
                                    onOpenChat = { peerCode, startVoice ->
                                        navController.navigate(HamAvaRoutes.chatRoute(peerCode, startVoice))
                                    },
                                    onOpenGroup = { groupId ->
                                        navController.navigate(HamAvaRoutes.groupRoute(groupId))
                                    },
                                    onInitiateCall = { peer -> onInitiateCall(peer, false) },
                                    onInitiateVideoCall = { peer -> onInitiateCall(peer, true) },
                                )
                            }

                            composable(HamAvaRoutes.DIALER) {
                                DialerScreen(
                                    onInitiateCall = { peer -> onInitiateCall(peer, false) },
                                    onInitiateVideoCall = { peer -> onInitiateCall(peer, true) },
                                    onOpenChat = { code ->
                                        navController.navigate(HamAvaRoutes.chatRoute(code, false))
                                    },
                                )
                            }

                            composable(HamAvaRoutes.VOICEMAIL) {
                                VoicemailScreen(
                                    onOpenChat = { peerCode, startVoice ->
                                        navController.navigate(HamAvaRoutes.chatRoute(peerCode, startVoice))
                                    },
                                    onInitiateCall = { peer -> onInitiateCall(peer, false) },
                                )
                            }

                            composable(HamAvaRoutes.SETTINGS) {
                                SettingsScreen()
                            }

                            composable(
                                route = HamAvaRoutes.CHAT,
                                arguments = listOf(
                                    navArgument("peerCode") { type = NavType.StringType },
                                    navArgument("voice") {
                                        type = NavType.BoolType
                                        defaultValue = false
                                    },
                                ),
                            ) { entry ->
                                val peerCode = entry.arguments?.getString("peerCode").orEmpty()
                                val startVoice = entry.arguments?.getBoolean("voice") ?: false
                                ChatScreen(
                                    peerCode = peerCode,
                                    startVoiceRecord = startVoice,
                                    onBack = { navController.popBackStack() },
                                    onInitiateCall = { peer -> onInitiateCall(peer, false) },
                                    onInitiateVideoCall = { peer -> onInitiateCall(peer, true) },
                                )
                            }

                            composable(
                                route = HamAvaRoutes.GROUP_CHAT,
                                arguments = listOf(
                                    navArgument("groupId") { type = NavType.StringType },
                                ),
                            ) { entry ->
                                val groupId = entry.arguments?.getString("groupId").orEmpty()
                                GroupChatScreen(
                                    groupId = groupId,
                                    onBack = { navController.popBackStack() },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
