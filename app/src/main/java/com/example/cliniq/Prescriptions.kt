package com.example.cliniq

import android.view.LayoutInflater
import android.widget.LinearLayout
import androidx.core.view.isVisible
import com.example.cliniq.databinding.ItemMedicineBinding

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
