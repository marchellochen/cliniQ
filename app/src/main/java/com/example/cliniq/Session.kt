package com.example.cliniq

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class UserRole { PATIENT, DOCTOR, ADMIN }

/** Result of the get_my_role RPC. */
@Serializable
data class MyRole(
    val role: String,
    @SerialName("doctor_id") val doctorId: Int? = null,
    @SerialName("branch_id") val branchId: Int? = null,
)

data class UserSession(
    val role: UserRole,
    val doctorId: Int? = null,
    val branchId: Int? = null,
)

/** Who is logged in and what they may open. Empty until get_my_role answers, and after logout. */
object SessionHolder {

    private val _session = MutableStateFlow<UserSession?>(null)
    val session: StateFlow<UserSession?> = _session.asStateFlow()

    val role: UserRole? get() = _session.value?.role

    fun set(session: UserSession) {
        _session.value = session
    }

    fun clear() {
        _session.value = null
    }
}
