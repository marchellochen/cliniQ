package com.example.cliniq

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch


data class DoctorQueueState(
    /** Null until the first load succeeds. */
    val entries: List<DoctorQueueEntry>? = null,
    val error: String? = null,
)

class DoctorQueueViewModel : ViewModel() {

    private val _state = MutableStateFlow(DoctorQueueState())
    val state: StateFlow<DoctorQueueState> = _state.asStateFlow()

    /** Keeps the last good list if a refresh fails. */
    suspend fun refresh() {
        try {
            _state.value = DoctorQueueState(DoctorRepository.todayQueue())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(error = e.message ?: "Something went wrong") }
        }
    }
}


/** One-off things the screen reacts to. */
sealed interface DetailEvent {
    /** Shown as it is, in a dialog. */
    data class Message(val text: String) : DetailEvent
    /** Consultation finished: tell the doctor and go back to the queue. */
    data class Finished(val text: String) : DetailEvent
}

class PatientDetailViewModel(initial: DoctorQueueEntry) : ViewModel() {

    private val _entry = MutableStateFlow(initial)
    val entry: StateFlow<DoctorQueueEntry> = _entry.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _events = Channel<DetailEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    /** Reloads the queue and picks this appointment. Keeps the old row if it fails or is gone. */
    suspend fun reload() {
        try {
            DoctorRepository.todayQueue()
                .firstOrNull { it.appointmentId == _entry.value.appointmentId }
                ?.let { _entry.value = it }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    fun call() = act {
        val result = DoctorRepository.callPatient(_entry.value.appointmentId)
        if (result.success) reload()
        else _events.send(DetailEvent.Message(result.message ?: "Request failed"))
    }

    fun finish(diagnosis: String, notes: String, prescription: String) = act {
        val result = DoctorRepository.finish(
            _entry.value.appointmentId,
            diagnosis,
            notes.ifBlank { null },
            prescription.ifBlank { null },
        )
        if (result.success) {
            _events.send(
                DetailEvent.Finished("Patient sent to pharmacy (${result.pharmacyQueueNo.orEmpty()})")
            )
        } else {
            _events.send(DetailEvent.Message(result.message ?: "Request failed"))
        }
    }

    private fun act(block: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(DetailEvent.Message(e.message ?: "Something went wrong"))
            } finally {
                _busy.value = false
            }
        }
    }
}
