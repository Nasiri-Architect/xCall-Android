// app/src/main/java/com/example/ui/settings/SettingsViewModel.kt
package com.example.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.crypto.CryptoResult
import com.example.core.data.prefs.AccentColorOption
import com.example.core.data.prefs.AppLanguage
import com.example.core.data.prefs.AppPreferences
import com.example.core.data.prefs.AppSettings
import com.example.core.data.prefs.AudioQualityPreset
import com.example.core.data.prefs.ThemeMode
import com.example.core.data.prefs.VideoQualityPreset
import com.example.core.data.repository.IdentityRepository
import com.example.core.data.repository.MessagingRepository
import com.example.core.network.ApiResult
import com.example.core.util.AvatarStorageHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

sealed interface SettingsNotice {
    data object ServerSaved : SettingsNotice
    data object ServerInvalid : SettingsNotice
    data object PinDisabled : SettingsNotice
    data object PinSaved : SettingsNotice
    data object PinInvalid : SettingsNotice
    data object BackupCreated : SettingsNotice
    data object ProfileSaved : SettingsNotice
    data object AvatarUpdated : SettingsNotice
    data object AvatarRemoved : SettingsNotice
    data object AvatarFailed : SettingsNotice
    data class BackupRestored(val code: String) : SettingsNotice
    data class ErrorCode(val code: String) : SettingsNotice
}

data class HealthCheckState(
    val isChecking: Boolean = false,
    val isOk: Boolean? = null,
    val serverStatus: String? = null,
    val errorCode: String? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val identityRepository: IdentityRepository,
    private val messagingRepository: MessagingRepository,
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

    private val _notice = MutableStateFlow<SettingsNotice?>(null)
    val notice: StateFlow<SettingsNotice?> = _notice.asStateFlow()

    private val _healthState = MutableStateFlow(HealthCheckState())
    val healthState: StateFlow<HealthCheckState> = _healthState.asStateFlow()

    private val _exportedBackupBytes = MutableStateFlow<ByteArray?>(null)
    val exportedBackupBytes: StateFlow<ByteArray?> = _exportedBackupBytes.asStateFlow()

    val myCode: String
        get() = identityRepository.currentIdentity()?.code.orEmpty()

    fun saveServerUrl(url: String): Boolean {
        val ok = identityRepository.updateServerBaseUrl(url)
        _notice.value = if (ok) SettingsNotice.ServerSaved else SettingsNotice.ServerInvalid
        _healthState.value = HealthCheckState()
        return ok
    }

    fun checkServerHealth(rawUrl: String) {
        if (!identityRepository.updateServerBaseUrl(rawUrl)) {
            _healthState.value = HealthCheckState(isOk = false, errorCode = "invalid_server_url")
            return
        }
        viewModelScope.launch {
            _healthState.value = HealthCheckState(isChecking = true)
            when (val res = identityRepository.checkServerHealth()) {
                is ApiResult.Success -> {
                    _healthState.value = HealthCheckState(
                        isChecking = false,
                        isOk = true,
                        serverStatus = res.data.status,
                    )
                }
                is ApiResult.HttpError -> {
                    _healthState.value = HealthCheckState(
                        isChecking = false,
                        isOk = false,
                        errorCode = res.errorCode,
                    )
                }
                is ApiResult.NetworkError -> {
                    _healthState.value = HealthCheckState(
                        isChecking = false,
                        isOk = false,
                        errorCode = "network_error",
                    )
                }
            }
        }
    }

    fun saveOptionalCertPin(pin: String) {
        val ok = identityRepository.updateOptionalCertPin(pin)
        _notice.value = when {
            !ok -> SettingsNotice.PinInvalid
            pin.isBlank() -> SettingsNotice.PinDisabled
            else -> SettingsNotice.PinSaved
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

    fun setVideoQuality(preset: VideoQualityPreset) {
        viewModelScope.launch { appPreferences.setVideoQuality(preset) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { appPreferences.setThemeMode(mode) }
    }

    fun setAccentColor(accent: AccentColorOption) {
        viewModelScope.launch { appPreferences.setAccentColor(accent) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { appPreferences.setLanguage(language) }
    }

    fun saveProfile(firstName: String, lastName: String, bio: String) {
        viewModelScope.launch {
            appPreferences.updateProfile(firstName, lastName, bio)
            messagingRepository.broadcastMyProfileToAllContacts()
            _notice.value = SettingsNotice.ProfileSaved
        }
    }

    fun setProfileAvatar(uri: Uri) {
        viewModelScope.launch {
            val savedFile = withContext(Dispatchers.IO) {
                AvatarStorageHelper.saveAvatarFromUri(
                    context = context,
                    uri = uri,
                    prefix = AvatarStorageHelper.myAvatarPrefix(),
                ).getOrNull()
            }
            if (savedFile == null) {
                _notice.value = SettingsNotice.AvatarFailed
                return@launch
            }
            val oldPath = runCatching { appPreferences.settingsFlow.first().avatarPath }.getOrNull()
            appPreferences.setAvatarPath(savedFile.absolutePath)
            if (!oldPath.isNullOrBlank() && oldPath != savedFile.absolutePath) {
                withContext(Dispatchers.IO) { AvatarStorageHelper.deleteAvatar(oldPath) }
            }
            messagingRepository.broadcastMyProfileToAllContacts()
            _notice.value = SettingsNotice.AvatarUpdated
        }
    }

    fun removeProfileAvatar() {
        viewModelScope.launch {
            val oldPath = runCatching { appPreferences.settingsFlow.first().avatarPath }.getOrNull()
            appPreferences.setAvatarPath("")
            if (!oldPath.isNullOrBlank()) {
                withContext(Dispatchers.IO) { AvatarStorageHelper.deleteAvatar(oldPath) }
            }
            messagingRepository.broadcastMyProfileToAllContacts(avatarRemoved = true)
            _notice.value = SettingsNotice.AvatarRemoved
        }
    }

    fun exportBackup(password: String) {
        viewModelScope.launch {
            when (val res = identityRepository.exportEncryptedBackupBinary(password)) {
                is CryptoResult.Success -> {
                    _exportedBackupBytes.value = res.value
                    _notice.value = SettingsNotice.BackupCreated
                }
                is CryptoResult.Failure -> {
                    _notice.value = SettingsNotice.ErrorCode(res.reason)
                }
            }
        }
    }

    fun restoreBackupBytes(rawBytes: ByteArray, password: String) {
        viewModelScope.launch {
            when (val res = identityRepository.importEncryptedBackupBytes(rawBytes, password)) {
                is CryptoResult.Success -> {
                    _notice.value = SettingsNotice.BackupRestored(res.value.code)
                }
                is CryptoResult.Failure -> {
                    _notice.value = SettingsNotice.ErrorCode(res.reason)
                }
            }
        }
    }

    fun restoreBackup(json: String, password: String) {
        viewModelScope.launch {
            when (val res = identityRepository.importEncryptedBackup(json, password)) {
                is CryptoResult.Success -> {
                    _notice.value = SettingsNotice.BackupRestored(res.value.code)
                }
                is CryptoResult.Failure -> {
                    _notice.value = SettingsNotice.ErrorCode(res.reason)
                }
            }
        }
    }

    fun clearExportedBackup() {
        _exportedBackupBytes.value = null
    }

    fun clearNotice() {
        _notice.value = null
    }
}
