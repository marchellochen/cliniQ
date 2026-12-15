package com.example.cliniq

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface SessionState {
    data object Idle : SessionState
    data object Loading : SessionState
    data class Ready(val role: UserRole) : SessionState
    data class Failed(val message: String) : SessionState
}

/** Finds out the logged-in user's role, so the login screen knows which home to open. */
class SessionViewModel : ViewModel() {

    private val _state = MutableStateFlow<SessionState>(SessionState.Idle)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    fun resolveRole() {
        if (_state.value is SessionState.Loading) return

        _state.value = SessionState.Loading
        viewModelScope.launch {
            _state.value = try {
                SessionState.Ready(ClinicRepo.loadMyRole().role)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SessionState.Failed(e.message ?: "Something went wrong")
            }
        }
    }

    fun reset() {
        _state.value = SessionState.Idle
    }
}
