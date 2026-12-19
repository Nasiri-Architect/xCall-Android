// app/src/main/java/com/example/ui/dialer/DialerViewModel.kt
package com.example.ui.dialer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.data.db.ContactEntity
import com.example.core.data.repository.ContactsRepository
import com.example.core.model.UserCode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class DialerViewModel @Inject constructor(
    contactsRepository: ContactsRepository,
) : ViewModel() {

    private val _enteredCode = MutableStateFlow("")
    val enteredCode: StateFlow<String> = _enteredCode.asStateFlow()

    val contacts: StateFlow<List<ContactEntity>> = contactsRepository
        .observeAcceptedContacts()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    fun onCodeChanged(raw: String) {
        _enteredCode.value = UserCode.normalize(raw)
    }

    fun selectContact(code: String) {
        _enteredCode.value = UserCode.normalize(code)
    }

    fun clear() {
        _enteredCode.value = ""
    }
}
