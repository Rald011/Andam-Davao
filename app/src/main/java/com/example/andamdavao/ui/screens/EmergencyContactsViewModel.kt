package com.example.andamdavao.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.andamdavao.R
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
    /** Save or delete failure. Kept apart from [error] so a list reload cannot hide it. */
    val mutationError: String? = null,
    val isSaving: Boolean = false,
    /** Bumped after every finished save so the screen can react to the result. */
    val completedSaves: Int = 0
)

class EmergencyContactsViewModel(application: Application) : AndroidViewModel(application) {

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

    private fun observe(uid: String, keepMutationError: Boolean = false) {
        observeJob?.cancel()
        _uiState.update {
            EmergencyContactsUiState(
                isLoading = true,
                mutationError = if (keepMutationError) it.mutationError else null
            )
        }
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
                            error = error.message
                                ?: getApplication<Application>().getString(R.string.contacts_load_error)
                        )
                    }
                }
            }
        }
    }

    /** Reloads the list without dropping a save or delete failure that is still on screen. */
    fun retry() {
        val uid = activeUid ?: return
        observe(uid, keepMutationError = true)
    }

    fun save(contact: EmergencyContact) {
        if (_uiState.value.isSaving) return
        val validationError = EmergencyContactValidator.validationError(contact)
        if (validationError != null) {
            _uiState.update { it.copy(mutationError = validationError) }
            return
        }
        val uid = activeUid ?: return
        _uiState.update { it.copy(isSaving = true, mutationError = null) }
        viewModelScope.launch {
            val result = if (contact.id.isBlank()) {
                contactsRepo.add(uid, contact)
            } else {
                contactsRepo.update(uid, contact)
            }
            result.onFailure { error ->
                _uiState.update {
                    it.copy(
                        mutationError = error.message
                            ?: getApplication<Application>().getString(R.string.contacts_save_error)
                    )
                }
            }
            _uiState.update { it.copy(isSaving = false, completedSaves = it.completedSaves + 1) }
        }
    }

    fun delete(contactId: String) {
        if (_uiState.value.isSaving) return
        val uid = activeUid ?: return
        _uiState.update { it.copy(isSaving = true, mutationError = null) }
        viewModelScope.launch {
            contactsRepo.delete(uid, contactId).onFailure { error ->
                _uiState.update {
                    it.copy(
                        mutationError = error.message
                            ?: getApplication<Application>().getString(R.string.contacts_delete_error)
                    )
                }
            }
            _uiState.update { it.copy(isSaving = false) }
        }
    }

    /** Drops a stale save error before the editor is opened again. */
    fun clearMutationError() {
        _uiState.update { it.copy(mutationError = null) }
    }
}
