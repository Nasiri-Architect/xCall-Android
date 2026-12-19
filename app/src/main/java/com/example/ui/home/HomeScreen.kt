// app/src/main/java/com/example/ui/home/HomeScreen.kt
package com.example.ui.home

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.runtime.setValue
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
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedSection by remember { mutableIntStateOf(0) } // 0=مخاطبین، 1=درخواست‌ها، 2=تماس‌ها
    var showAddDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ContactEntity?>(null) }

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
                Icon(Icons.Rounded.PersonAdd, contentDescription = "افزودن مخاطب")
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
                        android.widget.Toast.makeText(context, "کد شما کپی شد", android.widget.Toast.LENGTH_SHORT).show()
                    },
                    onShare = { shareCode(context, state.myCode) },
                    onReconnect = {
                        RelayConnectionService.reconnect(context)
                        viewModel.refreshContacts()
                    },
                )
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
                        label = { Text("مخاطبین (${FormatUtils.toPersianDigits(state.contacts.size.toString())})") },
                        modifier = Modifier.testTag("tab_contacts"),
                    )
                    FilterChip(
                        selected = selectedSection == 1,
                        onClick = { selectedSection = 1 },
                        label = {
                            val reqCount = state.incomingRequests.size
                            val suffix = if (reqCount > 0) " (${FormatUtils.toPersianDigits(reqCount.toString())})" else ""
                            Text("درخواست‌ها$suffix")
                        },
                        modifier = Modifier.testTag("tab_requests"),
                    )
                    FilterChip(
                        selected = selectedSection == 2,
                        onClick = { selectedSection = 2 },
                        label = { Text("تماس‌ها") },
                        modifier = Modifier.testTag("tab_recent_calls"),
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(onClick = viewModel::refreshContacts) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "به‌روزرسانی",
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
                                title = "هنوز مخاطبی اضافه نشده",
                                subtitle = "کد ۵ حرفی خود را با خانواده و دوستان به اشتراک بگذارید یا با دکمه پایین کد آن‌ها را وارد کنید.",
                            )
                        }
                    } else {
                        items(state.contacts, key = { it.code }) { contact ->
                            ContactRowCard(
                                contact = contact,
                                lastMessage = state.lastMessagesByPeer[contact.code],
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
                                title = "درخواست در انتظاری نیست",
                                subtitle = "درخواست‌های دریافتی، ارسالی و لیست افراد مسدود در این بخش نمایش داده می‌شوند.",
                            )
                        }
                    } else {
                        if (state.incomingRequests.isNotEmpty()) {
                            item {
                                Text(
                                    text = "درخواست‌های ورودی",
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
                                    text = "درخواست‌های ارسالی (در انتظار تأیید)",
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
                                            text = "در انتظار",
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
                                    text = "کاربران مسدودشده",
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
                                            Text("رفع مسدودیت")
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
                                title = "تاریخچه تماس خالی است",
                                subtitle = "تماس‌های ورودی، خروجی و بی‌پاسخ شما اینجا ذخیره می‌شوند.",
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
    val cardGradient = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.secondary,
        ),
    )

    val (statusText, dotColor) = when (wsState) {
        WsConnectionState.Connected -> "متصل و آماده دریافت" to StatusOnline
        WsConnectionState.Connecting -> "در حال اتصال..." to MaterialTheme.colorScheme.tertiaryContainer
        is WsConnectionState.Reconnecting -> "اتصال مجدد (${FormatUtils.toPersianDigits(wsState.attempt.toString())})" to MaterialTheme.colorScheme.tertiaryContainer
        WsConnectionState.Disconnected -> "قطع ارتباط" to CallDanger
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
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
                    text = "کد اختصاصی من",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                )

                Surface(
                    onClick = onReconnect,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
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
                            color = MaterialTheme.colorScheme.onPrimary,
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
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 6.sp,
                        color = MaterialTheme.colorScheme.onPrimary,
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
                            contentDescription = "کپی کد",
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier.testTag("share_code_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "اشتراک‌گذاری کد",
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }

            if (pendingOutboxCount > 0) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${FormatUtils.toPersianDigits(pendingOutboxCount.toString())} پیام در صف ارسال آفلاین است",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                )
            }
        }
    }
}

