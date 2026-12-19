package com.example.cliniq

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Everything needed to draw one ticket card. */
data class QueueTicket(
    val appointment: Appointment,
    val doctor: Doctor?,
    val session: String?,
    val nowServing: NowServing?,
    val result: AppointmentResult?,
)

sealed interface QueueState {
    data object Loading : QueueState
    data class Success(val tickets: List<QueueTicket>) : QueueState
    data class Error(val message: String) : QueueState
}

class QueueViewModel : ViewModel() {

    private val _state = MutableStateFlow<QueueState>(QueueState.Loading)
    val state: StateFlow<QueueState> = _state.asStateFlow()

    // scheduleId -> session name, so the lookup happens once
    private val sessions = mutableMapOf<Int, String>()

    /** Re-reads the active visits and their live details. Keeps the last good state on failure. */
    suspend fun refresh() {
        try {
            val appointments = ClinicRepo.loadActive()

            if (appointments.any { ClinicRepo.doctorFor(it.doctorId) == null }) ClinicRepo.loadDoctors()

            val results = optional {
                ClinicRepo.loadResults(
                    appointments.filter { it.visitStatus == VisitStatus.IN_PHARMACY }.map { it.id }
                )
            }.orEmpty()

            val tickets = appointments.map { appt ->
                QueueTicket(
                    appointment = appt,
                    doctor = ClinicRepo.doctorFor(appt.doctorId),
                    session = appt.scheduleId?.let { id ->
                        sessions[id] ?: optional { ClinicRepo.loadSchedule(id)?.session }
                            ?.also { sessions[id] = it }
                    },
                    nowServing = appt
                        .takeIf { it.visitStatus == VisitStatus.CHECKED_IN }
                        ?.let { optional { ClinicRepo.getNowServing(it.doctorId) } },
                    result = results[appt.id],
                )
            }

            _state.value = QueueState.Success(tickets)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (_state.value !is QueueState.Success) {
                _state.value = QueueState.Error(e.message ?: "Something went wrong")
            }
        }
    }

    /** For extra details: if one fails to load, the ticket is still shown without it. */
    private suspend fun <T> optional(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}
