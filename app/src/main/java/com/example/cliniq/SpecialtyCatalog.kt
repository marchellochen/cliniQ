package com.example.cliniq

data class SpecialtyOption(
    val name: String,
    val shortName: String,
    val keywords: List<String>,
    val iconRes: Int,
    val excludedKeywords: List<String> = emptyList()
)

object SpecialtyCatalog {

    val options = listOf(
        SpecialtyOption(
            "General Practice", "General",
            listOf("dokter umum", "general practitioner", "general practice", "general medicine", "umum"),
            R.drawable.ic_specialty_general,
            listOf("surgery", "bedah")
        ),
        SpecialtyOption(
            "Internal Medicine", "Internal",
            listOf("penyakit dalam", "internal medicine", "sp.pd"),
            R.drawable.ic_specialty_internal
        ),
        SpecialtyOption(
            "Pediatrics", "Pediatrics",
            listOf("anak", "pediatric", "pediatri", "sp.a"),
            R.drawable.ic_specialty_pediatrics,
            listOf("bedah anak", "pediatric surgery")
        ),
        SpecialtyOption(
            "Obstetrics & Gynecology", "OB-GYN",
            listOf("obstetri", "obstetric", "ginekologi", "gynecol", "obgyn", "kandungan", "sp.og"),
            R.drawable.ic_specialty_obgyn
        ),
        SpecialtyOption(
            "Cardiology", "Cardiology",
            listOf("jantung", "cardiology", "cardio", "kardiologi", "sp.jp"),
            R.drawable.ic_specialty_cardiology,
            listOf("cardiothoracic", "thoracic", "bedah")
        ),
        SpecialtyOption(
            "Neurology", "Neurology",
            listOf("neurolog", "saraf", "sp.n"),
            R.drawable.ic_specialty_neurology,
            listOf("bedah saraf", "neurosurgery")
        ),
        SpecialtyOption(
            "General Surgery", "Surgery",
            listOf("general surgery", "surgery", "bedah umum", "sp.b"),
            R.drawable.ic_specialty_surgery
        ),
        SpecialtyOption(
            "Dermatology", "Skin",
            listOf("kulit", "dermat", "venereolog", "sp.dv"),
            R.drawable.ic_specialty_dermatology
        ),
        SpecialtyOption(
            "Ophthalmology", "Eye",
            listOf("mata", "eye", "ophthalm", "oftalm", "sp.m"),
            R.drawable.ic_specialty_ophthalmology
        ),
        SpecialtyOption(
            "Ear, Nose & Throat", "ENT",
            listOf("ent", "tht", "telinga", "hidung", "tenggorok", "otorinolaring"),
            R.drawable.ic_specialty_ent
        ),
        SpecialtyOption(
            "Dentistry", "Dental",
            listOf("dokter gigi", "dentistry", "dental", "gigi", "odont"),
            R.drawable.ic_specialty_dentistry
        )
    )

    fun matches(doctorSpecialty: String, option: SpecialtyOption): Boolean {
        val value = doctorSpecialty.trim()
        if (option.excludedKeywords.any { value.contains(it, ignoreCase = true) }) return false
        return option.keywords.any { keyword ->
            if (keyword.length <= 3) {
                Regex("\\b${Regex.escape(keyword)}\\b", RegexOption.IGNORE_CASE).containsMatchIn(value)
            } else {
                value.contains(keyword, ignoreCase = true)
            }
        }
    }

    fun specialtyFor(option: SpecialtyOption, doctors: List<Doctor>): String? =
        doctors.firstOrNull { matches(it.specialty, option) }?.specialty?.trim()

    fun doctorsFor(option: SpecialtyOption, doctors: List<Doctor>): List<Doctor> {
        val specialty = specialtyFor(option, doctors) ?: return emptyList()
        return doctors.filter { it.specialty.trim().equals(specialty, ignoreCase = true) }
    }
}
