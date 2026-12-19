// app/src/main/java/com/example/ui/navigation/HamAvaNavHost.kt
package com.example.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Voicemail
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Voicemail
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.chat.ChatScreen
import com.example.ui.dialer.DialerScreen
import com.example.ui.home.HomeScreen
import com.example.ui.onboarding.OnboardingScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.voicemail.VoicemailScreen

object HamAvaRoutes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val DIALER = "dialer"
    const val VOICEMAIL = "voicemail"
    const val SETTINGS = "settings"
    const val CHAT = "chat/{peerCode}?voice={voice}"

    fun chatRoute(peerCode: String, startVoiceRecord: Boolean = false): String =
        "chat/$peerCode?voice=$startVoiceRecord"
}

private data class MainTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val mainTabs = listOf(
    MainTab(HamAvaRoutes.HOME, "خانه", Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    MainTab(HamAvaRoutes.DIALER, "شماره‌گیر", Icons.Rounded.Dialpad, Icons.Outlined.Dialpad, "nav_dialer"),
    MainTab(HamAvaRoutes.VOICEMAIL, "صوتی", Icons.Rounded.Voicemail, Icons.Outlined.Voicemail, "nav_voicemail"),
    MainTab(HamAvaRoutes.SETTINGS, "تنظیمات", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings"),
)

@Composable
fun HamAvaApp(
    isRegistered: Boolean,
    unreadMissedCount: Int,
    pendingChatPeer: String?,
    openVoicemailRequest: Boolean,
    onConsumeDeepLinks: () -> Unit,
    onRegistered: () -> Unit,
    onInitiateCall: (peerCode: String) -> Unit,
    pendingStageFourCallPeer: String?,
    onDismissStageFourCallNotice: () -> Unit,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showChrome = currentRoute in mainTabs.map { it.route }

    LaunchedEffect(isRegistered, pendingChatPeer, openVoicemailRequest) {
        if (!isRegistered) return@LaunchedEffect
        when {
            !pendingChatPeer.isNullOrBlank() -> {
                navController.navigate(HamAvaRoutes.chatRoute(pendingChatPeer, false))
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
                                    val showBadge = tab.route == HamAvaRoutes.VOICEMAIL && unreadMissedCount > 0
                                    BadgedBox(
                                        badge = {
                                            if (showBadge) {
                                                Badge { Text(unreadMissedCount.toString()) }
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
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (showChrome && useRail) {
                    NavigationRail {
                        mainTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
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
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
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
                                onInitiateCall = onInitiateCall,
                            )
                        }

                        composable(HamAvaRoutes.DIALER) {
                            DialerScreen(
                                onInitiateCall = onInitiateCall,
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
                                onInitiateCall = onInitiateCall,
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
                                onInitiateCall = onInitiateCall,
                            )
                        }
                    }
                }
            }
        }
    }

    pendingStageFourCallPeer?.let { targetPeer ->
        AlertDialog(
            onDismissRequest = onDismissStageFourCallNotice,
            title = { Text("تماس صوتی با $targetPeer") },
            text = {
                Text("موتور تماس صوتی WebRTC و صفحه تمام‌صفحه Telecom API در مرحله ۴ متصل می‌شوند. در حال حاضر می‌توانید پیام متنی یا پیام صوتی رمزنگاری‌شده ارسال کنید.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDismissStageFourCallNotice()
                        navController.navigate(HamAvaRoutes.chatRoute(targetPeer, true))
                    },
                ) {
                    Text("ارسال پیام صوتی")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissStageFourCallNotice) {
                    Text("بستن")
                }
            },
        )
    }
}
