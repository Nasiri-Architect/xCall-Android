// app/src/main/java/com/example/ui/components/UserAvatar.kt
package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.util.FormatUtils
import com.example.ui.theme.StatusOffline
import com.example.ui.theme.StatusOnline
import java.io.File

/**
 * Reusable circular profile avatar backed by a local JPEG file under filesDir/avatars/.
 * Falls back cleanly to a two-character monogram (or person icon) when no photo is set.
 */
@Composable
fun UserAvatar(
    avatarPath: String?,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    highlightBorder: Boolean = false,
    boldLabel: Boolean = false,
    isOnline: Boolean? = null,
    contentDescription: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val avatarFile = remember(avatarPath) {
        avatarPath?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
    }
    val imageRequest = remember(avatarFile, avatarFile?.lastModified()) {
        avatarFile?.let { file ->
            ImageRequest.Builder(context)
                .data(file)
                .crossfade(true)
                .build()
        }
    }

    val borderMod = if (highlightBorder) {
        Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), CircleShape)
    } else {
        Modifier
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.BottomEnd,
    ) {
        val innerModifier = if (onClick != null) {
            Modifier
                .minimumInteractiveComponentSize()
                .size(size)
                .clip(CircleShape)
                .then(borderMod)
                .background(containerColor)
                .clickable(onClick = onClick)
        } else {
            Modifier
                .size(size)
                .clip(CircleShape)
                .then(borderMod)
                .background(containerColor)
        }
        Box(
            modifier = innerModifier,
            contentAlignment = Alignment.Center,
        ) {
            if (imageRequest != null) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = contentDescription ?: label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (label.isNotBlank()) {
                val textStyle = when {
                    size >= 64.dp -> MaterialTheme.typography.headlineSmall
                    size >= 40.dp -> MaterialTheme.typography.titleMedium
                    else -> MaterialTheme.typography.labelLarge
                }
                Text(
                    text = FormatUtils.extractInitials(label),
                    style = textStyle,
                    fontWeight = if (boldLabel) FontWeight.Bold else FontWeight.Medium,
                    color = contentColor,
                    maxLines = 1,
                    softWrap = false,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = contentDescription,
                    tint = contentColor,
                    modifier = Modifier.size(size * 0.55f),
                )
            }
        }

        if (isOnline != null) {
            val dotOuter = (size * 0.27f).coerceIn(11.dp, 15.dp)
            Box(
                modifier = Modifier
                    .size(dotOuter)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.background)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(if (isOnline) StatusOnline else StatusOffline),
            )
        }
    }
}

/**
 * Full-screen dialog to inspect a user's or contact's profile photo.
 */
@Composable
fun FullScreenAvatarDialog(
    avatarPath: String,
    title: String,
    closeContentDescription: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val file = remember(avatarPath) { File(avatarPath) }
    val request = remember(file, file.lastModified()) {
        ImageRequest.Builder(context)
            .data(file)
            .crossfade(true)
            .build()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = Color.Black.copy(alpha = 0.92f),
            modifier = Modifier
                .fillMaxSize()
                .clickable(onClick = onDismiss),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = closeContentDescription,
                        tint = Color.White,
                    )
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AsyncImage(
                        model = request,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth(0.82f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(28.dp)),
                    )
                    if (title.isNotBlank()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}
