// app/src/main/java/com/example/ui/onboarding/OnboardingViewModel.kt
package com.example.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.crypto.CryptoResult
import com.example.core.data.repository.IdentityRepository
import com.example.core.network.ApiResult
import com.example.core.network.ServerUrlValidator
import com.example.core.util.FormatUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OnboardingUiState(
    val serverUrl: String = "",
    val isCheckingHealth: Boolean = false,
    val healthMessage: String? = null,
    val isHealthOk: Boolean? = null,
    val isRegistering: Boolean = false,
    val isRestoring: Boolean = false,
    val errorMessage: String? = null,
    val registeredCode: String? = null,
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val identityRepository: IdentityRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        OnboardingUiState(serverUrl = identityRepository.getServerBaseUrl()),
    )
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    fun onServerUrlChanged(value: String) {
        _uiState.value = _uiState.value.copy(
            serverUrl = value,
            healthMessage = null,
            isHealthOk = null,
            errorMessage = null,
        )
    }

    fun checkServerHealth() {
        val raw = _uiState.value.serverUrl
        if (!identityRepository.updateServerBaseUrl(raw)) {
            _uiState.value = _uiState.value.copy(
                isHealthOk = false,
                healthMessage = "آدرس سرور باید با https:// شروع شود.",
            )
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isCheckingHealth = true,
                healthMessage = null,
                errorMessage = null,
            )
            when (val res = identityRepository.checkServerHealth()) {
                is ApiResult.Success -> _uiState.value = _uiState.value.copy(
                    isCheckingHealth = false,
                    isHealthOk = true,
                    healthMessage = "سرور در دسترس است (${res.data.status})",
                )
                is ApiResult.HttpError -> _uiState.value = _uiState.value.copy(
                    isCheckingHealth = false,
                    isHealthOk = false,
                    healthMessage = FormatUtils.formatErrorFa(res.errorCode),
                )
                is ApiResult.NetworkError -> _uiState.value = _uiState.value.copy(
                    isCheckingHealth = false,
                    isHealthOk = false,
                    healthMessage = "خطای اتصال به سرور. نشانی و اینترنت را بررسی کنید.",
                )
            }
        }
    }

    fun register() {
        val normalized = ServerUrlValidator.normalizeHttpsBaseUrl(_uiState.value.serverUrl)
        if (normalized == null) {
            _uiState.value = _uiState.value.copy(
                errorMessage = "آدرس سرور نامعتبر است. باید با https:// شروع شود.",
            )
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRegistering = true, errorMessage = null)
            when (val result = identityRepository.registerNewIdentity(normalized)) {
                is ApiResult.Success -> _uiState.value = _uiState.value.copy(
                    isRegistering = false,
                    registeredCode = result.data.code,
                )
                is ApiResult.HttpError -> _uiState.value = _uiState.value.copy(
                    isRegistering = false,
                    errorMessage = FormatUtils.formatErrorFa(result.errorCode),
                )
                is ApiResult.NetworkError -> _uiState.value = _uiState.value.copy(
                    isRegistering = false,
                    errorMessage = "برقراری ارتباط با سرور ممکن نشد. اینترنت یا آدرس سرور را بررسی کنید.",
                )
            }
        }
    }

    fun restoreFromBackup(json: String, password: String) {
        if (json.isBlank() || password.isBlank()) {
            _uiState.value = _uiState.value.copy(errorMessage = "متن بکاپ و رمز عبور الزامی هستند.")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRestoring = true, errorMessage = null)
            when (val result = identityRepository.importEncryptedBackup(json, password)) {
                is CryptoResult.Success -> _uiState.value = _uiState.value.copy(
                    isRestoring = false,
                    serverUrl = identityRepository.getServerBaseUrl(),
                    registeredCode = result.value.code,
                )
                is CryptoResult.Failure -> _uiState.value = _uiState.value.copy(
                    isRestoring = false,
                    errorMessage = FormatUtils.formatErrorFa(result.reason),
                )
            }
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }
}
