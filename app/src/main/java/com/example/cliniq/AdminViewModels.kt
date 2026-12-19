package com.example.cliniq

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch


sealed interface ScanState {
    data object Idle : ScanState
    data object Loading : ScanState
    /** Something the admin has to read before scanning again. */
    data class Warning(val message: String) : ScanState
    /** A visit with nothing to do at the desk right now. */
    data class Info(val message: String, val result: AdminScanResult) : ScanState
    /** Open the check-in or pharmacy screen, then call [ScanViewModel.reset]. */
    data class Open(val result: AdminScanResult) : ScanState
}

class ScanViewModel : ViewModel() {

    private val _state = MutableStateFlow<ScanState>(ScanState.Idle)
    val state: StateFlow<ScanState> = _state.asStateFlow()

    /** The last 5 successful scan actions of this app session. */
    val recent: StateFlow<List<RecentScan>> = RecentScans.items

    private val uuidRegex = Regex(
        "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
    )

    fun submit(text: String) {
        if (_state.value is ScanState.Loading) return

        val token = text.trim()
        if (!uuidRegex.matches(token)) {
            _state.value = ScanState.Warning("Invalid QR code")
            return
        }

        _state.value = ScanState.Loading
        viewModelScope.launch {
            _state.value = try {
                stateFor(AdminRepository.scanQr(token))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ScanState.Warning(e.message ?: "Something went wrong")
            }
        }
    }

    fun warn(message: String) {
        _state.value = ScanState.Warning(message)
    }

    fun reset() {
        _state.value = ScanState.Idle
    }

    private fun stateFor(result: AdminScanResult): ScanState {
        if (!result.success) return ScanState.Warning(result.message ?: "Scan failed")

        val stage = result.stage ?: result.status.orEmpty()
        return when (stage) {
            "check_in", "pharmacy" ->
                if (result.appointmentId != null) ScanState.Open(result)
                else ScanState.Warning("This visit has no appointment number")
            "checked_in" -> ScanState.Info("Patient is waiting for the doctor", result)
            "called" -> ScanState.Info("Patient is with the doctor", result)
            "done" -> ScanState.Info("Visit already completed", result)
            else -> ScanState.Info("Visit status: $stage", result)
        }
    }
}


data class TodayQueueState(
    /** Null until the first load succeeds. */
    val entries: List<QueueEntry>? = null,
    val error: String? = null,
)

/** Shared by the Reception and Pharmacy tabs, which show the same list. */
class TodayQueueViewModel : ViewModel() {

    private val _state = MutableStateFlow(TodayQueueState())
    val state: StateFlow<TodayQueueState> = _state.asStateFlow()

    /** A status another tab asked to see; the Reception or Pharmacy tab takes it when it opens. */
    var pendingStatus: String? = null

    /** Keeps the last good list if a refresh fails. */
    suspend fun refresh() {
        try {
            _state.value = TodayQueueState(AdminRepository.todayQueue())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(error = e.message ?: "Something went wrong") }
        }
    }
}


sealed interface ActionState {
    data object Idle : ActionState
    data object Sending : ActionState
    data class Done(val result: AdminActionResult) : ActionState
    data class Failed(val message: String) : ActionState
}

class AdminActionViewModel : ViewModel() {

    private val _state = MutableStateFlow<ActionState>(ActionState.Idle)
    val state: StateFlow<ActionState> = _state.asStateFlow()

    /** Ignored while a request is already on its way, or after one succeeded. */
    fun send(action: suspend () -> AdminActionResult) {
        if (_state.value is ActionState.Sending || _state.value is ActionState.Done) return

        _state.value = ActionState.Sending
        viewModelScope.launch {
            _state.value = try {
                val result = action()
                if (result.success) ActionState.Done(result)
                else ActionState.Failed(result.message ?: "Request failed")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ActionState.Failed(e.message ?: "Something went wrong")
            }
        }
    }

    fun reset() {
        _state.value = ActionState.Idle
    }
}
