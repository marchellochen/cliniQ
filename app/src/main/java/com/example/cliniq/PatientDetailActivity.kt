package com.example.cliniq

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.viewModels
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.cliniq.databinding.ActivityPatientDetailBinding
import com.example.cliniq.databinding.ViewLabelValueBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/** One patient of today's queue: their details, and the action that fits their status. */
class PatientDetailActivity : BaseActivity() {

    override val requiredRole = UserRole.DOCTOR

    private lateinit var binding: ActivityPatientDetailBinding
    private lateinit var viewModel: PatientDetailViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isFinishing) return

        val initial = intent.getStringExtra(EXTRA_ENTRY)
            ?.let { runCatching { json.decodeFromString(DoctorQueueEntry.serializer(), it) }.getOrNull() }
        if (initial == null) {
            finish()
            return
        }

        viewModel = ViewModelProvider(
            this,
            viewModelFactory { initializer { PatientDetailViewModel(initial) } },
        )[PatientDetailViewModel::class.java]

        binding = ActivityPatientDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setupHeader(binding.header, "Patient")

        binding.btnCall.setOnClickListener { viewModel.call() }
        binding.btnFinish.setOnClickListener { confirmFinish() }
        binding.etDiagnosis.doAfterTextChanged { binding.layoutDiagnosis.error = null }
        binding.etPrescription.doAfterTextChanged { showConflict() }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.entry.collect(::render) }
                launch { viewModel.busy.collect { renderBusy(it) } }
                launch { viewModel.events.collect(::onEvent) }
            }
        }

        // Pick up changes made elsewhere, e.g. reception checking the patient in
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.reload() }
        }
    }

    private fun onEvent(event: DetailEvent) {
        when (event) {
            is DetailEvent.Message -> MaterialAlertDialogBuilder(this)
                .setMessage(event.text)
                .setPositiveButton("OK", null)
                .show()

            is DetailEvent.Finished -> {
                Toast.makeText(this, event.text, Toast.LENGTH_LONG).show()
                finish()
            }
        }
    }

    private fun renderBusy(busy: Boolean) {
        binding.btnCall.isEnabled = !busy
        binding.btnFinish.isEnabled = !busy
    }

    private fun render(e: DoctorQueueEntry) {
        binding.tvInitial.text = initialsOf(e.patientName)
        binding.tvName.text = e.displayName
        binding.tvQueueNo.text = e.queueNo ?: "–"

        val (label, pill, pillText) = when (e.status) {
            DoctorStatus.WAITING -> Triple("Not arrived", R.drawable.bg_pill_blue, "#1F5F99")
            DoctorStatus.CHECKED_IN -> Triple("Ready", R.drawable.bg_pill_teal, "#0A5560")
            DoctorStatus.CALLED -> Triple("In consultation", R.drawable.bg_pill_amber, "#8A4B0A")
            DoctorStatus.IN_PHARMACY -> Triple("In pharmacy", R.drawable.bg_pill_amber, "#8A4B0A")
            DoctorStatus.DONE -> Triple("Done", R.drawable.bg_pill_green, "#1E6B3A")
            DoctorStatus.CANCELLED -> Triple("Cancelled", R.drawable.bg_pill_gray, "#5B6B6D")
            else -> Triple(e.status.orEmpty(), R.drawable.bg_pill_gray, "#5B6B6D")
        }
        binding.tvStatus.text = label
        binding.tvStatus.isVisible = label.isNotEmpty()
        binding.tvStatus.setBackgroundResource(pill)
        binding.tvStatus.setTextColor(Color.parseColor(pillText))

        show(
            binding.rowAge, "Age · Gender",
            listOfNotNull(e.age?.let { "$it yrs" }, e.gender?.takeIf { it.isNotBlank() })
                .joinToString(" · ").ifEmpty { null },
        )
        show(binding.rowBlood, "Blood type", e.bloodType)
        show(binding.rowSession, "Session", e.session?.replaceFirstChar { it.uppercase() })
        show(binding.rowBranch, "Branch", e.branchName)

        showVitals(e)

        val allergies = allergyList(e.allergies)
        binding.tvAllergies.isVisible = allergies.isNotEmpty()
        binding.tvAllergies.text = "Allergic to ${allergies.joinToString(", ")}"
        binding.tvNoAllergy.isVisible = allergies.isEmpty()
        binding.tvMedications.text = "Current medications: ${e.medications?.takeIf { it.isNotBlank() } ?: "–"}"
        binding.tvConditions.text = "Conditions: ${e.conditions?.takeIf { it.isNotBlank() } ?: "–"}"

        binding.tvSymptoms.text = e.symptoms?.takeIf { it.isNotBlank() } ?: "–"
        binding.tvDuration.text = "Duration: ${e.duration?.takeIf { it.isNotBlank() } ?: "–"}"

        binding.cardWaiting.isVisible = e.status == DoctorStatus.WAITING
        binding.btnCall.isVisible = e.status == DoctorStatus.CHECKED_IN
        binding.cardForm.isVisible = e.status == DoctorStatus.CALLED
        binding.cardReadOnly.isVisible = e.isFinished

        if (e.isFinished) {
            binding.tvRoDiagnosis.text = "Diagnosis: ${e.diagnosis?.takeIf { it.isNotBlank() } ?: "–"}"
            binding.tvRoNotes.text = "Notes: ${e.notes?.takeIf { it.isNotBlank() } ?: "–"}"
            binding.tvRoPrescription.text =
                e.prescription?.takeIf { it.isNotBlank() }?.let { "Prescription:\n$it" } ?: "No medicine prescribed"
        }
        showConflict()
    }

    private fun showVitals(e: DoctorQueueEntry) {
        val warn = Color.parseColor("#B42318")

        show(
            binding.rowBp, "Blood pressure",
            if (e.systolic != null && e.diastolic != null) "${e.systolic}/${e.diastolic} mmHg" else null,
            alwaysShow = true,
        )
        val bpHigh = (e.systolic ?: 0) >= 140 || (e.diastolic ?: 0) >= 90
        if (bpHigh) binding.rowBp.tvValue.setTextColor(warn)

        show(binding.rowTemp, "Temperature", e.temperature?.let { "${trimNumber(it)} °C" }, alwaysShow = true)
        if ((e.temperature ?: 0.0) >= 37.5) binding.rowTemp.tvValue.setTextColor(warn)

        show(binding.rowHr, "Heart rate", e.heartRate?.let { "$it bpm" }, alwaysShow = true)
        show(binding.rowWeight, "Weight", e.weightKg?.let { "${trimNumber(it)} kg" }, alwaysShow = true)
    }

    /** A missing value shows "–" when [alwaysShow], otherwise the row is left out. */
    private fun show(row: ViewLabelValueBinding, label: String, value: String?, alwaysShow: Boolean = false) {
        row.root.isVisible = alwaysShow || !value.isNullOrBlank()
        row.tvLabel.text = label
        row.tvValue.text = value ?: "–"
        row.tvValue.setTextColor(Color.parseColor("#0E2F33"))
    }

    /** Warns only; it never blocks finishing. */
    private fun showConflict() {
        val conflicts = allergyConflicts(
            binding.etPrescription.text?.toString().orEmpty(),
            viewModel.entry.value.allergies,
        )
        binding.tvConflict.isVisible = conflicts.isNotEmpty()
        binding.tvConflict.text = "Possible allergy conflict: ${conflicts.joinToString(", ")}"
    }

    private fun confirmFinish() {
        val diagnosis = binding.etDiagnosis.text?.toString()?.trim().orEmpty()
        if (diagnosis.isEmpty()) {
            binding.layoutDiagnosis.error = "Diagnosis is required"
            binding.etDiagnosis.requestFocus()
            return
        }
        val notes = binding.etNotes.text?.toString()?.trim().orEmpty()
        val prescription = binding.etPrescription.text?.toString()?.trim().orEmpty()

        val summary = if (prescription.isEmpty()) {
            "No medicine prescribed. The patient will be sent to the pharmacy to finish the visit."
        } else {
            "The prescription will be sent to the pharmacy."
        }
        val conflicts = allergyConflicts(prescription, viewModel.entry.value.allergies)
        val warning = if (conflicts.isEmpty()) "" else
            "\n\nPossible allergy conflict: ${conflicts.joinToString(", ")}"

        MaterialAlertDialogBuilder(this)
            .setTitle("Finish consultation?")
            .setMessage(summary + warning)
            .setNegativeButton("Back", null)
            .setPositiveButton("Finish") { _, _ -> viewModel.finish(diagnosis, notes, prescription) }
            .show()
    }

    companion object {
        private const val EXTRA_ENTRY = "entry"
        private val json = Json { ignoreUnknownKeys = true }

        fun open(context: Context, entry: DoctorQueueEntry) {
            context.startActivity(
                Intent(context, PatientDetailActivity::class.java)
                    .putExtra(EXTRA_ENTRY, json.encodeToString(DoctorQueueEntry.serializer(), entry))
            )
        }
    }
}
