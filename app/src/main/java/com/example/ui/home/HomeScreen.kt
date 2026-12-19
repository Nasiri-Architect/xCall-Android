// app/src/main/java/com/example/ui/home/HomeScreen.kt
package com.example.ui.home

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallMade
import androidx.compose.material.icons.rounded.CallMissed
import androidx.compose.material.icons.rounded.CallReceived
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.data.db.CallLogEntity
import com.example.core.data.db.ContactEntity
import com.example.core.data.db.ContactRequestEntity
import com.example.core.data.db.MessageEntity
import com.example.core.model.UserCode
import com.example.core.service.RelayConnectionService
import com.example.core.service.WsConnectionState
import com.example.core.util.FormatUtils
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.CallDanger
import com.example.ui.theme.StatusOffline
import com.example.ui.theme.StatusOnline

@Composable
fun HomeScreen(
    onOpenChat: (peerCode: String, startVoiceRecord: Boolean) -> Unit,
    onInitiateCall: (peerCode: String) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedSection by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ContactEntity?>(null) }
    var askedNotifOnce by rememberSaveable { mutableStateOf(false) }
    var hasNotifPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED,
        )
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotifPermission = granted
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission && !askedNotifOnce) {
            askedNotifOnce = true
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(state.statusBanner) {
        state.statusBanner?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_contact_fab"),
            ) {
                Icon(Icons.Rounded.PersonAdd, contentDescription = strings.addContact)
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("home_screen"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                MyIdentityCodeCard(
                    code = state.myCode,
                    wsState = state.wsState,
                    pendingOutboxCount = state.pendingOutboxCount,
                    onCopy = {
                        copyCodeToClipboard(context, state.myCode)
                        android.widget.Toast.makeText(context, strings.copiedToast, android.widget.Toast.LENGTH_SHORT).show()
                    },
                    onShare = {
                        shareCode(
                            context = context,
                            text = strings.shareIdMessage(state.myCode),
                            chooserTitle = strings.shareIdChooser,
                        )
                    },
                    onReconnect = {
                        RelayConnectionService.reconnect(context)
                        viewModel.refreshContacts()
                    },
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                item {
                    NotificationsPromptCard(
                        hint = strings.notifPermissionHint,
                        buttonLabel = strings.enableNotifications,
                        onAllow = {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        },
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = selectedSection == 0,
                        onClick = { selectedSection = 0 },
                        label = { Text(strings.tabContacts(state.contacts.size)) },
                        modifier = Modifier.testTag("tab_contacts"),
                    )
                    FilterChip(
                        selected = selectedSection == 1,
                        onClick = { selectedSection = 1 },
                        label = { Text(strings.tabRequests(state.incomingRequests.size)) },
                        modifier = Modifier.testTag("tab_requests"),
                    )
                    FilterChip(
                        selected = selectedSection == 2,
                        onClick = { selectedSection = 2 },
                        label = { Text(strings.tabCalls) },
                        modifier = Modifier.testTag("tab_recent_calls"),
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(onClick = viewModel::refreshContacts) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = strings.refresh,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            when (selectedSection) {
                0 -> {
                    if (state.contacts.isEmpty()) {
                        item {
                            EmptySectionCard(
                                title = strings.emptyContactsTitle,
                                subtitle = strings.emptyContactsSubtitle,
                            )
                        }
                    } else {
                        val orderedContacts = state.contacts.sortedWith(
                            compareByDescending<ContactEntity> { (state.unreadCountsByPeer[it.code] ?: 0) > 0 }
                                .thenByDescending { state.lastMessagesByPeer[it.code]?.timestamp ?: 0L }
                                .thenByDescending { it.isOnline },
                        )
                        items(orderedContacts, key = { it.code }) { contact ->
                            ContactRowCard(
                                contact = contact,
                                lastMessage = state.lastMessagesByPeer[contact.code],
                                unreadCount = state.unreadCountsByPeer[contact.code] ?: 0,
                                onOpenChat = { onOpenChat(contact.code, false) },
                                onCall = { onInitiateCall(contact.code) },
                                onRename = { renameTarget = contact },
                                onBlock = { viewModel.blockContact(contact.code) },
                                onDelete = { viewModel.deleteContact(contact.code) },
                            )
                        }
                    }
                }

                1 -> {
                    if (state.incomingRequests.isEmpty() && state.outgoingRequests.isEmpty() && state.blockedContacts.isEmpty()) {
                        item {
                            EmptySectionCard(
                                title = strings.emptyRequestsTitle,
                                subtitle = strings.emptyRequestsSubtitle,
                            )
                        }
                    } else {
                        if (state.incomingRequests.isNotEmpty()) {
                            item {
                                Text(
                                    text = strings.incomingRequests,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            items(state.incomingRequests, key = { "in_${it.code}" }) { req ->
                                IncomingRequestCard(
                                    request = req,
                                    onAccept = { viewModel.acceptRequest(req.code) },
                                    onReject = { viewModel.rejectRequest(req.code) },
                                )
                            }
                        }
                        if (state.outgoingRequests.isNotEmpty()) {
                            item {
                                Text(
                                    text = strings.outgoingRequests,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                            items(state.outgoingRequests, key = { "out_${it.code}" }) { req ->
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                            Text(
                                                text = req.code,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                        Spacer(modifier = Modifier.weight(1f))
                                        Text(
                                            text = strings.pendingLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                        if (state.blockedContacts.isNotEmpty()) {
                            item {
                                Text(
                                    text = strings.blockedUsers,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CallDanger,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                            items(state.blockedContacts, key = { "blk_${it.code}" }) { blocked ->
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = blocked.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(onClick = { viewModel.unblockContact(blocked.code) }) {
                                            Text(strings.unblock)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    if (state.recentCalls.isEmpty()) {
                        item {
                            EmptySectionCard(
                                title = strings.emptyCallsTitle,
                                subtitle = strings.emptyCallsSubtitle,
                            )
                        }
                    } else {
                        items(state.recentCalls, key = { it.callId }) { log ->
                            val peer = state.contacts.firstOrNull { it.code == log.peerCode }
                            RecentCallCard(
                                callLog = log,
                                displayName = peer?.displayName ?: log.peerCode,
                                onCallAgain = { onInitiateCall(log.peerCode) },
                                onLeaveVoice = { onOpenChat(log.peerCode, true) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddContactDialog(
            onDismiss = { showAddDialog = false },
            onSubmit = { code ->
                viewModel.sendContactRequest(code)
                showAddDialog = false
            },
        )
    }

    renameTarget?.let { target ->
        RenameContactDialog(
            contact = target,
            onDismiss = { renameTarget = null },
            onSave = { newAlias ->
                viewModel.setLocalAlias(target.code, newAlias)
                renameTarget = null
            },
        )
    }
}

@Composable
private fun MyIdentityCodeCard(
    code: String,
    wsState: WsConnectionState,
    pendingOutboxCount: Int,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onReconnect: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current

    val cardGradient = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.surfaceVariant,
        ),
    )

    val (statusText, dotColor) = when (wsState) {
        WsConnectionState.Connected -> strings.statusConnected to StatusOnline
        WsConnectionState.Connecting -> strings.statusConnecting to MaterialTheme.colorScheme.primary
        is WsConnectionState.Reconnecting -> strings.statusReconnecting(wsState.attempt) to MaterialTheme.colorScheme.primary
        WsConnectionState.Disconnected -> strings.statusDisconnected to CallDanger
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(cardGradient)
            .padding(20.dp)
            .testTag("my_code_card"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = strings.myIdLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                )

                Surface(
                    onClick = onReconnect,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(50),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = code.ifEmpty { "-----" },
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 6.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.testTag("my_user_code_text"),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier.testTag("copy_code_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = strings.copy,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier.testTag("share_code_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = strings.share,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            if (pendingOutboxCount > 0) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = strings.pendingQueueNotice(pendingOutboxCount).let {
                        FormatUtils.localizeDigits(it, language)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                )
            }
        }
    }
}

@Composable
private fun NotificationsPromptCard(
    hint: String,
    buttonLabel: String,
    onAllow: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.NotificationsActive,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onAllow,
                modifier = Modifier.testTag("enable_notifications_button"),
            ) {
                Text(buttonLabel, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ContactRowCard(
    contact: ContactEntity,
    lastMessage: MessageEntity?,
    unreadCount: Int,
    onOpenChat: () -> Unit,
    onCall: () -> Unit,
    onRename: () -> Unit,
    onBlock: () -> Unit,
    onDelete: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    var menuExpanded by remember { mutableStateOf(false) }
    val hasUnread = unreadCount > 0

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenChat)
            .testTag("contact_card_${contact.code}"),
        shape = RoundedCornerShape(22.dp),
        border = if (hasUnread) {
            BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
        } else {
            null
        },
        colors = CardDefaults.cardColors(
            containerColor = if (hasUnread) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.30f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(contentAlignment = Alignment.BottomEnd) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (hasUnread) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = contact.displayName.take(2),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.Medium,
                        color = if (hasUnread) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                    )
                }
                Box(
                    modifier = Modifier
                        .size(13.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.background)
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(if (contact.isOnline) StatusOnline else StatusOffline),
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = contact.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (!contact.localAlias.isNullOrBlank()) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = contact.code,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (hasUnread) {
                        val badgeLabel = if (unreadCount > 99) "99+" else FormatUtils.localizeDigits(unreadCount.toString(), language)
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = CircleShape,
                            modifier = Modifier.testTag("unread_badge_${contact.code}"),
                        ) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                val subtitle = when {
                    lastMessage != null -> when (lastMessage.kind) {
                        MessageEntity.KIND_VOICE -> strings.voiceMessageLabel
                        MessageEntity.KIND_FILE -> lastMessage.fileName ?: strings.attachmentLabel
                        else -> lastMessage.text.orEmpty()
                    }
                    else -> FormatUtils.formatLastSeen(contact.isOnline, contact.lastSeen, language)
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (hasUnread) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (hasUnread) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(onClick = onCall, modifier = Modifier.testTag("call_contact_${contact.code}")) {
                Icon(Icons.Rounded.Call, contentDescription = strings.voiceCall, tint = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = onOpenChat, modifier = Modifier.testTag("chat_contact_${contact.code}")) {
                Icon(Icons.Rounded.Chat, contentDescription = strings.message, tint = MaterialTheme.colorScheme.secondary)
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = strings.moreOptions)
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text(strings.renameLocal) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = { menuExpanded = false; onRename() },
                    )
                    DropdownMenuItem(
                        text = { Text(strings.blockUser) },
                        leadingIcon = { Icon(Icons.Rounded.Block, contentDescription = null) },
                        onClick = { menuExpanded = false; onBlock() },
                    )
                    DropdownMenuItem(
                        text = { Text(strings.deleteContact, color = CallDanger) },
                        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = CallDanger) },
                        onClick = { menuExpanded = false; onDelete() },
                    )
                }
            }
        }
    }
}

@Composable
private fun IncomingRequestCard(
    request: ContactRequestEntity,
    onAccept: () -> Unit,
    onReject: () -> Unit,
) {
    val strings = LocalAppStrings.current
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = request.code,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Text(
                    text = strings.requestAddSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                )
            }
            IconButton(onClick = onAccept) {
                Icon(Icons.Rounded.Check, contentDescription = strings.accept, tint = StatusOnline)
            }
            IconButton(onClick = onReject) {
                Icon(Icons.Rounded.Close, contentDescription = strings.reject, tint = CallDanger)
            }
        }
    }
}

@Composable
private fun RecentCallCard(
    callLog: CallLogEntity,
    displayName: String,
    onCallAgain: () -> Unit,
    onLeaveVoice: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val isMissed = callLog.outcome == CallLogEntity.OUTCOME_MISSED_OFFLINE ||
        callLog.outcome == CallLogEntity.OUTCOME_MISSED_NO_ANSWER
    val icon = when {
        isMissed -> Icons.Rounded.CallMissed
        callLog.direction == CallLogEntity.DIR_INCOMING -> Icons.Rounded.CallReceived
        else -> Icons.Rounded.CallMade
    }
    val tint = if (isMissed) CallDanger else MaterialTheme.colorScheme.primary
    val outcomeText = when (callLog.outcome) {
        CallLogEntity.OUTCOME_MISSED_OFFLINE -> strings.missedOffline
        CallLogEntity.OUTCOME_MISSED_NO_ANSWER -> strings.missed
        CallLogEntity.OUTCOME_REJECTED -> strings.rejected
        CallLogEntity.OUTCOME_BUSY -> strings.busy
        CallLogEntity.OUTCOME_CANCELLED -> strings.cancelled
        else -> strings.callDuration(FormatUtils.formatDurationSeconds(callLog.durationSeconds, language))
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(displayName, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "$outcomeText • ${FormatUtils.formatTimeShort(callLog.timestamp, language)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (isMissed) {
                TextButton(onClick = onLeaveVoice) {
                    Text(strings.voiceMessageLabel)
                }
            }
            IconButton(onClick = onCallAgain) {
                Icon(Icons.Rounded.Call, contentDescription = strings.callAgain, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun EmptySectionCard(title: String, subtitle: String) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AddContactDialog(
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    val strings = LocalAppStrings.current
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.addContactTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.addContactHint,
                    style = MaterialTheme.typography.bodyMedium,
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = UserCode.normalize(it) },
                        singleLine = true,
                        placeholder = { Text("R9T4W") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_contact_code_input"),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(code) },
                enabled = UserCode.isValid(code),
                modifier = Modifier.testTag("submit_add_contact_button"),
            ) {
                Text(strings.sendRequest)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}

@Composable
private fun RenameContactDialog(
    contact: ContactEntity,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val strings = LocalAppStrings.current
    var alias by remember { mutableStateOf(contact.localAlias.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.renameTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.renameHint,
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = alias,
                    onValueChange = { alias = it },
                    singleLine = true,
                    label = { Text(strings.nicknameLabel) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(alias) }) { Text(strings.save) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}

private fun copyCodeToClipboard(context: Context, code: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("xCall ID", code))
}

private fun shareCode(context: Context, text: String, chooserTitle: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, chooserTitle))
}
