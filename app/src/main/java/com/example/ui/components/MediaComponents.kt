// app/src/main/java/com/example/ui/components/MediaComponents.kt
package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.core.util.FormatUtils
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.CallDanger
import java.io.File
import kotlin.math.roundToInt

/**
 * Telegram/WhatsApp-style translucent circular donut progress overlay for uploading images.
 */
@Composable
fun DonutUploadProgressOverlay(
    progress: Float,
    modifier: Modifier = Modifier,
    ringSize: Dp = 68.dp,
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val clamped = progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = tween(durationMillis = 120),
        label = "donut_upload_progress",
    )
    val pct = (animated * 100f).roundToInt().coerceIn(0, 100)
    val primaryColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.42f))
            .testTag("donut_upload_overlay"),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(ringSize)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.65f)),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(5.dp)) {
                val strokeWidth = 5.dp.toPx()
                val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
                // Background track ring
                drawArc(
                    color = Color.White.copy(alpha = 0.25f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
                // Progress sweep ring
                drawArc(
                    color = primaryColor,
                    startAngle = -90f,
                    sweepAngle = 360f * animated,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
            }
            Text(
                text = FormatUtils.localizeDigits(strings.uploadingLabel(pct), language),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
        }
    }
}

/**
 * Compact circular donut upload indicator for file and voice bubbles.
 */
@Composable
fun DonutUploadMiniProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    ringSize: Dp = 40.dp,
) {
    val language = LocalAppLanguage.current
    val clamped = progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = tween(durationMillis = 120),
        label = "donut_mini_progress",
    )
    val pct = (animated * 100f).roundToInt().coerceIn(0, 100)
    val primaryColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)

    Box(
        modifier = modifier
            .size(ringSize)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
            .testTag("donut_upload_mini"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(3.dp)) {
            val strokeWidth = 3.5.dp.toPx()
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
            drawArc(
                color = primaryColor,
                startAngle = -90f,
                sweepAngle = 360f * animated,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
        }
        Text(
            text = FormatUtils.localizeDigits("$pct", language),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Full-screen zoomable and pannable image viewer dialog with Save & Delete actions.
 */
@Composable
fun FullScreenImageViewerDialog(
    file: File,
    title: String,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            AsyncImage(
                model = file,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = newScale
                            offset = if (newScale > 1f) {
                                Offset(
                                    x = (offset.x + pan.x).coerceIn(-600f, 600f),
                                    y = (offset.y + pan.y).coerceIn(-800f, 800f),
                                )
                            } else {
                                Offset.Zero
                            }
                        }
                    }
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y,
                    ),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = strings.close, tint = Color.White)
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onSave) {
                    Icon(Icons.Rounded.SaveAlt, contentDescription = strings.saveToStorage, tint = Color.White)
                }
                IconButton(onClick = { onDelete(); onDismiss() }) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = strings.deleteForMe, tint = CallDanger)
                }
            }
        }
    }
}

