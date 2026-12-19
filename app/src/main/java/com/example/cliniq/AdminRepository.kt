package com.example.cliniq

import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Result of admin_scan_qr. */
@Serializable
data class AdminScanResult(
    val success: Boolean = false,
    val message: String? = null,
    /** "check_in", "pharmacy", or the raw status. */
    val stage: String? = null,
    @SerialName("appointment_id") val appointmentId: Long? = null,
    @SerialName("queue_no") val queueNo: String? = null,
    val status: String? = null,
    @SerialName("patient_name") val patientName: String? = null,
    val age: Int? = null,
    val gender: String? = null,
    @SerialName("blood_type") val bloodType: String? = null,
    val allergies: String? = null,
    @SerialName("doctor_name") val doctorName: String? = null,
    val room: String? = null,
    @SerialName("branch_name") val branchName: String? = null,
    val session: String? = null,
    @SerialName("insurance_name") val insuranceName: String? = null,
    val symptoms: String? = null,
    @SerialName("pharmacy_queue_no") val pharmacyQueueNo: String? = null,
    val diagnosis: String? = null,
    val prescription: String? = null,
)

/** One row of admin_get_today_queue. */
@Serializable
data class QueueEntry(
    @SerialName("appointment_id") val appointmentId: Long? = null,
    @SerialName("queue_no") val queueNo: String? = null,
    val status: String? = null,
    @SerialName("patient_name") val patientName: String? = null,
    @SerialName("doctor_name") val doctorName: String? = null,
    val room: String? = null,
    val session: String? = null,
    @SerialName("branch_name") val branchName: String? = null,
    @SerialName("insurance_name") val insuranceName: String? = null,
    val allergies: String? = null,
    @SerialName("pharmacy_queue_no") val pharmacyQueueNo: String? = null,
    val prescription: String? = null,
    @SerialName("checked_in_at") val checkedInAt: String? = null,
    @SerialName("finished_at") val finishedAt: String? = null,
    @SerialName("completed_at") val completedAt: String? = null,
)

/** Result of admin_check_in and admin_complete_pharmacy. */
@Serializable
data class AdminActionResult(
    val success: Boolean = false,
    val message: String? = null,
    @SerialName("appointment_id") val appointmentId: Long? = null,
    @SerialName("queue_no") val queueNo: String? = null,
    @SerialName("pharmacy_queue_no") val pharmacyQueueNo: String? = null,
)

data class Vitals(
    val systolic: Int,
    val diastolic: Int,
    val temperature: Double,
    val heartRate: Int? = null,
    val weightKg: Double? = null,
)

/** Every admin action goes through a database function; nothing here writes to a table. */
object AdminRepository {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun scanQr(token: String): AdminScanResult =
        supabase.postgrest.rpc(
            "admin_scan_qr",
            buildJsonObject { put("p_token", token) }
        ).decodeAs<AdminScanResult>()

    suspend fun checkIn(appointmentId: Long, vitals: Vitals): AdminActionResult =
        supabase.postgrest.rpc(
            "admin_check_in",
            buildJsonObject {
                put("p_appointment_id", appointmentId)
                put("p_systolic", vitals.systolic)
                put("p_diastolic", vitals.diastolic)
                put("p_temperature", vitals.temperature)
                put("p_heart_rate", vitals.heartRate)
                put("p_weight_kg", vitals.weightKg)
            }
        ).decodeAs<AdminActionResult>()

    suspend fun completePharmacy(appointmentId: Long, redeemed: Boolean, amount: Long): AdminActionResult =
        supabase.postgrest.rpc(
            "admin_complete_pharmacy",
            buildJsonObject {
                put("p_appointment_id", appointmentId)
                put("p_medicine_redeemed", redeemed)
                put("p_payment_amount", amount)
            }
        ).decodeAs<AdminActionResult>()

    suspend fun todayQueue(): List<QueueEntry> {
        val response = supabase.postgrest.rpc("admin_get_today_queue").decodeAs<JsonElement>()

        // A refusal comes back as { success: false, message } instead of the list
        if (response is JsonObject) {
            error(response["message"]?.jsonPrimitive?.contentOrNull ?: "Couldn't load today's queue")
        }

        return json.decodeFromJsonElement(ListSerializer(QueueEntry.serializer()), response)
    }
}
