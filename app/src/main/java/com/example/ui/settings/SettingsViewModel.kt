// app/src/main/java/com/example/ui/settings/SettingsViewModel.kt
package com.example.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.crypto.CryptoResult
import com.example.core.data.prefs.AppPreferences
import com.example.core.data.prefs.AppSettings
import com.example.core.data.prefs.AudioQualityPreset
import com.example.core.data.prefs.ThemeMode
import com.example.core.data.repository.IdentityRepository
import com.example.core.util.FormatUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val identityRepository: IdentityRepository,
    private val appPreferences: AppPreferences,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = appPreferences.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AppSettings(),
        )

    val serverBaseUrl: StateFlow<String> = identityRepository.serverBaseUrlFlow
    val optionalCertPin: StateFlow<String?> = identityRepository.certPinFlow

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _exportedBackupJson = MutableStateFlow<String?>(null)
    val exportedBackupJson: StateFlow<String?> = _exportedBackupJson.asStateFlow()

    fun saveServerUrl(url: String): Boolean {
        val ok = identityRepository.updateServerBaseUrl(url)
        _statusMessage.value = if (ok) {
            "آدرس سرور ذخیره شد. اتصال مجدد برقرار می‌شود."
        } else {
            "آدرس سرور نامعتبر است (باید با https:// شروع شود)."
        }
        return ok
    }

    fun saveOptionalCertPin(pin: String) {
        val ok = identityRepository.updateOptionalCertPin(pin)
        _statusMessage.value = if (ok) {
            if (pin.isBlank()) "Certificate Pinning اختیاری غیرفعال شد." else "Certificate Pin ذخیره شد (پس از بازنشانی برنامه اعمال می‌شود)."
        } else {
            "فرمت Pin نامعتبر است (مثال: sha256/...)."
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { appPreferences.setNotificationsEnabled(enabled) }
    }

    fun setAutoDownloadVoice(enabled: Boolean) {
        viewModelScope.launch { appPreferences.setAutoDownloadVoice(enabled) }
    }

    fun setAudioQuality(preset: AudioQualityPreset) {
        viewModelScope.launch { appPreferences.setAudioQuality(preset) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { appPreferences.setThemeMode(mode) }
    }

    fun exportBackup(password: String) {
        viewModelScope.launch {
            when (val res = identityRepository.exportEncryptedBackup(password)) {
                is CryptoResult.Success -> {
                    _exportedBackupJson.value = res.value
                    _statusMessage.value = "بکاپ رمزشده با Argon2id آماده شد."
                }
                is CryptoResult.Failure -> {
                    _statusMessage.value = FormatUtils.formatErrorFa(res.reason)
                }
            }
        }
    }

    fun restoreBackup(json: String, password: String) {
        viewModelScope.launch {
            when (val res = identityRepository.importEncryptedBackup(json, password)) {
                is CryptoResult.Success -> {
                    _statusMessage.value = "هویت ${res.value.code} با موفقیت بازیابی شد."
                }
                is CryptoResult.Failure -> {
                    _statusMessage.value = FormatUtils.formatErrorFa(res.reason)
                }
            }
        }
    }

    fun clearExportedBackup() {
        _exportedBackupJson.value = null
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }
}
