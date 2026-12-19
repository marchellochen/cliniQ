package com.example.cliniq

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.viewModels
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.cliniq.databinding.ActivityPharmacyDetailBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What the pharmacy screen shows. The list has no diagnosis, so it stays null from there. */
@Serializable
data class PharmacyVisit(
    val appointmentId: Long,
    val pharmacyQueueNo: String? = null,
    val patientName: String? = null,
    val doctor: String? = null,
    val diagnosis: String? = null,
    val fromScan: Boolean = false,
    val insurance: String? = null,
    val allergies: String? = null,
    val prescription: String? = null,
) {
    companion object {
        fun from(scan: AdminScanResult) = PharmacyVisit(
            appointmentId = scan.appointmentId!!,
            pharmacyQueueNo = scan.pharmacyQueueNo,
            patientName = scan.patientName,
            doctor = scan.doctorName,
            diagnosis = scan.diagnosis,
            fromScan = true,
            insurance = scan.insuranceName,
            allergies = scan.allergies,
            prescription = scan.prescription,
        )

        fun from(entry: QueueEntry) = PharmacyVisit(
            appointmentId = entry.appointmentId!!,
            pharmacyQueueNo = entry.pharmacyQueueNo,
            patientName = entry.patientName,
            doctor = entry.doctorName,
            insurance = entry.insuranceName,
            allergies = entry.allergies,
            prescription = entry.prescription,
        )
    }
}

class PharmacyDetailActivity : BaseActivity() {

    override val requiredRole = UserRole.ADMIN

    private lateinit var binding: ActivityPharmacyDetailBinding
    private val viewModel: AdminActionViewModel by viewModels()

    private var visit: PharmacyVisit? = null
    private var redeemed: Boolean? = null
    private var amount: Long? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isFinishing) return

        val visit = intent.getStringExtra(EXTRA_VISIT)
            ?.let { runCatching { Json.decodeFromString(PharmacyVisit.serializer(), it) }.getOrNull() }
        if (visit == null) {
            finish()
            return
        }

        this.visit = visit
        binding = ActivityPharmacyDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setupHeader(binding.header, "Pharmacy")
        showVisit(visit)

        val hasPrescription = !visit.prescription.isNullOrBlank()
        redeemed = if (!hasPrescription) false
        else savedInstanceState?.takeIf { it.containsKey(KEY_REDEEMED) }?.getBoolean(KEY_REDEEMED)
        binding.btnYes.isEnabled = hasPrescription
        binding.btnNo.isEnabled = hasPrescription
        binding.btnYes.setOnClickListener { choose(true) }
        binding.btnNo.setOnClickListener { choose(false) }
        showChoice()

        setupAmount()

        binding.btnComplete.setOnClickListener { confirm(visit) }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        redeemed?.let { outState.putBoolean(KEY_REDEEMED, it) }
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        // The choice buttons are checkable, so Android restores their old look: draw them again
        if (::binding.isInitialized) showChoice()
    }

    private fun showVisit(visit: PharmacyVisit) {
        binding.tvPharmacyNo.text = visit.pharmacyQueueNo ?: "–"
        binding.tvPatient.text = visit.patientName ?: "Unknown patient"

        binding.rowDoctor.tvLabel.text = "Doctor"
        binding.rowDoctor.tvValue.text = visit.doctor ?: "–"
        binding.rowDiagnosis.tvLabel.text = "Diagnosis"
        binding.rowDiagnosis.tvValue.text = visit.diagnosis?.takeIf { it.isNotBlank() }
            ?: if (visit.fromScan) "–" else "Scan the patient's QR code to see it"
        binding.rowInsurance.tvLabel.text = "Insurance"
        binding.rowInsurance.tvValue.text = visit.insurance?.takeIf { it.isNotBlank() } ?: "–"

        val allergies = allergyList(visit.allergies)
        binding.tvAllergies.isVisible = allergies.isNotEmpty()
        binding.tvAllergies.text = "Allergic to ${allergies.joinToString(", ")}"
        binding.tvNoAllergies.isVisible = allergies.isEmpty()

        val conflicts = allergies.filter { visit.prescription.orEmpty().contains(it, ignoreCase = true) }
        binding.tvConflict.isVisible = conflicts.isNotEmpty()
        binding.tvConflict.text = conflicts.joinToString("\n") { "Possible allergy conflict: $it" }

        binding.tvPrescription.text =
            visit.prescription?.takeIf { it.isNotBlank() } ?: "No medicine prescribed"
    }

    private fun choose(value: Boolean) {
        redeemed = value
        binding.tvRedeemError.isVisible = false
        showChoice()
    }

    private fun showChoice() {
        binding.btnYes.isChecked = redeemed == true
        binding.btnNo.isChecked = redeemed == false
    }

    /** Keeps the field showing "Rp 150.000" while only digits are typed. */
    private fun setupAmount() {
        var formatting = false
        binding.etAmount.doAfterTextChanged { text ->
            if (formatting) return@doAfterTextChanged

            amount = text.toString().filter { it.isDigit() }.take(MAX_DIGITS).toLongOrNull()
            val shown = amount?.let { formatRupiah(it.toDouble()) }.orEmpty()

            formatting = true
            binding.etAmount.setText(shown)
            binding.etAmount.setSelection(binding.etAmount.length())
            formatting = false
            binding.tilAmount.error = null
        }
    }

    private fun confirm(visit: PharmacyVisit) {
        val choice = redeemed
        val total = amount

        binding.tvRedeemError.isVisible = choice == null
        binding.tilAmount.error = if (total == null) "Enter the payment amount" else null
        if (choice == null || total == null) return

        MaterialAlertDialogBuilder(this)
            .setTitle("Complete visit?")
            .setMessage(
                "${visit.pharmacyQueueNo.orEmpty()} · ${visit.patientName.orEmpty()}\n\n" +
                    "Redeem medicine: ${if (choice) "Yes" else "No"}\n" +
                    "Payment: ${formatRupiah(total.toDouble())}"
            )
            .setNegativeButton("Back", null)
            .setPositiveButton("Complete") { _, _ ->
                viewModel.send { AdminRepository.completePharmacy(visit.appointmentId, choice, total) }
            }
            .show()
    }

    private fun render(state: ActionState) {
        binding.btnComplete.isEnabled = state !is ActionState.Sending && state !is ActionState.Done
        binding.progress.visibility = if (state is ActionState.Sending) View.VISIBLE else View.GONE

        when (state) {
            is ActionState.Done -> {
                RecentScans.add(
                    state.result.pharmacyQueueNo ?: visit?.pharmacyQueueNo,
                    visit?.patientName,
                    RecentScans.COMPLETED,
                )
                val message = state.result.message?.takeIf { it.isNotBlank() } ?: "Visit completed"
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                finish()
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
        private const val EXTRA_VISIT = "visit"
        private const val KEY_REDEEMED = "redeemed"
        private const val MAX_DIGITS = 12

        fun open(context: Context, visit: PharmacyVisit) {
            context.startActivity(
                Intent(context, PharmacyDetailActivity::class.java)
                    .putExtra(EXTRA_VISIT, Json.encodeToString(PharmacyVisit.serializer(), visit))
            )
        }
    }
}
