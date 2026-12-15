package com.example.cliniq

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.Toast
import androidx.activity.viewModels
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.cliniq.databinding.ActivityCheckInBinding
import com.example.cliniq.databinding.ViewLabelValueBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What the check-in screen shows. Opened from the list, some of it is unknown and stays null. */
@Serializable
data class CheckInPatient(
    val appointmentId: Long,
    val queueNo: String? = null,
    val name: String? = null,
    val age: Int? = null,
    val gender: String? = null,
    val bloodType: String? = null,
    val allergies: String? = null,
    val doctor: String? = null,
    val room: String? = null,
    val session: String? = null,
    val insurance: String? = null,
    val symptoms: String? = null,
) {
    companion object {
        fun from(scan: AdminScanResult) = CheckInPatient(
            appointmentId = scan.appointmentId!!,
            queueNo = scan.queueNo,
            name = scan.patientName,
            age = scan.age,
            gender = scan.gender,
            bloodType = scan.bloodType,
            allergies = scan.allergies,
            doctor = scan.doctorName,
            room = scan.room,
            session = scan.session,
            insurance = scan.insuranceName,
            symptoms = scan.symptoms,
        )

        fun from(entry: QueueEntry) = CheckInPatient(
            appointmentId = entry.appointmentId!!,
            queueNo = entry.queueNo,
            name = entry.patientName,
            allergies = entry.allergies,
            doctor = entry.doctorName,
            room = entry.room,
            session = entry.session,
            insurance = entry.insuranceName,
        )
    }
}

class CheckInActivity : BaseActivity() {

    override val requiredRole = UserRole.ADMIN

    private lateinit var binding: ActivityCheckInBinding
    private val viewModel: AdminActionViewModel by viewModels()
    private var patient: CheckInPatient? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isFinishing) return

        val patient = intent.getStringExtra(EXTRA_PATIENT)
            ?.let { runCatching { Json.decodeFromString(CheckInPatient.serializer(), it) }.getOrNull() }
        if (patient == null) {
            finish()
            return
        }

        this.patient = patient
        binding = ActivityCheckInBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setupHeader(binding.header, "Check-in")
        showPatient(patient)

        listOf(
            binding.etSystolic to binding.tilSystolic,
            binding.etDiastolic to binding.tilDiastolic,
            binding.etTemperature to binding.tilTemperature,
            binding.etHeartRate to binding.tilHeartRate,
            binding.etWeight to binding.tilWeight,
        ).forEach { (input, layout) -> input.doAfterTextChanged { layout.error = null } }

        binding.btnCheckIn.setOnClickListener {
            val vitals = readVitals() ?: return@setOnClickListener
            viewModel.send { AdminRepository.checkIn(patient.appointmentId, vitals) }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }
    }

    private fun showPatient(patient: CheckInPatient) {
        binding.tvQueueNo.text = patient.queueNo ?: "–"
        binding.tvName.text = patient.name ?: "Unknown patient"

        val allergies = allergyList(patient.allergies)
        binding.tvAllergies.isVisible = allergies.isNotEmpty()
        binding.tvAllergies.text = "Allergic to ${allergies.joinToString(", ")}"
        binding.tvNoAllergies.isVisible = allergies.isEmpty()

        show(binding.rowAge, "Age", patient.age?.let { "$it years" })
        show(binding.rowGender, "Gender", patient.gender)
        show(binding.rowBloodType, "Blood type", patient.bloodType)
        show(binding.rowDoctor, "Doctor", patient.doctor)
        show(binding.rowRoom, "Room", patient.room)
        show(binding.rowSession, "Session", patient.session?.replaceFirstChar { it.uppercase() })
        show(binding.rowInsurance, "Insurance", patient.insurance)
        show(binding.rowSymptoms, "Symptoms", patient.symptoms)
    }

    /** A row with no value is left out. */
    private fun show(row: ViewLabelValueBinding, label: String, value: String?) {
        row.root.isVisible = !value.isNullOrBlank()
        row.tvLabel.text = label
        row.tvValue.text = value
    }

    /** Returns the vitals, or null after marking every field that is wrong. */
    private fun readVitals(): Vitals? {
        var ok = true
        fun <T : Comparable<T>> read(
            input: EditText,
            layout: TextInputLayout,
            range: ClosedRange<T>,
            required: Boolean,
            parse: (String) -> T?,
        ): T? {
            // Some keyboards type a comma for the decimal point
            val text = input.text.toString().trim().replace(',', '.')
            val value = parse(text)
            val error = when {
                text.isEmpty() -> if (required) "Required" else null
                value == null || value !in range -> "Enter ${range.start} to ${range.endInclusive}"
                else -> null
            }
            layout.error = error
            if (error != null) ok = false
            return value
        }

        val systolic = read(binding.etSystolic, binding.tilSystolic, 50..250, true, String::toIntOrNull)
        val diastolic = read(binding.etDiastolic, binding.tilDiastolic, 30..150, true, String::toIntOrNull)
        val temperature = read(binding.etTemperature, binding.tilTemperature, 30.0..45.0, true, String::toDoubleOrNull)
        val heartRate = read(binding.etHeartRate, binding.tilHeartRate, 30..220, false, String::toIntOrNull)
        val weight = read(binding.etWeight, binding.tilWeight, 1.0..300.0, false, String::toDoubleOrNull)

        if (ok && systolic!! <= diastolic!!) {
            binding.tilSystolic.error = "Must be higher than diastolic"
            ok = false
        }

        return if (ok) Vitals(systolic!!, diastolic!!, temperature!!, heartRate, weight) else null
    }

    private fun render(state: ActionState) {
        binding.btnCheckIn.isEnabled = state !is ActionState.Sending && state !is ActionState.Done
        binding.progress.visibility = if (state is ActionState.Sending) View.VISIBLE else View.GONE

        when (state) {
            is ActionState.Done -> {
                RecentScans.add(
                    state.result.queueNo ?: patient?.queueNo,
                    patient?.name,
                    RecentScans.CHECKED_IN,
                )
                val message = state.result.message?.takeIf { it.isNotBlank() }
                    ?: "Checked in ${state.result.queueNo.orEmpty()}"
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                AdminHomeActivity.showScanTab(this)
            }

            is ActionState.Failed -> {
                viewModel.reset()
                MaterialAlertDialogBuilder(this)
                    .setMessage(state.message)
                    .setPositiveButton("OK", null)
                    .show()
            }

            else -> Unit
        }
    }

    companion object {
        private const val EXTRA_PATIENT = "patient"

        fun open(context: Context, patient: CheckInPatient) {
            context.startActivity(
                Intent(context, CheckInActivity::class.java)
                    .putExtra(EXTRA_PATIENT, Json.encodeToString(CheckInPatient.serializer(), patient))
            )
        }
    }
}
