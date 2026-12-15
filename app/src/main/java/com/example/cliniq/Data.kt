
package com.example.cliniq

import io.github.jan.supabase.auth.*
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.*
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate



@Serializable
data class Doctor(
    val id: Int,
    val name: String,
    val specialty: String,
    val room: String,
    @SerialName("photo_url") val photoUrl: String? = null,
    val bio: String? = null,
    @SerialName("experience_years") val experienceYears: Int? = null,
)

/** One row of the v_doctor_schedules view. day_of_week: 1 = Monday ... 7 = Sunday. */
@Serializable
data class DoctorSchedule(
    @SerialName("schedule_id") val scheduleId: Int,
    @SerialName("doctor_id") val doctorId: Int,
    @SerialName("branch_id") val branchId: Int? = null,
    @SerialName("branch_name") val branchName: String? = null,
    @SerialName("day_of_week") val dayOfWeek: Int,
    @SerialName("start_time") val startTime: String,
    @SerialName("end_time") val endTime: String,
    val quota: Int? = null,
    val session: String,
)

@Serializable
data class Profile(
    val id: String? = null,
    @SerialName("full_name") val fullName: String? = null,
    @SerialName("date_of_birth") val dateOfBirth: String? = null,
    val phone: String? = null,
    val gender: String? = null,
    @SerialName("blood_type") val bloodType: String? = null,
    val allergies: String? = null,
    val medications: String? = null,
    val conditions: String? = null,
    val nik: String? = null,
)

@Serializable
data class Appointment(
    val id: Long,
    @SerialName("doctor_id") val doctorId: Int,
    val symptoms: String,
    val duration: String? = null,
    @SerialName("queue_no") val queueNo: String,
    val status: String,
    @SerialName("needs_medicine") val needsMedicine: Boolean? = null,
    @SerialName("pharmacy_queue_no") val pharmacyQueueNo: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("schedule_id") val scheduleId: Int? = null,
    @SerialName("appointment_date") val appointmentDate: String? = null,
    @SerialName("qr_token") val qrToken: String? = null,
    @SerialName("called_at") val calledAt: String? = null,
    @SerialName("pharmacy_status") val pharmacyStatus: String? = null,
    @SerialName("checked_in_at") val checkedInAt: String? = null,
    @SerialName("blood_pressure_systolic") val bloodPressureSystolic: Int? = null,
    @SerialName("blood_pressure_diastolic") val bloodPressureDiastolic: Int? = null,
    @SerialName("body_temperature") val bodyTemperature: Double? = null,
    @SerialName("heart_rate") val heartRate: Int? = null,
    @SerialName("weight_kg") val weightKg: Double? = null,
    @SerialName("finished_at") val finishedAt: String? = null,
    val prescription: String? = null,
    @SerialName("medicine_redeemed") val medicineRedeemed: Boolean? = null,
    @SerialName("payment_amount") val paymentAmount: Double? = null,
    @SerialName("completed_at") val completedAt: String? = null,
)

/** What the doctor wrote after a visit (appointment_results table). */
@Serializable
data class AppointmentResult(
    @SerialName("appointment_id") val appointmentId: Long,
    val diagnosis: String? = null,
    val notes: String? = null,
)

@Serializable
data class PrescriptionItem(
    val id: Long,
    @SerialName("medicine_name") val medicineName: String,
    val dosage: String? = null,
    val instructions: String? = null,
    val quantity: Int? = null,
)

@Serializable
data class Prescription(
    val id: Long,
    @SerialName("appointment_id") val appointmentId: Long,
    val diagnosis: String? = null,
    val notes: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("prescription_items") val items: List<PrescriptionItem> = emptyList(),
)

/** Result of the get_now_serving RPC. */
@Serializable
data class NowServing(
    @SerialName("queue_no") val queueNo: String? = null,
    @SerialName("waiting_count") val waitingCount: Int = 0,
)

data class AppointmentBookingRequest(
    val scheduleId: Int,
    val appointmentDate: String,
    val paymentMethod: String,
    val bpjsNumber: String? = null,
    val insuranceProvider: String? = null,
    val insuranceNumber: String? = null,
    val symptoms: String,
)

