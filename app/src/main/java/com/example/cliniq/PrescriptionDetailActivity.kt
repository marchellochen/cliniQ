package com.example.cliniq

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.core.view.isVisible
import com.example.cliniq.databinding.ActivityPrescriptionDetailBinding
import kotlinx.serialization.json.Json

class PrescriptionDetailActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityPrescriptionDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setupHeader(binding.header, "Prescription")

        val prescription = intent.getStringExtra(EXTRA_PRESCRIPTION)
            ?.let { runCatching { json.decodeFromString(Prescription.serializer(), it) }.getOrNull() }

        if (prescription == null) {
            finish()
            return
        }

        binding.tvDoctor.text = intent.getStringExtra(EXTRA_DOCTOR).orEmpty()
        binding.tvDate.text = intent.getStringExtra(EXTRA_DATE).orEmpty()
        binding.tvDate.isVisible = binding.tvDate.text.isNotEmpty()

        binding.tvDiagnosis.text = prescription.diagnosis?.takeIf { it.isNotBlank() } ?: "–"
        binding.tvNotes.text = prescription.notes.orEmpty()
        binding.groupNotes.isVisible = !prescription.notes.isNullOrBlank()

        val matches = allergyMatches(prescription.items, ClinicRepo.profile.allergies)
        binding.layoutMedicines.showMedicines(prescription.items, matches.map { it.first }.toSet())
        binding.layoutMedicines.isVisible = prescription.items.isNotEmpty()
        binding.tvNoMedicine.isVisible = prescription.items.isEmpty()
        binding.layoutAllergyWarning.isVisible = matches.isNotEmpty()
        binding.tvAllergyWarning.text = matches.joinToString("\n") { (medicine, allergy) ->
            "$medicine may match your allergy \"$allergy\". Ask the pharmacist first."
        }
    }

    companion object {
        private const val EXTRA_PRESCRIPTION = "prescription"
        private const val EXTRA_DOCTOR = "doctor"
        private const val EXTRA_DATE = "date"

        private val json = Json { ignoreUnknownKeys = true }

        fun open(context: Context, prescription: Prescription, doctorLine: String, dateLine: String) {
            context.startActivity(
                Intent(context, PrescriptionDetailActivity::class.java)
                    .putExtra(EXTRA_PRESCRIPTION, json.encodeToString(Prescription.serializer(), prescription))
                    .putExtra(EXTRA_DOCTOR, doctorLine)
                    .putExtra(EXTRA_DATE, dateLine)
            )
        }
    }
}