@Composable
private fun ContactRowCard(
    contact: ContactEntity,
    lastMessage: MessageEntity?,
    onOpenChat: () -> Unit,
    onCall: () -> Unit,
    onRename: () -> Unit,
    onBlock: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenChat)
            .testTag("contact_card_${contact.code}"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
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
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = contact.displayName.take(2),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = contact.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
                }
                val subtitle = when {
                    lastMessage != null -> when (lastMessage.kind) {
                        MessageEntity.KIND_VOICE -> "پیام صوتی"
                        MessageEntity.KIND_FILE -> lastMessage.fileName ?: "فایل پیوست"
                        else -> lastMessage.text.orEmpty()
                    }
                    else -> FormatUtils.formatLastSeen(contact.isOnline, contact.lastSeen)
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(onClick = onCall, modifier = Modifier.testTag("call_contact_${contact.code}")) {
                Icon(Icons.Rounded.Call, contentDescription = "تماس صوتی", tint = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = onOpenChat, modifier = Modifier.testTag("chat_contact_${contact.code}")) {
                Icon(Icons.Rounded.Chat, contentDescription = "پیام", tint = MaterialTheme.colorScheme.secondary)
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "گزینه‌های بیشتر")
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("تغییر نام محلی") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = { menuExpanded = false; onRename() },
                    )
                    DropdownMenuItem(
                        text = { Text("مسدود کردن") },
                        leadingIcon = { Icon(Icons.Rounded.Block, contentDescription = null) },
                        onClick = { menuExpanded = false; onBlock() },
                    )
                    DropdownMenuItem(
                        text = { Text("حذف مخاطب", color = CallDanger) },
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
                    text = "درخواست افزودن به مخاطبین",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                )
            }
            IconButton(onClick = onAccept) {
                Icon(Icons.Rounded.Check, contentDescription = "قبول", tint = StatusOnline)
            }
            IconButton(onClick = onReject) {
                Icon(Icons.Rounded.Close, contentDescription = "رد", tint = CallDanger)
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
    val isMissed = callLog.outcome == CallLogEntity.OUTCOME_MISSED_OFFLINE ||
        callLog.outcome == CallLogEntity.OUTCOME_MISSED_NO_ANSWER
    val icon = when {
        isMissed -> Icons.Rounded.CallMissed
        callLog.direction == CallLogEntity.DIR_INCOMING -> Icons.Rounded.CallReceived
        else -> Icons.Rounded.CallMade
    }
    val tint = if (isMissed) CallDanger else MaterialTheme.colorScheme.primary
    val outcomeFa = when (callLog.outcome) {
        CallLogEntity.OUTCOME_MISSED_OFFLINE -> "بی‌پاسخ (آفلاین)"
        CallLogEntity.OUTCOME_MISSED_NO_ANSWER -> "بی‌پاسخ"
        CallLogEntity.OUTCOME_REJECTED -> "رد شده"
        CallLogEntity.OUTCOME_BUSY -> "مشغول"
        CallLogEntity.OUTCOME_CANCELLED -> "لغو شده"
        else -> "مدت ${FormatUtils.formatDurationSeconds(callLog.durationSeconds)}"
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
                    text = "$outcomeFa • ${FormatUtils.formatTimeShort(callLog.timestamp)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (isMissed) {
                TextButton(onClick = onLeaveVoice) {
                    Text("پیام صوتی")
                }
            }
            IconButton(onClick = onCallAgain) {
                Icon(Icons.Rounded.Call, contentDescription = "تماس مجدد", tint = MaterialTheme.colorScheme.primary)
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
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("افزودن مخاطب جدید") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "کد ۵ حرفی مخاطب را وارد کنید (حروف O, I, L و اعداد 0, 1 مجاز نیستند).",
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
                Text("ارسال درخواست")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        },
    )
}

@Composable
private fun RenameContactDialog(
    contact: ContactEntity,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var alias by remember { mutableStateOf(contact.localAlias.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("نام محلی مخاطب") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "این نام فقط روی گوشی شما ذخیره می‌شود و هرگز به سرور ارسال نخواهد شد.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = alias,
                    onValueChange = { alias = it },
                    singleLine = true,
                    label = { Text("نام دلخواه") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(alias) }) { Text("ذخیره") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        },
    )
}

private fun copyCodeToClipboard(context: Context, code: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("HamAva Code", code))
}

private fun shareCode(context: Context, code: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, "کد من در هم‌آوا: $code")
    }
    context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری کد هم‌آوا"))
}