data class ManagedMediaItem(
    val id: Long,
    val title: String,
    val mimeType: String?,
    val isVoice: Boolean,
    val sizeBytes: Long?,
    val durationMs: Long?,
    val timestamp: Long,
    val localFile: File?,
) {
    val isImage: Boolean get() = !isVoice && com.example.core.util.MediaStorageHelper.isImageMedia(mimeType, title)
    val isAudio: Boolean get() = isVoice || com.example.core.util.MediaStorageHelper.isAudioMedia(mimeType, title)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaManagerSheet(
    items: List<ManagedMediaItem>,
    onViewPhoto: (ManagedMediaItem) -> Unit,
    onPlayVoice: (ManagedMediaItem) -> Unit,
    onOpenFile: (ManagedMediaItem) -> Unit,
    onDownload: (ManagedMediaItem) -> Unit,
    onSaveToStorage: (ManagedMediaItem) -> Unit,
    onDeleteCompletely: (ManagedMediaItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    var tabIndex by remember { mutableIntStateOf(0) }

    val photos = remember(items) { items.filter { it.isImage } }
    val voices = remember(items) { items.filter { it.isAudio } }
    val files = remember(items) { items.filter { !it.isAudio && !it.isImage } }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(440.dp),
        ) {
            Text(
                text = strings.mediaManager,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )

            PrimaryTabRow(selectedTabIndex = tabIndex) {
                Tab(
                    selected = tabIndex == 0,
                    onClick = { tabIndex = 0 },
                    text = { Text("${strings.mediaPhotos} (${photos.size})") },
                )
                Tab(
                    selected = tabIndex == 1,
                    onClick = { tabIndex = 1 },
                    text = { Text("${strings.mediaVoice} (${voices.size})") },
                )
                Tab(
                    selected = tabIndex == 2,
                    onClick = { tabIndex = 2 },
                    text = { Text("${strings.mediaFiles} (${files.size})") },
                )
            }

            when (tabIndex) {
                0 -> {
                    if (photos.isEmpty()) {
                        EmptyMediaPlaceholder(strings.noMediaYet)
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            contentPadding = PaddingValues(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(photos, key = { it.id }) { item ->
                                Box(
                                    modifier = Modifier
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable {
                                            if (item.localFile != null) onViewPhoto(item) else onDownload(item)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (item.localFile != null) {
                                        AsyncImage(
                                            model = item.localFile,
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Icon(Icons.Rounded.Download, contentDescription = strings.download)
                                    }
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .background(Color.Black.copy(alpha = 0.5f)),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                    ) {
                                        if (item.localFile != null) {
                                            IconButton(onClick = { onSaveToStorage(item) }) {
                                                Icon(
                                                    Icons.Rounded.SaveAlt,
                                                    contentDescription = strings.saveToStorage,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                        IconButton(onClick = { onDeleteCompletely(item) }) {
                                            Icon(
                                                Icons.Rounded.DeleteForever,
                                                contentDescription = strings.deleteForMe,
                                                tint = CallDanger,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    if (voices.isEmpty()) {
                        EmptyMediaPlaceholder(strings.noMediaYet)
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(voices, key = { it.id }) { item ->
                                MediaRowCard(
                                    icon = {
                                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    },
                                    title = strings.voiceMessageLabel,
                                    subtitle = "${FormatUtils.formatDurationMs(item.durationMs ?: 0L, language)} • ${FormatUtils.formatFileSize(item.sizeBytes)}",
                                    hasLocalFile = item.localFile != null,
                                    onPrimaryAction = { if (item.localFile != null) onPlayVoice(item) else onDownload(item) },
                                    primaryIcon = if (item.localFile != null) Icons.Rounded.PlayArrow else Icons.Rounded.Download,
                                    primaryDesc = if (item.localFile != null) strings.play else strings.download,
                                    onSave = { onSaveToStorage(item) },
                                    onDelete = { onDeleteCompletely(item) },
                                )
                            }
                        }
                    }
                }
                else -> {
                    if (files.isEmpty()) {
                        EmptyMediaPlaceholder(strings.noMediaYet)
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(files, key = { it.id }) { item ->
                                MediaRowCard(
                                    icon = {
                                        Icon(Icons.Rounded.InsertDriveFile, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    },
                                    title = item.title,
                                    subtitle = FormatUtils.formatFileSize(item.sizeBytes),
                                    hasLocalFile = item.localFile != null,
                                    onPrimaryAction = { if (item.localFile != null) onOpenFile(item) else onDownload(item) },
                                    primaryIcon = if (item.localFile != null) Icons.Rounded.OpenInNew else Icons.Rounded.Download,
                                    primaryDesc = if (item.localFile != null) strings.openOrView else strings.download,
                                    onSave = { onSaveToStorage(item) },
                                    onDelete = { onDeleteCompletely(item) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaRowCard(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    hasLocalFile: Boolean,
    onPrimaryAction: () -> Unit,
    primaryIcon: androidx.compose.ui.graphics.vector.ImageVector,
    primaryDesc: String,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    val strings = LocalAppStrings.current
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icon()
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onPrimaryAction) {
                Icon(primaryIcon, contentDescription = primaryDesc, tint = MaterialTheme.colorScheme.primary)
            }
            if (hasLocalFile) {
                IconButton(onClick = onSave) {
                    Icon(Icons.Rounded.SaveAlt, contentDescription = strings.saveToStorage)
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteForever, contentDescription = strings.deleteForMe, tint = CallDanger)
            }
        }
    }
}

@Composable
private fun EmptyMediaPlaceholder(text: String) {
    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
