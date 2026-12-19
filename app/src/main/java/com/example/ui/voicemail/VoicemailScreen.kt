// app/src/main/java/com/example/ui/voicemail/VoicemailScreen.kt
package com.example.ui.voicemail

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
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallMissed
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Voicemail
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.data.db.CallLogEntity
import com.example.core.util.FormatUtils
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.CallDanger

@Composable
fun VoicemailScreen(
    onOpenChat: (peerCode: String, startVoiceRecord: Boolean) -> Unit,
    onInitiateCall: (peerCode: String) -> Unit,
    viewModel: VoicemailViewModel = hiltViewModel(),
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val allItems by viewModel.items.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val downloadingIds by viewModel.downloadingIds.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var filter by remember { mutableIntStateOf(0) }

    val filtered = remember(allItems, filter) {
        when (filter) {
            1 -> allItems.filterIsInstance<VoicemailItem.VoiceMessage>()
            2 -> allItems.filterIsInstance<VoicemailItem.MissedCall>()
            else -> allItems
        }
    }

    LaunchedEffect(error) {
        error?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearError()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .testTag("voicemail_screen"),
        ) {
            Text(
                text = strings.voicemailTitle,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = filter == 0, onClick = { filter = 0 }, label = { Text(strings.filterAll) })
                FilterChip(selected = filter == 1, onClick = { filter = 1 }, label = { Text(strings.filterVoice) })
                FilterChip(selected = filter == 2, onClick = { filter = 2 }, label = { Text(strings.filterMissed) })
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Rounded.Voicemail,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(56.dp),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = strings.voicemailEmpty,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(filtered, key = { it.key }) { item ->
                        when (item) {
                            is VoicemailItem.VoiceMessage -> {
                                val msg = item.message
                                val playKey = "vm_${msg.localId}"
                                val isActive = playbackState.activeKey == playKey
                                val isPlaying = isActive && playbackState.isPlaying
                                val isDownloading = downloadingIds.contains(msg.localId)
                                val pos = if (isActive) playbackState.positionMs else 0L
                                val dur = if (isActive && playbackState.durationMs > 0L) playbackState.durationMs else (msg.durationMs ?: 0L)
                                val speedLabel = when (playbackState.speed) {
                                    1.5f -> "1.5x"
                                    2.0f -> "2x"
                                    else -> "1x"
                                }

                                Card(
                                    shape = RoundedCornerShape(22.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = { viewModel.playOrDownload(msg) },
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary),
                                            ) {
                                                when {
                                                    isDownloading -> CircularProgressIndicator(
                                                        color = MaterialTheme.colorScheme.onPrimary,
                                                        strokeWidth = 2.dp,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                    msg.localFilePath == null -> Icon(
                                                        Icons.Rounded.Download,
                                                        contentDescription = strings.download,
                                                        tint = MaterialTheme.colorScheme.onPrimary,
                                                    )
                                                    isPlaying -> Icon(
                                                        Icons.Rounded.Pause,
                                                        contentDescription = strings.pause,
                                                        tint = MaterialTheme.colorScheme.onPrimary,
                                                    )
                                                    else -> Icon(
                                                        Icons.Rounded.PlayArrow,
                                                        contentDescription = strings.play,
                                                        tint = MaterialTheme.colorScheme.onPrimary,
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(item.displayName, style = MaterialTheme.typography.titleSmall)
                                                Text(
                                                    text = "${strings.voiceMessageLabel} • ${FormatUtils.formatTimeShort(msg.timestamp, language)}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Text(
                                                text = speedLabel,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable(onClick = viewModel::cycleSpeed)
                                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                            )
                                        }
                                        Slider(
                                            value = if (dur > 0L) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f,
                                            onValueChange = { frac ->
                                                if (dur > 0L) viewModel.seekTo(playKey, (frac * dur).toLong())
                                            },
                                            enabled = msg.localFilePath != null && dur > 0L,
                                            modifier = Modifier.height(26.dp),
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = FormatUtils.formatDurationMs(if (isActive && pos > 0L) pos else dur, language),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            TextButton(onClick = { onOpenChat(item.peerCode, false) }) {
                                                Text(strings.viewInChat)
                                            }
                                        }
                                    }
                                }
                            }

                            is VoicemailItem.MissedCall -> {
                                val reasonLabel = if (item.callLog.outcome == CallLogEntity.OUTCOME_MISSED_OFFLINE) {
                                    strings.offlineCallTag
                                } else {
                                    strings.missedCallTag
                                }
                                Card(
                                    shape = RoundedCornerShape(22.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(CallDanger.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(Icons.Rounded.CallMissed, contentDescription = null, tint = CallDanger)
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.displayName, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                text = "$reasonLabel • ${FormatUtils.formatTimeShort(item.timestamp, language)}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = CallDanger,
                                            )
                                        }
                                        IconButton(onClick = { onOpenChat(item.peerCode, true) }) {
                                            Icon(Icons.Rounded.Mic, contentDescription = strings.sendVoiceMessage, tint = MaterialTheme.colorScheme.primary)
                                        }
                                        IconButton(onClick = { onInitiateCall(item.peerCode) }) {
                                            Icon(Icons.Rounded.Call, contentDescription = strings.callAgain, tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
