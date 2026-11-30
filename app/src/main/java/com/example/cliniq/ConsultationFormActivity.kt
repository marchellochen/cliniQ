package com.example.cliniq

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.example.cliniq.databinding.ActivityConsultationFormBinding
import com.example.cliniq.databinding.ItemMedicineInputBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.Period

class ConsultationFormActivity : BaseActivity() {

    private lateinit var binding: ActivityConsultationFormBinding
    private lateinit var patient: ConsultationPatient
    private val rows = mutableListOf<ItemMedicineInputBinding>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val decoded = intent.getStringExtra(EXTRA_PATIENT)
            ?.let { runCatching { json.decodeFromString(ConsultationPatient.serializer(), it) }.getOrNull() }

        if (ClinicRepo.profile.isStaff != true || decoded == null) {
            finish()
            return
        }
        patient = decoded

        binding = ActivityConsultationFormBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setupBar("Consultation")
        keepContentBelowActionBar(binding.root)

        showPatient()

        binding.btnAddMedicine.setOnClickListener { addMedicineRow() }
        binding.btnFinish.setOnClickListener { confirmFinish() }
        binding.etDiagnosis.doAfterTextChanged { binding.layoutDiagnosis.error = null }
    }

    private fun showPatient() {
        binding.tvPatient.text = patient.patientName?.takeIf { it.isNotBlank() } ?: "Unknown patient"
        binding.tvQueueNo.text = patient.queueNo.orEmpty()

        val age = patient.dateOfBirth
            ?.let { runCatching { Period.between(LocalDate.parse(it.take(10)), LocalDate.now()).years }.getOrNull() }
        binding.tvPatientInfo.text = listOfNotNull(
            age?.let { "$it years old" },
            patient.gender?.takeIf { it.isNotBlank() },
            patient.bloodType?.takeIf { it.isNotBlank() }?.let { "Blood type $it" },
        ).joinToString(" · ")
        binding.tvPatientInfo.isVisible = binding.tvPatientInfo.text.isNotEmpty()

        binding.tvDoctor.text = listOfNotNull(patient.doctorName, patient.room).joinToString(" · ")
        binding.tvDoctor.isVisible = binding.tvDoctor.text.isNotEmpty()

        val allergies = allergyList(patient.allergies)
        binding.layoutAllergy.isVisible = allergies.isNotEmpty()
        binding.tvNoAllergy.isVisible = allergies.isEmpty()
        binding.tvAllergies.text = allergies.joinToString(", ")

        binding.tvHealthInfo.text = listOfNotNull(
            patient.conditions?.takeIf { it.isNotBlank() }?.let { "Conditions: $it" },
            patient.medications?.takeIf { it.isNotBlank() }?.let { "Current medications: $it" },
        ).joinToString("\n")
        binding.tvHealthInfo.isVisible = binding.tvHealthInfo.text.isNotEmpty()

        binding.tvSymptoms.text = listOfNotNull(
            patient.symptoms?.takeIf { it.isNotBlank() },
            patient.duration?.takeIf { it.isNotBlank() }?.let { "Since: $it" },
        ).joinToString("\n").ifEmpty { "–" }
    }

    private fun addMedicineRow() {
        val row = ItemMedicineInputBinding.inflate(layoutInflater, binding.layoutMedicines, true)
        rows.add(row)

        row.etName.doAfterTextChanged { text ->
            val match = allergyMatch(text?.toString().orEmpty(), patient.allergies)
            row.tvAllergyMatch.isVisible = match != null
            row.tvAllergyMatch.text = "⚠ The patient is allergic to \"$match\""
        }

        row.btnRemove.setOnClickListener {
            binding.layoutMedicines.removeView(row.root)
            rows.remove(row)
            renumberRows()
        }

        renumberRows()
        row.etName.requestFocus()
    }

    private fun renumberRows() {
        rows.forEachIndexed { i, row -> row.tvTitle.text = "Medicine ${i + 1}" }
        binding.tvNoMedicineHint.isVisible = rows.isEmpty()
    }

    private fun collectMedicines(): List<MedicineInput>? {
        var valid = true
        val items = rows.mapNotNull { row ->
            val name = row.etName.text?.toString()?.trim().orEmpty()
            val dosage = row.etDosage.text?.toString()?.trim().orEmpty()
            val instructions = row.etInstructions.text?.toString()?.trim().orEmpty()
            val quantity = row.etQuantity.text?.toString()?.trim()?.toIntOrNull()

            if (name.isEmpty()) {
                if (dosage.isNotEmpty() || instructions.isNotEmpty() || quantity != null) {
                    row.etName.error = "Enter the medicine name"
                    valid = false
                }
                return@mapNotNull null
            }

            MedicineInput(
                medicineName = name,
                dosage = dosage.ifEmpty { null },
                instructions = instructions.ifEmpty { null },
                quantity = quantity,
            )
        }
        return if (valid) items else null
    }

    private fun confirmFinish() {
        val diagnosis = binding.etDiagnosis.text?.toString()?.trim().orEmpty()
        if (diagnosis.isEmpty()) {
            binding.layoutDiagnosis.error = "Diagnosis is required"
            binding.etDiagnosis.requestFocus()
            return
        }

        val items = collectMedicines() ?: return
        val notes = binding.etNotes.text?.toString()?.trim().orEmpty()

        val flagged = items.mapNotNull { item ->
            allergyMatch(item.medicineName, patient.allergies)?.let { "${item.medicineName} (allergy: $it)" }
        }

        val summary = if (items.isEmpty()) {
            "No medicine prescribed. The consultation will be marked as completed."
        } else {
            "${items.size} medicine(s) will be sent to the pharmacy:\n" +
                items.joinToString("\n") { "• ${it.medicineName}" }
        }

        val dialog = MaterialAlertDialogBuilder(this)
            .setNegativeButton("Back", null)

        if (flagged.isNotEmpty()) {
            dialog.setTitle("⚠ Allergy warning")
                .setMessage("This patient may be allergic to:\n${flagged.joinToString("\n") { "• $it" }}\n\n$summary")
                .setPositiveButton("Prescribe anyway") { _, _ -> submit(diagnosis, notes, items) }
        } else {
            dialog.setTitle("Finish consultation?")
                .setMessage(summary)
                .setPositiveButton("Finish") { _, _ -> submit(diagnosis, notes, items) }
        }
        dialog.show()
    }

    private fun submit(diagnosis: String, notes: String, items: List<MedicineInput>) {
        binding.btnFinish.isEnabled = false

        launchSafely(onDone = { binding.btnFinish.isEnabled = true }) {
            val result = ClinicRepo.finishConsultation(patient.appointmentId, diagnosis, notes, items)

            val message = if (result.status == "awaiting_medicine") {
                "Sent to the pharmacy as ${result.pharmacyQueueNo.orEmpty()}"
            } else {
                "Consultation completed"
            }
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            finish()
        }
    }

    companion object {
        private const val EXTRA_PATIENT = "patient"
        private val json = Json { ignoreUnknownKeys = true }

        fun open(context: Context, patient: ConsultationPatient) {
            context.startActivity(
                Intent(context, ConsultationFormActivity::class.java)
                    .putExtra(EXTRA_PATIENT, json.encodeToString(ConsultationPatient.serializer(), patient))
            )
        }
    }
}
