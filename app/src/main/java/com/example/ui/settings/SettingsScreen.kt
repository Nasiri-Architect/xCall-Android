// app/src/main/java/com/example/ui/settings/SettingsScreen.kt
package com.example.ui.settings

import android.Manifest
import android.content.Context
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.data.prefs.AccentColorOption
import com.example.core.data.prefs.AppLanguage
import com.example.core.data.prefs.AudioQualityPreset
import com.example.core.data.prefs.ThemeMode
import com.example.core.data.prefs.VideoQualityPreset
import com.example.core.service.RelayConnectionService
import com.example.core.util.BatteryOptimizationHelper
import com.example.core.util.MediaStorageHelper
import com.example.ui.components.FullScreenAvatarDialog
import com.example.ui.components.UserAvatar
import com.example.ui.i18n.LocalAppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.CallDanger
import com.example.ui.theme.StatusOnline
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val serverBaseUrl by viewModel.serverBaseUrl.collectAsStateWithLifecycle()
    val certPin by viewModel.optionalCertPin.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val healthState by viewModel.healthState.collectAsStateWithLifecycle()
    val exportedBackup by viewModel.exportedBackupBytes.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var serverDraft by remember(serverBaseUrl) { mutableStateOf(serverBaseUrl) }
    var pinDraft by remember(certPin) { mutableStateOf(certPin.orEmpty()) }
    var firstNameDraft by remember(settings.firstName) { mutableStateOf(settings.firstName) }
    var lastNameDraft by remember(settings.lastName) { mutableStateOf(settings.lastName) }
    var bioDraft by remember(settings.bio) { mutableStateOf(settings.bio) }
    var showAdvancedPin by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showRestoreDialog by remember { mutableStateOf(false) }
    var showBatteryGuides by remember { mutableStateOf(false) }
    var showAvatarPreview by remember { mutableStateOf(false) }

    var isBatteryIgnored by remember {
        mutableStateOf(BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context))
    }

    val isDarkEffective = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.setNotificationsEnabled(granted)
    }

    val saveBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val content = exportedBackup
        if (uri != null && content != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content)
                    out.flush()
                }
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            viewModel.setProfileAvatar(uri)
        }
    }

    LaunchedEffect(notice) {
        notice?.let { n ->
            val msg = when (n) {
                SettingsNotice.ServerSaved -> strings.serverSavedMsg
                SettingsNotice.ServerInvalid -> strings.serverInvalidMsg
                SettingsNotice.PinDisabled -> strings.pinDisabledMsg
                SettingsNotice.PinSaved -> strings.pinSavedMsg
                SettingsNotice.PinInvalid -> strings.pinInvalidMsg
                SettingsNotice.BackupCreated -> strings.backupCreatedMsg
                SettingsNotice.ProfileSaved -> strings.profileSavedMsg
                SettingsNotice.AvatarUpdated -> strings.avatarUpdatedMsg
                SettingsNotice.AvatarRemoved -> strings.avatarRemovedMsg
                SettingsNotice.AvatarFailed -> strings.avatarFailedMsg
                is SettingsNotice.BackupRestored -> {
                    RelayConnectionService.reconnect(context)
                    strings.backupRestoredMsg(n.code)
                }
                is SettingsNotice.ErrorCode -> strings.formatError(n.code)
            }
            snackbarHostState.showSnackbar(msg)
            viewModel.clearNotice()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("settings_screen"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    text = strings.settingsTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            // My Profile (Photo, First name, Last name, Bio)
            item {
                val hasAvatar = settings.avatarPath.isNotBlank() && File(settings.avatarPath).exists()
                val avatarLabel = settings.fullName.ifBlank { viewModel.myCode }
                SettingsSectionCard(icon = Icons.Rounded.Person, title = strings.profileSection) {
                    Text(
                        text = strings.profileDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        UserAvatar(
                            avatarPath = settings.avatarPath,
                            label = avatarLabel,
                            size = 72.dp,
                            highlightBorder = true,
                            boldLabel = true,
                            contentDescription = strings.profilePhotoLabel,
                            onClick = {
                                if (hasAvatar) {
                                    showAvatarPreview = true
                                } else {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                }
                            },
                            modifier = Modifier.testTag("settings_profile_avatar"),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                                modifier = Modifier.testTag("change_avatar_button"),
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
                                    onClick = { viewModel.removeProfileAvatar() },
                                    modifier = Modifier.testTag("remove_avatar_button"),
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
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = firstNameDraft,
                            onValueChange = { firstNameDraft = it.take(60) },
                            label = { Text(strings.firstNameLabel) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("profile_first_name_input"),
                        )
                        OutlinedTextField(
                            value = lastNameDraft,
                            onValueChange = { lastNameDraft = it.take(60) },
                            label = { Text(strings.lastNameLabel) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("profile_last_name_input"),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = bioDraft,
                        onValueChange = { bioDraft = it.take(180) },
                        label = { Text(strings.bioLabel) },
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_bio_input"),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            viewModel.saveProfile(firstNameDraft, lastNameDraft, bioDraft)
                        },
                        modifier = Modifier.testTag("save_profile_button"),
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.saveProfile)
                    }
                }
            }

            // Language
            item {
                SettingsSectionCard(icon = Icons.Rounded.Language, title = strings.languageSection) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = settings.language == lang,
                                onClick = { viewModel.setLanguage(lang) },
                                label = { Text(lang.nativeLabel) },
                                modifier = Modifier.testTag("settings_lang_${lang.code}"),
                            )
                        }
                    }
                }
            }

            // Appearance: Theme + Accent Color
            item {
                SettingsSectionCard(icon = Icons.Rounded.Palette, title = strings.appearanceSection) {
                    Text(
                        text = strings.themeModeLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = { Text(strings.themeLabel(mode)) },
                                modifier = Modifier.testTag("theme_${mode.name.lowercase()}"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = strings.accentColorLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AccentColorOption.entries.forEach { accent ->
                            val swatchColor = Color(
                                if (isDarkEffective) accent.primaryDark else accent.primaryLight,
                            )
                            val selected = settings.accentColor == accent
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { viewModel.setAccentColor(accent) }
                                    .testTag("accent_${accent.name.lowercase()}"),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(if (selected) 36.dp else 30.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .then(
                                            if (selected) {
                                                Modifier.border(
                                                    width = 2.5.dp,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    shape = CircleShape,
                                                )
                                            } else {
                                                Modifier
                                            },
                                        ),
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = strings.accentLabel(accent),
                                            tint = Color(
                                                if (isDarkEffective) accent.onPrimaryDark else accent.onPrimaryLight,
                                            ),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Notifications & Media
            item {
                SettingsSectionCard(icon = Icons.Rounded.Notifications, title = strings.notificationsSection) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(strings.notificationsToggle, modifier = Modifier.weight(1f))
                        Switch(
                            checked = settings.notificationsEnabled,
                            onCheckedChange = { enable ->
                                if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.setNotificationsEnabled(enable)
                                }
                            },
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(strings.autoDownloadVoiceToggle, modifier = Modifier.weight(1f))
                        Switch(
                            checked = settings.autoDownloadVoice,
                            onCheckedChange = viewModel::setAutoDownloadVoice,
                        )
                    }
                }
            }

            // Call Audio Quality
            item {
                SettingsSectionCard(icon = Icons.Rounded.GraphicEq, title = strings.audioQualitySection) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AudioQualityPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = settings.audioQuality == preset,
                                onClick = { viewModel.setAudioQuality(preset) },
                                label = { Text(strings.audioQualityLabel(preset)) },
                            )
                        }
                    }
                }
            }

            // Video Call Quality (480p / 720p / 1080p)
            item {
                SettingsSectionCard(icon = Icons.Rounded.Videocam, title = strings.videoQualitySection) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        VideoQualityPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = settings.videoQuality == preset,
                                onClick = { viewModel.setVideoQuality(preset) },
                                label = { Text(strings.videoQualityLabel(preset)) },
                                modifier = Modifier.testTag("video_quality_${preset.name.lowercase()}"),
                            )
                        }
                    }
                }
            }

            // Background Reliability
            item {
                SettingsSectionCard(icon = Icons.Rounded.BatterySaver, title = strings.batterySection) {
                    Text(
                        text = if (isBatteryIgnored) {
                            strings.batteryExemptStatus
                        } else {
                            strings.batteryRequestHint
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isBatteryIgnored) StatusOnline else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                runCatching {
                                    context.startActivity(BatteryOptimizationHelper.buildRequestExemptionIntent(context))
                                }.onFailure {
                                    runCatching {
                                        context.startActivity(BatteryOptimizationHelper.buildBatterySettingsFallbackIntent())
                                    }
                                }
                                isBatteryIgnored = BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context)
                            },
                        ) {
                            Text(strings.requestBatteryExemption)
                        }
                        OutlinedButton(onClick = { showBatteryGuides = true }) {
                            Text(strings.manufacturerGuides)
                        }
                    }
                }
            }

            // Encrypted Backup
            item {
                SettingsSectionCard(icon = Icons.Rounded.Key, title = strings.backupSection) {
                    Text(
                        text = strings.backupDescription,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { showExportDialog = true }) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.createBackup)
                        }
                        OutlinedButton(onClick = { showRestoreDialog = true }) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.restoreBackup)
                        }
                    }
                }
            }

            // Server & Connection (moved here from initial Onboarding screen)
            item {
                SettingsSectionCard(icon = Icons.Rounded.Dns, title = strings.serverSection) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = serverDraft,
                            onValueChange = { serverDraft = it },
                            label = { Text(strings.serverUrlLabel) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_server_url_input"),
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                if (viewModel.saveServerUrl(serverDraft)) {
                                    RelayConnectionService.reconnect(context)
                                }
                            },
                        ) {
                            Text(strings.saveAndReconnect)
                        }
                        OutlinedButton(
                            onClick = { viewModel.checkServerHealth(serverDraft) },
                            enabled = !healthState.isChecking,
                            modifier = Modifier.testTag("settings_check_health_button"),
                        ) {
                            if (healthState.isChecking) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.checkingConnection)
                            } else {
                                Text(strings.checkConnection)
                            }
                        }
                    }

                    AnimatedVisibility(visible = healthState.isOk != null) {
                        val isOk = healthState.isOk == true
                        val statusText = when {
                            isOk -> strings.serverOnline(healthState.serverStatus ?: "ok")
                            healthState.errorCode == "network_error" -> strings.serverUnreachable
                            else -> strings.formatError(healthState.errorCode.orEmpty())
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 10.dp),
                        ) {
                            Icon(
                                imageVector = if (isOk) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = if (isOk) StatusOnline else CallDanger,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isOk) StatusOnline else CallDanger,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(onClick = { showAdvancedPin = !showAdvancedPin }) {
                        Text(strings.advancedPinToggle)
                    }
                    AnimatedVisibility(visible = showAdvancedPin) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                OutlinedTextField(
                                    value = pinDraft,
                                    onValueChange = { pinDraft = it },
                                    label = { Text(strings.optionalPinLabel) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            OutlinedButton(onClick = { viewModel.saveOptionalCertPin(pinDraft) }) {
                                Text(strings.savePin)
                            }
                        }
                    }
                }
            }

            // About
            item {
                SettingsSectionCard(icon = Icons.Rounded.Security, title = strings.aboutSection) {
                    Text(
                        text = strings.aboutBody,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (showAvatarPreview && settings.avatarPath.isNotBlank() && File(settings.avatarPath).exists()) {
        FullScreenAvatarDialog(
            avatarPath = settings.avatarPath,
            title = settings.fullName.ifBlank { viewModel.myCode },
            closeContentDescription = strings.close,
            onDismiss = { showAvatarPreview = false },
        )
    }

    if (showExportDialog) {
        var password by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text(strings.createBackupTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(strings.createBackupHint)
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(strings.backupPasswordLabel) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.exportBackup(password)
                        showExportDialog = false
                    },
                    enabled = password.length >= 8,
                ) { Text(strings.createBackup) }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) { Text(strings.cancel) }
            },
        )
    }

    exportedBackup?.let { backupBytes ->
        val backupFileName = remember(viewModel.myCode) {
            val suffix = viewModel.myCode.takeIf { it.isNotBlank() }?.lowercase() ?: "account"
            "xmessenger_backup_$suffix.xmbak"
        }
        AlertDialog(
            onDismissRequest = viewModel::clearExportedBackup,
            title = { Text(strings.backupReadyTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(strings.backupReadyBody)
                    Text(
                        text = strings.backupEncryptedBadge,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { saveBackupLauncher.launch(backupFileName) }) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.saveFile)
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    val temp = File(context.cacheDir, backupFileName)
                                    temp.writeBytes(backupBytes)
                                    MediaStorageHelper.shareFileExternally(
                                        context = context,
                                        file = temp,
                                        displayName = backupFileName,
                                        mimeType = "application/octet-stream",
                                    )
                                }
                            },
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.shareBackupFile)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::clearExportedBackup) { Text(strings.close) }
            },
        )
    }

    if (showRestoreDialog) {
        var selectedBytes by remember { mutableStateOf<ByteArray?>(null) }
        var selectedFileName by remember { mutableStateOf<String?>(null) }
        var legacyJsonText by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    }
                    if (bytes != null && bytes.isNotEmpty()) {
                        selectedBytes = bytes
                        selectedFileName = name ?: "backup.xmbak"
                    }
                }
            }
        }
        AlertDialog(
            onDismissRequest = { showRestoreDialog = false },
            title = { Text(strings.restoreDialogTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { picker.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(strings.chooseBackupFile) }
                    selectedFileName?.let { name ->
                        Text(
                            text = strings.backupFileSelected(name),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (selectedBytes == null) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            OutlinedTextField(
                                value = legacyJsonText,
                                onValueChange = { legacyJsonText = it },
                                label = { Text(strings.backupContentLabel) },
                                maxLines = 2,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(strings.backupPasswordLabel) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val bytes = selectedBytes
                        if (bytes != null) {
                            viewModel.restoreBackupBytes(bytes, password)
                        } else {
                            viewModel.restoreBackup(legacyJsonText, password)
                        }
                        showRestoreDialog = false
                    },
                    enabled = (selectedBytes != null || legacyJsonText.isNotBlank()) && password.isNotBlank(),
                ) { Text(strings.restoreAction) }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreDialog = false }) { Text(strings.cancel) }
            },
        )
    }

    if (showBatteryGuides) {
        val guides = BatteryOptimizationHelper.getGuides(language)
        AlertDialog(
            onDismissRequest = { showBatteryGuides = false },
            title = { Text(strings.batteryGuidesTitle) },
            text = {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.height(340.dp),
                ) {
                    items(guides.size) { index ->
                        val guide = guides[index]
                        Column {
                            Text(guide.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            Text(guide.steps, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBatteryGuides = false }) { Text(strings.gotIt) }
            },
        )
    }
}

@Composable
private fun SettingsSectionCard(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}
