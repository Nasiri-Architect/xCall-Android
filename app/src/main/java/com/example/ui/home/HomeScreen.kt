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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallMade
import androidx.compose.material.icons.rounded.CallMissed
import androidx.compose.material.icons.rounded.CallReceived
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.data.db.CallLogEntity
import com.example.core.data.db.ContactEntity
import com.example.core.data.db.ContactRequestEntity
import com.example.core.data.db.GroupEntity
import com.example.core.data.db.MessageEntity
import com.example.core.data.db.StoryEntity
import com.example.core.model.UserCode
import com.example.core.service.RelayConnectionService
import com.example.core.service.WsConnectionState
import com.example.core.util.FormatUtils
import com.example.ui.components.UserAvatar
import com.example.ui.components.UserCodeVisualTransformation
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.social.CreateStoryDialog
import com.example.ui.social.StoriesBar
import com.example.ui.social.StoryViewerDialog
import com.example.ui.theme.CallDanger
import com.example.ui.theme.StatusOffline
import com.example.ui.theme.StatusOnline
import java.io.File

@Composable
fun HomeScreen(
    onOpenChat: (peerCode: String, startVoiceRecord: Boolean) -> Unit,
    onOpenGroup: (groupId: String) -> Unit,
    onInitiateCall: (peerCode: String) -> Unit,
    onInitiateVideoCall: (peerCode: String) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedSection by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showCreateStoryDialog by remember { mutableStateOf(false) }
    var activeStoriesToView by remember { mutableStateOf<List<StoryEntity>?>(null) }
    var renameTarget by remember { mutableStateOf<ContactEntity?>(null) }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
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

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.purgeExpiredStories()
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
                onClick = {
                    if (selectedSection == 3) showCreateGroupDialog = true else showAddDialog = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_contact_fab"),
            ) {
                Icon(
                    imageVector = if (selectedSection == 3) Icons.Rounded.GroupAdd else Icons.Rounded.PersonAdd,
                    contentDescription = if (selectedSection == 3) strings.createGroupOrChannel else strings.addContact,
                )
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
                    displayName = state.myDisplayName,
                    avatarPath = state.myAvatarPath,
                    wsState = state.wsState,
                    pendingOutboxCount = state.pendingOutboxCount,
                    onCopy = {
                        copyCodeToClipboard(context, UserCode.format(state.myCode))
                        android.widget.Toast.makeText(context, strings.copiedToast, android.widget.Toast.LENGTH_SHORT).show()
                    },
                    onShare = {
                        shareCode(
                            context = context,
                            text = strings.shareIdMessage(UserCode.format(state.myCode)),
                            chooserTitle = strings.shareIdChooser,
                        )
                    },
                    onReconnect = {
                        RelayConnectionService.reconnect(context)
                        viewModel.refreshContacts()
                    },
                    onEditProfile = {
                        showEditProfileDialog = true
                    },
                )
            }

            item {
                StoriesBar(
                    myCode = state.myCode,
                    myDisplayName = state.myDisplayName,
                    myAvatarPath = state.myAvatarPath,
                    stories = state.activeStories,
                    contacts = state.contacts,
                    onAddStory = { showCreateStoryDialog = true },
                    onOpenAuthorStories = { list -> activeStoriesToView = list },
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
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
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
                            selected = selectedSection == 3,
                            onClick = { selectedSection = 3 },
                            label = { Text("${strings.groupsAndChannels} (${state.groups.size})") },
                            modifier = Modifier.testTag("tab_groups"),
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
                    }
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
                                onVideoCall = { onInitiateVideoCall(contact.code) },
                                onRename = { renameTarget = contact },
                                onBlock = { viewModel.blockContact(contact.code) },
                                onDelete = { viewModel.deleteContact(contact.code) },
                            )
                        }
                    }
                }

                3 -> {
                    item {
                        OutlinedButton(
                            onClick = { showCreateGroupDialog = true },
                            modifier = Modifier.fillMaxWidth().testTag("create_group_button"),
                        ) {
                            Icon(Icons.Rounded.GroupAdd, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.createGroupOrChannel)
                        }
                    }
                    if (state.groups.isEmpty()) {
                        item {
                            EmptySectionCard(
                                title = strings.emptyGroupsTitle,
                                subtitle = strings.emptyGroupsSubtitle,
                            )
                        }
                    } else {
                        items(state.groups, key = { it.groupId }) { group ->
                            GroupRowCard(
                                group = group,
                                onClick = { onOpenGroup(group.groupId) },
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
                                                text = UserCode.format(req.code),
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

    if (showCreateGroupDialog) {
        CreateGroupDialog(
            contacts = state.contacts,
            onDismiss = { showCreateGroupDialog = false },
            onCreate = { name, desc, isChannel, members ->
                showCreateGroupDialog = false
                viewModel.createGroupOrChannel(name, desc, isChannel, members, onOpenGroup)
            },
        )
    }

    if (showCreateStoryDialog) {
        CreateStoryDialog(
            onDismiss = { showCreateStoryDialog = false },
            onPostText = { text, colorHex -> viewModel.postTextStory(text, colorHex) },
            onPostPhoto = { uri, caption -> viewModel.postPhotoStory(uri, caption) },
        )
    }

    activeStoriesToView?.let { list ->
        val first = list.firstOrNull()
        val authorName = if (first?.isMine == true) {
            strings.yourStory
        } else {
            state.contacts.firstOrNull { it.code == first?.authorCode }?.displayName ?: first?.authorCode.orEmpty()
        }
        StoryViewerDialog(
            stories = list,
            authorName = authorName,
            onMarkViewed = viewModel::markStoryViewed,
            onSavePhoto = { story ->
                viewModel.saveStoryPhotoToStorage(
                    context = context,
                    story = story,
                    savedMessage = strings.savedToStorageMsg,
                    failedMessage = strings.saveFailedMsg,
                )
            },
            onDeleteStory = { story -> viewModel.deleteStory(story.storyId) },
            onReply = { peer -> onOpenChat(peer, false) },
            onDismiss = { activeStoriesToView = null },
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

    if (showEditProfileDialog) {
        EditProfileDialog(
            myCode = state.myCode,
            initialFirstName = state.myFirstName,
            initialLastName = state.myLastName,
            initialBio = state.myBio,
            avatarPath = state.myAvatarPath,
            onDismiss = { showEditProfileDialog = false },
            onSaveProfile = { first, last, bio ->
                viewModel.saveMyProfile(first, last, bio, strings.profileSavedMsg)
                showEditProfileDialog = false
            },
            onPickAvatar = { uri ->
                viewModel.setMyAvatar(uri, strings.avatarUpdatedMsg, strings.avatarFailedMsg)
            },
            onRemoveAvatar = {
                viewModel.removeMyAvatar(strings.avatarRemovedMsg)
            },
        )
    }
}

@Composable
private fun GroupRowCard(
    group: GroupEntity,
    onClick: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val hasUnread = group.unreadCount > 0

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("group_card_${group.groupId}"),
        shape = RoundedCornerShape(22.dp),
        border = if (hasUnread) BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)) else null,
        colors = CardDefaults.cardColors(
            containerColor = if (hasUnread) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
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
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (group.isChannel) Icons.Rounded.Campaign else Icons.Rounded.Group,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = group.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = if (group.isChannel) strings.channelBadge else strings.groupBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    if (hasUnread) {
                        Surface(color = MaterialTheme.colorScheme.primary, shape = CircleShape) {
                            Text(
                                text = FormatUtils.localizeDigits(group.unreadCount.toString(), language),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Text(
                    text = group.lastMessagePreview.ifBlank {
                        FormatUtils.localizeDigits(strings.membersCount(group.memberCodes.size), language)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun CreateGroupDialog(
    contacts: List<ContactEntity>,
    onDismiss: () -> Unit,
    onCreate: (name: String, desc: String, isChannel: Boolean, memberCodes: List<String>) -> Unit,
) {
    val strings = LocalAppStrings.current
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var isChannel by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.createGroupOrChannel) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !isChannel,
                        onClick = { isChannel = false },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                    ) { Text(strings.typeGroup) }
                    SegmentedButton(
                        selected = isChannel,
                        onClick = { isChannel = true },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                    ) { Text(strings.typeChannel) }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.groupNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("create_group_name_input"),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(strings.groupDescLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (contacts.isNotEmpty()) {
                    Text(strings.selectMembers, style = MaterialTheme.typography.labelLarge)
                    Column(modifier = Modifier.height(140.dp)) {
                        LazyColumn {
                            items(contacts, key = { it.code }) { c ->
                                val checked = c.code in selected
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { if (checked) selected.remove(c.code) else selected.add(c.code) },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { if (it) selected.add(c.code) else selected.remove(c.code) },
                                    )
                                    Text(c.displayName, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, description, isChannel, selected.toList()) },
                enabled = name.isNotBlank(),
            ) { Text(strings.createAction) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}

@Composable
private fun MyIdentityCodeCard(
    code: String,
    displayName: String,
    avatarPath: String,
    wsState: WsConnectionState,
    pendingOutboxCount: Int,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onReconnect: () -> Unit,
    onEditProfile: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val hasName = displayName.isNotBlank()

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
            .padding(18.dp)
            .testTag("my_code_card"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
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

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEditProfile,
                        modifier = Modifier.testTag("edit_profile_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = strings.editProfile,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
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

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onEditProfile)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                UserAvatar(
                    avatarPath = avatarPath,
                    label = displayName.ifBlank { code },
                    size = 56.dp,
                    highlightBorder = true,
                    boldLabel = true,
                    contentDescription = strings.profilePhotoLabel,
                    onClick = onEditProfile,
                    modifier = Modifier.testTag("home_my_avatar"),
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (hasName) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("my_profile_name_text"),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = strings.myIdLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
                            )
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = UserCode.format(code).ifEmpty { UserCode.PLACEHOLDER },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 1.5.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
                                    modifier = Modifier.testTag("my_user_code_text"),
                                )
                            }
                        }
                    } else {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = UserCode.format(code).ifEmpty { UserCode.PLACEHOLDER },
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 2.5.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.testTag("my_user_code_text"),
                            )
                        }
                        Text(
                            text = strings.editProfile,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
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
private fun EditProfileDialog(
    myCode: String,
    initialFirstName: String,
    initialLastName: String,
    initialBio: String,
    avatarPath: String,
    onDismiss: () -> Unit,
    onSaveProfile: (firstName: String, lastName: String, bio: String) -> Unit,
    onPickAvatar: (android.net.Uri) -> Unit,
    onRemoveAvatar: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var firstName by remember(initialFirstName) { mutableStateOf(initialFirstName) }
    var lastName by remember(initialLastName) { mutableStateOf(initialLastName) }
    var bio by remember(initialBio) { mutableStateOf(initialBio) }
    val hasAvatar = avatarPath.isNotBlank() && File(avatarPath).exists()
    val previewLabel = listOf(firstName.trim(), lastName.trim())
        .filter { it.isNotEmpty() }
        .joinToString(" ")
        .ifBlank { myCode }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onPickAvatar(uri)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.editProfile) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    UserAvatar(
                        avatarPath = avatarPath,
                        label = previewLabel,
                        size = 64.dp,
                        highlightBorder = true,
                        boldLabel = true,
                        contentDescription = strings.profilePhotoLabel,
                        onClick = {
                            runCatching { photoPickerLauncher.launch(arrayOf("image/*")) }
                        },
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(
                            onClick = {
                                runCatching { photoPickerLauncher.launch(arrayOf("image/*")) }
                            },
                            modifier = Modifier.testTag("home_change_avatar_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoCamera,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.changePhoto)
                        }
                        if (hasAvatar) {
                            TextButton(
                                onClick = onRemoveAvatar,
                                modifier = Modifier.testTag("home_remove_avatar_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = null,
                                    tint = CallDanger,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.removePhoto, color = CallDanger)
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = firstName,
                    onValueChange = { firstName = it.take(60) },
                    label = { Text(strings.firstNameLabel) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_profile_first_name_input"),
                )
                OutlinedTextField(
                    value = lastName,
                    onValueChange = { lastName = it.take(60) },
                    label = { Text(strings.lastNameLabel) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_profile_last_name_input"),
                )
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it.take(180) },
                    label = { Text(strings.bioLabel) },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_profile_bio_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSaveProfile(firstName, lastName, bio) },
                modifier = Modifier.testTag("home_save_profile_button"),
            ) {
                Text(strings.saveProfile)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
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
    onVideoCall: () -> Unit,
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
            UserAvatar(
                avatarPath = contact.remoteAvatarPath,
                label = contact.displayName,
                size = 48.dp,
                containerColor = if (hasUnread) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                contentColor = if (hasUnread) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                },
                boldLabel = hasUnread,
                isOnline = contact.isOnline,
            )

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
                    if (!contact.localAlias.isNullOrBlank() || !contact.remoteName.isNullOrBlank()) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = UserCode.format(contact.code),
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
                        text = { Text(strings.videoCall) },
                        leadingIcon = { Icon(Icons.Rounded.Videocam, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        onClick = { menuExpanded = false; onVideoCall() },
                    )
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
            UserAvatar(
                avatarPath = request.senderAvatarPath,
                label = request.senderName?.takeIf { it.isNotBlank() } ?: request.code,
                size = 42.dp,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                val hasSenderName = !request.senderName.isNullOrBlank()
                if (hasSenderName) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = request.senderName.orEmpty(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = UserCode.format(request.code),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
                            )
                        }
                    }
                } else {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = UserCode.format(request.code),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Text(
                    text = request.senderBio?.takeIf { it.isNotBlank() } ?: strings.requestAddSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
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
                        visualTransformation = UserCodeVisualTransformation(),
                        placeholder = { Text(UserCode.EXAMPLE) },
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
    var alias by remember(contact.code, contact.localAlias, contact.remoteName) {
        mutableStateOf(contact.localAlias?.takeIf { it.isNotBlank() } ?: contact.remoteName.orEmpty())
    }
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
    cm.setPrimaryClip(ClipData.newPlainText("xMessenger ID", code))
}

private fun shareCode(context: Context, text: String, chooserTitle: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, chooserTitle))
}
