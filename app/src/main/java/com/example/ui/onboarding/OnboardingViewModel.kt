// app/src/main/java/com/example/ui/onboarding/OnboardingViewModel.kt
package com.example.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.crypto.CryptoResult
import com.example.core.data.prefs.AppLanguage
import com.example.core.data.prefs.AppPreferences
import com.example.core.data.repository.IdentityRepository
import com.example.core.network.ApiResult
import com.example.core.network.ServerUrlValidator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OnboardingUiState(
    val isRegistering: Boolean = false,
    val isRestoring: Boolean = false,
    val errorCode: String? = null,
    val registeredCode: String? = null,
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val identityRepository: IdentityRepository,
    private val appPreferences: AppPreferences,
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            appPreferences.setLanguage(language)
        }
    }

    fun register() {
        val serverUrl = ServerUrlValidator.normalizeHttpsBaseUrl(identityRepository.getServerBaseUrl())
        if (serverUrl == null) {
            _uiState.value = _uiState.value.copy(errorCode = "invalid_server_url")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRegistering = true, errorCode = null)
            when (val result = identityRepository.registerNewIdentity(serverUrl)) {
                is ApiResult.Success -> _uiState.value = _uiState.value.copy(
                    isRegistering = false,
                    registeredCode = result.data.code,
                )
                is ApiResult.HttpError -> _uiState.value = _uiState.value.copy(
                    isRegistering = false,
                    errorCode = result.errorCode,
                )
                is ApiResult.NetworkError -> _uiState.value = _uiState.value.copy(
                    isRegistering = false,
                    errorCode = "network_error",
                )
            }
        }
    }

    fun restoreFromBackupBytes(rawBytes: ByteArray, password: String) {
        if (rawBytes.isEmpty() || password.isBlank()) {
            _uiState.value = _uiState.value.copy(errorCode = "invalid_backup_data")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRestoring = true, errorCode = null)
            when (val result = identityRepository.importEncryptedBackupBytes(rawBytes, password)) {
                is CryptoResult.Success -> _uiState.value = _uiState.value.copy(
                    isRestoring = false,
                    registeredCode = result.value.code,
                )
                is CryptoResult.Failure -> _uiState.value = _uiState.value.copy(
                    isRestoring = false,
                    errorCode = result.reason,
                )
            }
        }
    }

    fun restoreFromBackup(json: String, password: String) {
        if (json.isBlank() || password.isBlank()) {
            _uiState.value = _uiState.value.copy(errorCode = "invalid_backup_data")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRestoring = true, errorCode = null)
            when (val result = identityRepository.importEncryptedBackup(json, password)) {
                is CryptoResult.Success -> _uiState.value = _uiState.value.copy(
                    isRestoring = false,
                    registeredCode = result.value.code,
                )
                is CryptoResult.Failure -> _uiState.value = _uiState.value.copy(
                    isRestoring = false,
                    errorCode = result.reason,
                )
            }
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorCode = null)
    }
}