@Serializable
data class ScheduleAvailability(
    @SerialName("schedule_id") val scheduleId: Int,
    @SerialName("appointment_date") val appointmentDate: String,
    val booked: Int,
)



object ClinicRepo {


    var doctors: List<Doctor> = emptyList()
        private set

    var profile = Profile()
        private set

    /** The visit to show first on Home: today's if there is one, else the next one. */
    var appointment: Appointment? = null
        private set

    var lastMessage: String? = null

    val displayName: String
        get() = profile.fullName?.takeIf { it.isNotBlank() }
            ?: supabase.auth.currentUserOrNull()?.email?.substringBefore("@").orEmpty()

    val email: String
        get() = supabase.auth.currentUserOrNull()?.email.orEmpty()

    fun doctorFor(id: Int) = doctors.firstOrNull { it.id == id }

    private fun uid(): String =
        supabase.auth.currentUserOrNull()?.id ?: error("You are not logged in")

    private fun clear() {
        profile = Profile()
        appointment = null
        lastMessage = null
        SessionHolder.clear()
    }



    fun hasSession() = supabase.auth.currentSessionOrNull() != null

    suspend fun signUp(
        name: String,
        email: String,
        password: String,
        details: Map<String, String?> = emptyMap(),
    ) {
        clear()

        supabase.auth.signUpWith(Email) {
            this.email = email
            this.password = password

            data = buildJsonObject {
                // The database trigger copies this into the profiles table.
                put("full_name", name)
                details.forEach { (key, value) -> if (value != null) put(key, value) }
            }
        }
    }

    suspend fun signIn(email: String, password: String) {
        clear()

        supabase.auth.signInWith(Email) {
            this.email = email
            this.password = password
        }
    }

    /** Sends a password-reset email through Supabase Auth. */
    suspend fun sendPasswordReset(email: String) {
        supabase.auth.resetPasswordForEmail(email)
    }

    suspend fun logout() {
        supabase.auth.signOut()
        clear()
    }



    /** Asks the database for the logged-in user's role and remembers it in [SessionHolder]. */
    suspend fun loadMyRole(): UserSession {
        // The client sends the user's access token with the request
        val result = supabase.postgrest.rpc("get_my_role", buildJsonObject { })
            .decodeAs<MyRole>()

        val role = UserRole.entries.firstOrNull { it.name.equals(result.role, ignoreCase = true) }
            ?: error("Unknown account role: ${result.role}")

        return UserSession(role, result.doctorId, result.branchId).also(SessionHolder::set)
    }



    suspend fun refreshHome() {
        loadProfile()
        loadDoctors()
        loadActive()
    }

    suspend fun loadDoctors() {
        doctors = supabase.from("doctors")
            .select {
                order("id", Order.ASCENDING)
            }
            .decodeList<Doctor>()
    }

    suspend fun loadProfile() {
        val id = uid()

        profile = supabase.from("profiles")
            .select {
                filter {
                    eq("id", id)
                }
            }
            .decodeSingleOrNull<Profile>()
            ?: Profile(id = id)
    }

    suspend fun saveProfile(updated: Profile) {
        val id = uid()

        supabase.from("profiles").update({
            set("full_name", updated.fullName)
            set("date_of_birth", updated.dateOfBirth)
            set("phone", updated.phone)
            set("gender", updated.gender)
            set("blood_type", updated.bloodType)
            set("allergies", updated.allergies)
            set("medications", updated.medications)
            set("conditions", updated.conditions)
            // Only written when known, so older rows / screens without NIK are left untouched
            updated.nik?.let { set("nik", it) }
        }) {
            filter {
                eq("id", id)
            }
        }

        profile = updated
    }


    /**
     * The patient's visits for today and later that are not finished or cancelled,
     * soonest first. Among visits on the same day, the one furthest along comes first.
     */
    suspend fun loadActive(): List<Appointment> {
        val id = uid()
        val today = LocalDate.now()

        val active = supabase.from("appointments")
            .select {
                filter {
                    eq("user_id", id)
                    or {
                        gte("appointment_date", today.toString())
                        exact("appointment_date", null)
                    }
                }
            }
            .decodeList<Appointment>()
            // Filtered here so that a status the app does not know is still shown
            .filter { it.visitStatus != VisitStatus.DONE && it.visitStatus != VisitStatus.CANCELLED }
            .filter { appt -> appt.visitDate?.isBefore(today) != true }
            .sortedWith(
                compareBy<Appointment> { it.visitDate }
                    .thenByDescending { it.visitStatus?.step ?: 0 }
                    .thenBy { it.createdAt }
            )

        appointment = active.firstOrNull()
        return active
    }

