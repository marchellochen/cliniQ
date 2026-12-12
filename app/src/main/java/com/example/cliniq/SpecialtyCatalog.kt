package com.example.cliniq

data class SpecialtyOption(
    val name: String,
    val shortName: String,
    val keyword: String,
    val iconRes: Int
)

object SpecialtyCatalog {

    val options = listOf(
        SpecialtyOption("General Practice", "General", "General Practi", R.drawable.ic_specialty_general),
        SpecialtyOption("Internal Medicine", "Internal", "Internal", R.drawable.ic_specialty_internal),
        SpecialtyOption("Pediatrics", "Pediatrics", "Pediatric", R.drawable.ic_specialty_pediatrics),
        SpecialtyOption("Obstetrics & Gynecology", "OB-GYN", "Gynecolog", R.drawable.ic_specialty_obgyn),
        SpecialtyOption("Cardiology", "Cardiology", "Cardio", R.drawable.ic_specialty_cardiology),
        SpecialtyOption("Neurology", "Neurology", "Neuro", R.drawable.ic_specialty_neurology),
        SpecialtyOption("General Surgery", "Surgery", "Surgery", R.drawable.ic_specialty_surgery),
        SpecialtyOption("Dermatology", "Skin", "Dermat", R.drawable.ic_specialty_dermatology),
        SpecialtyOption("Ophthalmology", "Eye", "Ophthalm", R.drawable.ic_specialty_ophthalmology),
        SpecialtyOption("Ear, Nose & Throat", "ENT", "Ear, Nose", R.drawable.ic_specialty_ent),
        SpecialtyOption("Dentistry", "Dental", "Dent", R.drawable.ic_specialty_dentistry)
    )

    fun doctorsFor(option: SpecialtyOption, doctors: List<Doctor>): List<Doctor> =
        doctors.filter { it.specialty.contains(option.keyword, ignoreCase = true) }

    fun specialtyFor(option: SpecialtyOption, doctors: List<Doctor>): String? =
        doctorsFor(option, doctors).firstOrNull()?.specialty
}
