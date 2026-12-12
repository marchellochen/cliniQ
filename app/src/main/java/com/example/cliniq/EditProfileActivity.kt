package com.example.cliniq

import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.TextView
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import com.example.cliniq.databinding.ActivityEditProfileBinding

class EditProfileActivity : BaseActivity() {

    private lateinit var binding: ActivityEditProfileBinding

    private val genders = listOf("Male", "Female")
    private val bloodTypes = listOf("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-", "Not sure")

    private var dob: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEditProfileBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setupHeader(binding.header, "Edit profile")

        binding.actGender.setAdapter(ArrayAdapter(this, android.R.layout.simple_list_item_1, genders))
        binding.actBloodType.setAdapter(ArrayAdapter(this, android.R.layout.simple_list_item_1, bloodTypes))

        val profile = ClinicRepo.profile
        dob = profile.dateOfBirth
        binding.etDob.setText(formatDob(dob))
        binding.etName.setText(profile.fullName.orEmpty())
        binding.etNik.setText(profile.nik.orEmpty())
        binding.etPhone.setText(profile.phone.orEmpty())
        binding.actGender.setText(profile.gender.orEmpty(), false)
        binding.actBloodType.setText(profile.bloodType.orEmpty(), false)
        binding.etAllergies.setText(profile.allergies.orEmpty())
        binding.etConditions.setText(profile.conditions.orEmpty())
        binding.etMedications.setText(profile.medications.orEmpty())

        binding.etName.doAfterTextChanged { binding.layoutName.error = null }
        binding.etNik.doAfterTextChanged { binding.layoutNik.error = null }
        binding.etPhone.doAfterTextChanged { binding.layoutPhone.error = null }

        binding.etDob.setOnClickListener {
            pickDob(dob) { picked ->
                dob = picked
                binding.etDob.setText(formatDob(picked))
            }
        }

        binding.btnSave.setOnClickListener { save() }
    }

    private fun save() {
        val name = binding.etName.value()
        val nik = binding.etNik.value()
        val phone = binding.etPhone.value()

        if (name == null) {
            binding.layoutName.error = "Enter your name"
            return
        }
        if (nik != null && nik.length != 16) {
            binding.layoutNik.error = "NIK has 16 digits"
            return
        }
        if (phone != null && phone.count { it.isDigit() } !in 7..15) {
            binding.layoutPhone.error = "Enter a valid phone number"
            return
        }

        val updated = ClinicRepo.profile.copy(
            fullName = name,
            nik = nik,
            dateOfBirth = dob,
            phone = phone,
            gender = binding.actGender.value(),
            bloodType = binding.actBloodType.value(),
            allergies = binding.etAllergies.value(),
            conditions = binding.etConditions.value(),
            medications = binding.etMedications.value(),
        )

        binding.btnSave.isEnabled = false
        launchSafely(onDone = { binding.btnSave.isEnabled = true }) {
            ClinicRepo.saveProfile(updated)
            Toast.makeText(this, "Profile saved", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun TextView.value(): String? = text.toString().trim().ifEmpty { null }
}
