package com.example.cliniq

import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** One row of doctor_get_today_queue. Everything except the id is nullable. */
@Serializable
data class DoctorQueueEntry(
    @SerialName("appointment_id") val appointmentId: Long,
    @SerialName("queue_no") val queueNo: String? = null,
    val status: String? = null,
    @SerialName("patient_name") val patientName: String? = null,
    val age: Int? = null,
    val gender: String? = null,
    @SerialName("blood_type") val bloodType: String? = null,
    val allergies: String? = null,
    val medications: String? = null,
    val conditions: String? = null,
    val symptoms: String? = null,
    val duration: String? = null,
    @SerialName("blood_pressure_systolic") val systolic: Int? = null,
    @SerialName("blood_pressure_diastolic") val diastolic: Int? = null,
    @SerialName("body_temperature") val temperature: Double? = null,
    @SerialName("heart_rate") val heartRate: Int? = null,
    @SerialName("weight_kg") val weightKg: Double? = null,
    val session: String? = null,
    @SerialName("branch_name") val branchName: String? = null,
    @SerialName("checked_in_at") val checkedInAt: String? = null,
    @SerialName("called_at") val calledAt: String? = null,
    val diagnosis: String? = null,
    val notes: String? = null,
    val prescription: String? = null,
)

/** Result of doctor_call_patient and doctor_finish_appointment. */
@Serializable
data class DoctorActionResult(
    val success: Boolean = false,
    val message: String? = null,
    @SerialName("appointment_id") val appointmentId: Long? = null,
    @SerialName("queue_no") val queueNo: String? = null,
    @SerialName("patient_name") val patientName: String? = null,
    @SerialName("pharmacy_queue_no") val pharmacyQueueNo: String? = null,
)

/** Statuses a doctor sees. Anything else is [unknown]. */
object DoctorStatus {
    const val WAITING = "waiting"
    const val CHECKED_IN = "checked_in"
    const val CALLED = "called"
    const val IN_PHARMACY = "in_pharmacy"
    const val DONE = "done"
    const val CANCELLED = "cancelled"
}

val DoctorQueueEntry.isFinished get() = status == DoctorStatus.IN_PHARMACY || status == DoctorStatus.DONE

val DoctorQueueEntry.hasVitals get() = systolic != null && diastolic != null

val DoctorQueueEntry.displayName get() = patientName?.takeIf { it.isNotBlank() } ?: "Unknown patient"

fun initialsOf(name: String?): String =
    name.orEmpty().split(" ").filter { it.isNotBlank() }.take(2)
        .joinToString("") { it.first().uppercase() }
        .ifEmpty { "?" }

/** "BP 120/80 · 36.5 °C", or null when nothing was measured. */
fun DoctorQueueEntry.vitalsLine(): String? = listOfNotNull(
    if (systolic != null && diastolic != null) "BP $systolic/$diastolic" else null,
    temperature?.let { "${trimNumber(it)} °C" },
).joinToString(" · ").ifEmpty { null }

fun trimNumber(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

/** Every doctor action goes through a database function; nothing here writes to a table. */
object DoctorRepository {

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    suspend fun todayQueue(): List<DoctorQueueEntry> {
        val response = supabase.postgrest.rpc("doctor_get_today_queue").decodeAs<JsonElement>()

        // A refusal comes back as { success: false, message } instead of the list
        if (response is JsonObject) {
            error(response["message"]?.jsonPrimitive?.contentOrNull ?: "Couldn't load today's queue")
        }
        if (response is JsonNull) return emptyList()

        return json.decodeFromJsonElement(ListSerializer(DoctorQueueEntry.serializer()), response)
    }

    /** Null calls the earliest checked-in patient. */
    suspend fun callPatient(appointmentId: Long?): DoctorActionResult =
        supabase.postgrest.rpc(
            "doctor_call_patient",
            buildJsonObject {
                if (appointmentId == null) put("p_appointment_id", JsonNull)
                else put("p_appointment_id", appointmentId)
            }
        ).decodeAs<DoctorActionResult>()

    suspend fun finish(
        appointmentId: Long,
        diagnosis: String,
        notes: String?,
        prescription: String?,
    ): DoctorActionResult =
        supabase.postgrest.rpc(
            "doctor_finish_appointment",
            buildJsonObject {
                put("p_appointment_id", appointmentId)
                put("p_diagnosis", diagnosis)
                put("p_notes", notes?.let { JsonPrimitive(it) } ?: JsonNull)
                put("p_prescription", prescription?.let { JsonPrimitive(it) } ?: JsonNull)
            }
        ).decodeAs<DoctorActionResult>()
}

/** The patient's allergies that appear in the prescription text, case-insensitive. */
fun allergyConflicts(prescription: String, allergies: String?): List<String> =
    allergyList(allergies).filter { prescription.contains(it, ignoreCase = true) }
