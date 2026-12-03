package com.example.andamdavao.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.andamdavao.data.model.EmergencyContact
import com.example.andamdavao.data.repository.AuthRepository
import com.example.andamdavao.data.repository.ContactRepository
import com.example.andamdavao.utils.EmergencyContactValidator
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EmergencyContactsUiState(
    val contacts: List<EmergencyContact> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
    val isSaving: Boolean = false
)

class EmergencyContactsViewModel : ViewModel() {

    private val contactsRepo = ContactRepository()
    private val authRepo = AuthRepository()

    private val _uiState = MutableStateFlow(EmergencyContactsUiState())
    val uiState: StateFlow<EmergencyContactsUiState> = _uiState.asStateFlow()

    private var observeJob: Job? = null
    private var authJob: Job? = null
    private var activeUid: String? = null
    private var hasAuthEvent = false

    init {
        start()
    }

    /** Starts the auth and contact listeners. Safe to call again after stop(). */
    fun start() {
        if (authJob?.isActive == true) return
        hasAuthEvent = false
        authJob = viewModelScope.launch {
            authRepo.authState.collect { user ->
                val uid = user?.uid
                if (hasAuthEvent && uid == activeUid) return@collect
                hasAuthEvent = true
                activeUid = uid
                observeJob?.cancel()
                if (uid == null) {
                    _uiState.value = EmergencyContactsUiState(isLoading = false)
                } else {
                    observe(uid)
                }
            }
        }
    }

    /** Releases the Firebase auth and Realtime Database listeners. */
    fun stop() {
        authJob?.cancel()
        authJob = null
        observeJob?.cancel()
        observeJob = null
    }

    override fun onCleared() {
        stop()
        super.onCleared()
    }

    private fun observe(uid: String) {
        observeJob?.cancel()
        _uiState.value = EmergencyContactsUiState(isLoading = true)
        observeJob = viewModelScope.launch {
            contactsRepo.observeContacts(uid).collect { result ->
                result.onSuccess { contacts ->
                    _uiState.update {
                        it.copy(contacts = contacts, isLoading = false, error = null)
                    }
                }.onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = error.message ?: "Could not load your emergency contacts."
                        )
                    }
                }
            }
        }
    }

    fun retry() {
        activeUid?.let(::observe)
    }

    fun save(contact: EmergencyContact) {
        val validationError = EmergencyContactValidator.validationError(contact)
        if (validationError != null) {
            _uiState.update { it.copy(error = validationError) }
            return
        }
        val uid = activeUid ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            val result = if (contact.id.isBlank()) {
                contactsRepo.add(uid, contact)
            } else {
                contactsRepo.update(uid, contact)
            }
            result.onFailure { error ->
                _uiState.update {
                    it.copy(error = error.message ?: "Could not save the contact.")
                }
            }
            _uiState.update { it.copy(isSaving = false) }
        }
    }

    fun delete(contactId: String) {
        val uid = activeUid ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null) }
            contactsRepo.delete(uid, contactId).onFailure { error ->
                _uiState.update {
                    it.copy(error = error.message ?: "Could not delete the contact.")
                }
            }
            _uiState.update { it.copy(isSaving = false) }
        }
    }
}