    /** Who is being served by this doctor right now, and how many patients are still waiting. */
    suspend fun getNowServing(doctorId: Int): NowServing =
        supabase.postgrest.rpc(
            "get_now_serving",
            buildJsonObject {
                put("p_doctor_id", doctorId)
            }
        ).decodeAs<NowServing>()

    suspend fun loadSchedule(scheduleId: Int): DoctorSchedule? =
        supabase.from("v_doctor_schedules")
            .select {
                filter { eq("schedule_id", scheduleId) }
            }
            .decodeList<DoctorSchedule>()
            .firstOrNull()

    suspend fun loadResults(appointmentIds: List<Long>): Map<Long, AppointmentResult> {
        if (appointmentIds.isEmpty()) return emptyMap()

        return supabase.from("appointment_results")
            .select {
                filter { isIn("appointment_id", appointmentIds) }
            }
            .decodeList<AppointmentResult>()
            .associateBy { it.appointmentId }
    }


    /** Every appointment of the logged-in patient, newest first (RLS limits it to their own rows). */
    suspend fun loadHistory(): List<Appointment> {
        val id = uid()

        return supabase.from("appointments")
            .select {
                filter {
                    eq("user_id", id)
                }
                order("created_at", Order.DESCENDING)
            }
            .decodeList<Appointment>()
    }


    private val prescriptionColumns = Columns.raw("*, prescription_items(*)")

    suspend fun loadPrescriptions(appointmentIds: List<Long>): Map<Long, Prescription> {
        if (appointmentIds.isEmpty()) return emptyMap()

        return supabase.from("prescriptions")
            .select(prescriptionColumns) {
                filter { isIn("appointment_id", appointmentIds) }
            }
            .decodeList<Prescription>()
            .associateBy { it.appointmentId }
    }


    suspend fun book(
        doctor: Doctor,
        symptoms: String,
        duration: String,
    ) {
        // The database hands out the queue number (see book_appointment in SQL).
        val appt = supabase.postgrest.rpc(
            "book_appointment",
            buildJsonObject {
                put("p_doctor", doctor.id)
                put("p_symptoms", symptoms)
                put("p_duration", duration)
            }
        ).decodeAs<Appointment>()

        appointment = appt
        lastMessage = null
    }


    suspend fun loadAvailability(doctorId: Int, from: String, to: String): List<ScheduleAvailability> =
        supabase.postgrest.rpc(
            "get_schedule_availability",
            buildJsonObject {
                put("p_doctor", doctorId)
                put("p_from", from)
                put("p_to", to)
            }
        ).decodeAs<List<ScheduleAvailability>>()

    suspend fun bookScheduled(request: AppointmentBookingRequest) {
        val appt = supabase.postgrest.rpc(
            "book_scheduled_appointment",
            buildJsonObject {
                put("p_schedule", request.scheduleId)
                put("p_date", request.appointmentDate)
                put("p_symptoms", request.symptoms)
                put("p_payment_method", request.paymentMethod)
                put("p_bpjs_number", request.bpjsNumber)
                put("p_insurance_provider", request.insuranceProvider)
                put("p_insurance_number", request.insuranceNumber)
            }
        ).decodeAs<Appointment>()

        if (appointment == null || appointment?.visitStatus == VisitStatus.WAITING) {
            appointment = appt
        }
        lastMessage = null
    }

    suspend fun cancelAppointment(id: Long) {
        val updated = supabase.from("appointments")
            .update({
                set("status", "cancelled")
            }) {
                select()
                filter {
                    eq("id", id)
                    eq("status", "waiting")
                }
            }
            .decodeList<Appointment>()

        if (updated.isEmpty()) error("This appointment can no longer be cancelled")

        lastMessage = "Your appointment was cancelled."
        loadActive()
    }
}
