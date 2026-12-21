// app/src/main/java/com/example/ui/social/StoriesComponents.kt
package com.example.ui.social

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.core.data.db.ContactEntity
import com.example.core.data.db.StoryEntity
import com.example.core.util.FormatUtils
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.CallDanger
import java.io.File

private val StoryColorPresets = listOf(
    "#0E7490",
    "#1D4ED8",
    "#047857",
    "#6D28D9",
    "#BE123C",
)

private fun parseStoryColor(hex: String): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(Color(0xFF0E7490))

@Composable
fun StoriesBar(
    myCode: String,
    myDisplayName: String = "",
    myAvatarPath: String = "",
    stories: List<StoryEntity>,
    contacts: List<ContactEntity>,
    onAddStory: () -> Unit,
    onOpenAuthorStories: (List<StoryEntity>) -> Unit,
) {
    val strings = LocalAppStrings.current
    val myStories = remember(stories) { stories.filter { it.isMine } }
    val groupedOthers = remember(stories) {
        stories.filter { !it.isMine }.groupBy { it.authorCode }.entries.toList()
    }

    LazyRow(
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("stories_bar"),
    ) {
        item(key = "my_story") {
            val hasMine = myStories.isNotEmpty()
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(68.dp)
                    .clickable {
                        if (hasMine) onOpenAuthorStories(myStories) else onAddStory()
                    },
            ) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    val ringBrush = if (hasMine) {
                        Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary))
                    } else {
                        Brush.linearGradient(listOf(MaterialTheme.colorScheme.outlineVariant, MaterialTheme.colorScheme.outlineVariant))
                    }
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .border(2.5.dp, ringBrush, CircleShape)
                            .padding(4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        val previewFile = myStories.lastOrNull()?.localFilePath?.let { File(it) }?.takeIf { it.exists() }
                        val myAvatarFile = remember(myAvatarPath) {
                            myAvatarPath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
                        }
                        when {
                            previewFile != null -> AsyncImage(
                                model = previewFile,
                                contentDescription = strings.yourStory,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            myAvatarFile != null -> AsyncImage(
                                model = myAvatarFile,
                                contentDescription = strings.yourStory,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            else -> Text(
                                text = FormatUtils.extractInitials(myDisplayName, myCode).ifBlank { "+" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .border(1.5.dp, MaterialTheme.colorScheme.background, CircleShape)
                            .clickable(onClick = onAddStory),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = strings.addStory, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp))
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = strings.yourStory,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        items(groupedOthers, key = { it.key }) { (authorCode, authorStories) ->
            val contact = contacts.firstOrNull { it.code == authorCode }
            val name = contact?.displayName ?: authorCode
            val hasUnviewed = authorStories.any { !it.isViewed }
            val ringColor = if (hasUnviewed) {
                Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary))
            } else {
                Brush.linearGradient(listOf(MaterialTheme.colorScheme.outlineVariant, MaterialTheme.colorScheme.outlineVariant))
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(68.dp)
                    .clickable { onOpenAuthorStories(authorStories) },
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .border(2.5.dp, ringColor, CircleShape)
                        .padding(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    val previewFile = authorStories.lastOrNull()?.localFilePath?.let { File(it) }?.takeIf { it.exists() }
                    val peerAvatarFile = remember(contact?.remoteAvatarPath) {
                        contact?.remoteAvatarPath?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
                    }
                    when {
                        previewFile != null -> AsyncImage(
                            model = previewFile,
                            contentDescription = name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        peerAvatarFile != null -> AsyncImage(
                            model = peerAvatarFile,
                            contentDescription = name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        else -> Text(
                            text = FormatUtils.extractInitials(name, authorCode),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun CreateStoryDialog(
    onDismiss: () -> Unit,
    onPostText: (String, String) -> Unit,
    onPostPhoto: (Uri, String?) -> Unit,
) {
    val strings = LocalAppStrings.current
    var tab by remember { mutableIntStateOf(0) }
    var textContent by remember { mutableStateOf("") }
    var selectedColor by remember { mutableStateOf(StoryColorPresets.first()) }
    var selectedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var photoCaption by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri -> if (uri != null) selectedPhotoUri = uri }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.addStory) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryTabRow(selectedTabIndex = tab) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(strings.storyTextTab) })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(strings.storyPhotoTab) })
                }

                if (tab == 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(parseStoryColor(selectedColor))
                            .padding(12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = textContent.ifBlank { strings.storyTextPlaceholder },
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )
                    }
                    OutlinedTextField(
                        value = textContent,
                        onValueChange = { textContent = it.take(220) },
                        placeholder = { Text(strings.storyTextPlaceholder) },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StoryColorPresets.forEach { hex ->
                            val isSelected = selectedColor == hex
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(parseStoryColor(hex))
                                    .border(
                                        width = if (isSelected) 2.5.dp else 0.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                        shape = CircleShape,
                                    )
                                    .clickable { selectedColor = hex },
                            )
                        }
                    }
                } else {
                    if (selectedPhotoUri != null) {
                        AsyncImage(
                            model = selectedPhotoUri,
                            contentDescription = strings.storyPhotoTab,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(16.dp)),
                        )
                    }
                    OutlinedButton(
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.pickStoryPhoto)
                    }
                    OutlinedTextField(
                        value = photoCaption,
                        onValueChange = { photoCaption = it.take(160) },
                        placeholder = { Text(strings.storyCaptionPlaceholder) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Text(
                    text = strings.storyExpiresHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (tab == 0) {
                        onPostText(textContent, selectedColor)
                    } else {
                        selectedPhotoUri?.let { onPostPhoto(it, photoCaption) }
                    }
                    onDismiss()
                },
                enabled = if (tab == 0) textContent.isNotBlank() else selectedPhotoUri != null,
            ) {
                Text(strings.postStory)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}

@Composable
fun StoryViewerDialog(
    stories: List<StoryEntity>,
    authorName: String,
    onMarkViewed: (String) -> Unit,
    onSavePhoto: (StoryEntity) -> Unit,
    onDeleteStory: (StoryEntity) -> Unit,
    onReply: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    if (stories.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    var index by remember { mutableIntStateOf(0) }
    val current = stories[index.coerceIn(0, stories.lastIndex)]

    LaunchedEffect(current.storyId) {
        onMarkViewed(current.storyId)
    }

    val photoFile = current.localFilePath?.let { File(it) }?.takeIf { it.exists() }
    val bgColor = parseStoryColor(current.bgColorHex)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (photoFile != null) Color.Black else bgColor),
        ) {
            if (photoFile != null) {
                AsyncImage(
                    model = photoFile,
                    contentDescription = current.text ?: authorName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Left / right tap navigation areas
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable { if (index > 0) index-- },
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable {
                            if (index < stories.lastIndex) index++ else onDismiss()
                        },
                )
            }

            // Centered text story or bottom photo caption
            if (photoFile == null && !current.text.isNullOrBlank()) {
                Text(
                    text = current.text,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 28.dp),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.28f))
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    stories.forEachIndexed { idx, _ ->
                        LinearProgressIndicator(
                            progress = { if (idx <= index) 1f else 0f },
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.3f),
                            modifier = Modifier.weight(1f).height(3.dp).clip(CircleShape),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(authorName, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                        Text(
                            text = FormatUtils.formatTimeShort(current.createdAt, language),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f),
                        )
                    }
                    if (photoFile != null) {
                        IconButton(onClick = { onSavePhoto(current) }) {
                            Icon(Icons.Rounded.SaveAlt, contentDescription = strings.saveToStorage, tint = Color.White)
                        }
                    }
                    if (current.isMine) {
                        IconButton(onClick = { onDeleteStory(current); onDismiss() }) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = strings.deleteStory, tint = CallDanger)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = strings.close, tint = Color.White)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color.Black.copy(alpha = 0.4f))
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (photoFile != null && !current.text.isNullOrBlank()) {
                    Text(
                        text = current.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                if (!current.isMine) {
                    Button(
                        onClick = { onDismiss(); onReply(current.authorCode) },
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.replyStory)
                    }
                }
            }
        }
    }
}
