// app/src/main/java/com/example/ui/settings/SettingsScreen.kt
package com.example.ui.settings

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.data.prefs.AudioQualityPreset
import com.example.core.data.prefs.ThemeMode
import com.example.core.service.RelayConnectionService
import com.example.core.util.BatteryOptimizationHelper
import com.example.ui.theme.StatusOnline

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val serverBaseUrl by viewModel.serverBaseUrl.collectAsStateWithLifecycle()
    val certPin by viewModel.optionalCertPin.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val exportedBackup by viewModel.exportedBackupJson.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var serverDraft by remember(serverBaseUrl) { mutableStateOf(serverBaseUrl) }
    var pinDraft by remember(certPin) { mutableStateOf(certPin.orEmpty()) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showRestoreDialog by remember { mutableStateOf(false) }
    var showBatteryGuides by remember { mutableStateOf(false) }

    var isBatteryIgnored by remember {
        mutableStateOf(BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context))
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.setNotificationsEnabled(granted)
    }

    val saveBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val content = exportedBackup
        if (uri != null && content != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(content) }
            }
        }
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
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
                    text = "تنظیمات و امنیت",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            item {
                SettingsSectionCard(icon = Icons.Rounded.Dns, title = "سرور رله و اتصال") {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = serverDraft,
                            onValueChange = { serverDraft = it },
                            label = { Text("Server URL (HTTPS)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = pinDraft,
                            onValueChange = { pinDraft = it },
                            label = { Text("Optional SPKI Pin (sha256/...)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (viewModel.saveServerUrl(serverDraft)) {
                                    RelayConnectionService.reconnect(context)
                                }
                            },
                        ) {
                            Text("ذخیره و اتصال مجدد")
                        }
                        OutlinedButton(onClick = { viewModel.saveOptionalCertPin(pinDraft) }) {
                            Text("ذخیره Pin")
                        }
                    }
                }
            }

            item {
                SettingsSectionCard(icon = Icons.Rounded.Notifications, title = "اعلان‌ها و دانلود") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("دریافت اعلان پیام‌ها و تماس‌های بی‌پاسخ", modifier = Modifier.weight(1f))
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
                        Text("دانلود خودکار پیام‌های صوتی دریافتی", modifier = Modifier.weight(1f))
                        Switch(
                            checked = settings.autoDownloadVoice,
                            onCheckedChange = viewModel::setAutoDownloadVoice,
                        )
                    }
                }
            }

            item {
                SettingsSectionCard(icon = Icons.Rounded.GraphicEq, title = "کیفیت صدای تماس (Opus)") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AudioQualityPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = settings.audioQuality == preset,
                                onClick = { viewModel.setAudioQuality(preset) },
                                label = { Text(preset.labelFa) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            item {
                SettingsSectionCard(icon = Icons.Rounded.Palette, title = "ظاهر برنامه") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = { Text(mode.labelFa) },
                            )
                        }
                    }
                }
            }

            item {
                SettingsSectionCard(icon = Icons.Rounded.BatterySaver, title = "پایداری پس‌زمینه و باتری") {
                    Text(
                        text = if (isBatteryIgnored) {
                            "وضعیت: هم‌آوا از بهینه‌سازی باتری معاف است."
                        } else {
                            "برای دریافت فوری تماس‌ها و پیام‌ها بدون FCM، معافیت بهینه‌سازی باتری را فعال کنید."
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
                            Text("درخواست معافیت باتری")
                        }
                        OutlinedButton(onClick = { showBatteryGuides = true }) {
                            Text("راهنمای سازنده‌ها")
                        }
                    }
                }
            }

            item {
                SettingsSectionCard(icon = Icons.Rounded.Key, title = "پشتیبان‌گیری رمزشده کلیدها و توکن") {
                    Text(
                        text = "کلیدهای خصوصی Ed25519/X25519 و auth_token شما با Argon2id و XChaCha20-Poly1305 رمزنگاری می‌شوند.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { showExportDialog = true }) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("تهیه بکاپ")
                        }
                        OutlinedButton(onClick = { showRestoreDialog = true }) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("بازیابی")
                        }
                    }
                }
            }

            item {
                SettingsSectionCard(icon = Icons.Rounded.Security, title = "درباره امنیت و رمزنگاری") {
                    Text(
                        text = "نسخه برنامه: 0.3.0 • سرور مرجع: RelayServer v1.1.0 • کلیدهای خصوصی در Android Keystore (AES-256-GCM) محافظت می‌شوند و نام مخاطبین فقط به‌صورت محلی ذخیره می‌گردد.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (showExportDialog) {
        var password by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("تهیه بکاپ رمزشده") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("یک رمز عبور قوی (حداقل ۸ کاراکتر) انتخاب کنید. بدون این رمز، بازیابی بکاپ ممکن نیست.")
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("رمز عبور بکاپ") },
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
                ) { Text("ایجاد بکاپ") }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) { Text("انصراف") }
            },
        )
    }

    exportedBackup?.let { json ->
        AlertDialog(
            onDismissRequest = viewModel::clearExportedBackup,
            title = { Text("بکاپ آماده است") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("بکاپ رمزشده را در فایل ذخیره کنید یا کپی نمایید و در جای امن نگه دارید.")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { saveBackupLauncher.launch("hamava_backup.json") }) {
                            Text("ذخیره فایل")
                        }
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("HamAva Backup", json))
                            },
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("کپی")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::clearExportedBackup) { Text("بستن") }
            },
        )
    }

    if (showRestoreDialog) {
        var jsonText by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()?.let { jsonText = it }
            }
        }
        AlertDialog(
            onDismissRequest = { showRestoreDialog = false },
            title = { Text("بازیابی بکاپ رمزشده") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { picker.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("انتخاب فایل بکاپ") }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = jsonText,
                            onValueChange = { jsonText = it },
                            label = { Text("JSON بکاپ") },
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("رمز عبور بکاپ") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.restoreBackup(jsonText, password)
                        RelayConnectionService.reconnect(context)
                        showRestoreDialog = false
                    },
                    enabled = jsonText.isNotBlank() && password.isNotBlank(),
                ) { Text("بازیابی") }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreDialog = false }) { Text("انصراف") }
            },
        )
    }

    if (showBatteryGuides) {
        AlertDialog(
            onDismissRequest = { showBatteryGuides = false },
            title = { Text("راهنمای باتری بر اساس سازنده گوشی") },
            text = {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.height(340.dp),
                ) {
                    items(BatteryOptimizationHelper.getGuides().size) { index ->
                        val guide = BatteryOptimizationHelper.getGuides()[index]
                        Column {
                            Text(guide.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            Text(guide.steps, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBatteryGuides = false }) { Text("متوجه شدم") }
            },
        )
    }
}

@Composable
private fun SettingsSectionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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
