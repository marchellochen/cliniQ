package com.example.cliniq

import android.graphics.Typeface
import android.view.LayoutInflater
import android.widget.LinearLayout
import androidx.core.view.isVisible
import com.example.cliniq.databinding.ItemMedicineBinding
import com.example.cliniq.databinding.ViewPharmacyTrackerBinding
import com.example.cliniq.databinding.ViewPrescriptionBinding

fun pharmacyStep(appt: Appointment): Int = when {
    appt.status == "completed" || appt.status == "done" -> 3
    appt.pharmacyStatus == "ready" -> 2
    appt.pharmacyStatus == "preparing" -> 1
    else -> 0
}

fun pharmacyHint(appt: Appointment): String = when (pharmacyStep(appt)) {
    0 -> "Your prescription has been sent to the pharmacy."
    1 -> "The pharmacist is preparing your medicine."
    2 -> "Your medicine is ready! Please go to the pharmacy counter."
    else -> "Medicine received. Get well soon!"
}

fun ViewPharmacyTrackerBinding.render(appt: Appointment) {
    val current = pharmacyStep(appt)
    val context = root.context

    val icons = listOf(ivStep1, ivStep2, ivStep3, ivStep4)
    val titles = listOf(tvStep1, tvStep2, tvStep3, tvStep4)

    icons.zip(titles).forEachIndexed { i, (icon, title) ->
        val done = i < current || current == 3

        icon.setImageResource(
            when {
                done -> R.drawable.ic_check_circle
                i == current -> R.drawable.bg_circle
                else -> R.drawable.bg_circle_outline
            }
        )
        title.setTextColor(
            context.getColor(if (i <= current) R.color.dark_navy else R.color.gray)
        )
        title.setTypeface(null, if (i == current && !done) Typeface.BOLD else Typeface.NORMAL)
    }
}

fun ViewPrescriptionBinding.render(prescription: Prescription, allergies: String?) {
    tvDiagnosis.text = prescription.diagnosis?.takeIf { it.isNotBlank() } ?: "–"

    tvNotes.text = prescription.notes.orEmpty()
    groupNotes.isVisible = !prescription.notes.isNullOrBlank()

    val matches = allergyMatches(prescription.items, allergies)
    layoutMedicines.showMedicines(prescription.items, matches.map { it.first }.toSet())
    tvNoMedicine.isVisible = prescription.items.isEmpty()

    layoutAllergyWarning.isVisible = matches.isNotEmpty()
    tvAllergyWarning.text = matches.joinToString("\n") { (medicine, allergy) ->
        "$medicine may match your recorded allergy \"$allergy\"."
    } + "\nPlease confirm with the pharmacist before taking it."
}

fun LinearLayout.showMedicines(items: List<PrescriptionItem>, flagged: Set<String> = emptySet()) {
    removeAllViews()
    val inflater = LayoutInflater.from(context)

    items.forEachIndexed { index, item ->
        val row = ItemMedicineBinding.inflate(inflater, this, true)
        row.divider.isVisible = index > 0
        row.tvMedicineName.text = item.medicineName
        row.tvQuantity.text = item.quantity?.let { "x$it" }.orEmpty()
        row.tvDosage.text = item.dosage.orEmpty()
        row.tvDosage.isVisible = !item.dosage.isNullOrBlank()
        row.tvInstructions.text = item.instructions.orEmpty()
        row.tvInstructions.isVisible = !item.instructions.isNullOrBlank()

        if (item.medicineName in flagged) {
            row.content.setBackgroundResource(R.drawable.bg_warning)
            row.tvMedicineName.setTextColor(context.getColor(R.color.danger))
            row.tvMedicineName.text = "⚠ ${item.medicineName}"
        }
    }
}

private val noAllergyWords = setOf("none", "no", "nil", "n/a", "-", "tidak ada", "tidak", "ga ada", "gak ada")

fun allergyList(allergies: String?): List<String> =
    allergies.orEmpty()
        .split(',', ';', '/', '\n')
        .map { it.trim() }
        .filter { it.isNotEmpty() && it.lowercase() !in noAllergyWords }

fun allergyMatch(medicineName: String, allergies: String?): String? =
    allergyList(allergies)
        .filter { it.length >= 3 }
        .firstOrNull { medicineName.contains(it, ignoreCase = true) }

fun allergyMatches(
    items: List<PrescriptionItem>,
    allergies: String?,
): List<Pair<String, String>> =
    items.mapNotNull { item ->
        allergyMatch(item.medicineName, allergies)?.let { item.medicineName to it }
    }
