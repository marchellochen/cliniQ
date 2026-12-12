package com.example.cliniq

import android.os.Bundle
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.example.cliniq.databinding.ActivityFormBinding

class FormActivity : BaseActivity() {

    private lateinit var binding: ActivityFormBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityFormBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setupHeader(binding.header, "Get queue number")

        val doctor = ClinicRepo.doctorFor(intent.getIntExtra("doctorId", -1))
        if (doctor == null) {
            finish()
            return
        }

        binding.tvDoctorInitial.text = doctorInitials(doctor.name)
        binding.tvDoctorName.text = doctor.name
        binding.tvDoctorInfo.text = doctor.specialty
        binding.btnChangeDoctor.setOnClickListener { finish() }
        binding.etSymptoms.doAfterTextChanged { binding.symptomsLayout.error = null }

        launchSafely(onError = { binding.layoutNowServing.isVisible = false }) {
            val now = ClinicRepo.getNowServing(doctor.id)
            binding.tvNowServing.text = now.queueNo?.let { "Now serving $it" } ?: "No one is being served yet"
            binding.tvWaiting.text = if (now.waitingCount == 0) "No queue" else "${now.waitingCount} waiting"
            binding.layoutNowServing.isVisible = true
        }

        binding.btnSubmit.setOnClickListener {
            val symptoms = binding.etSymptoms.text.toString().trim()
            if (symptoms.isEmpty()) {
                binding.symptomsLayout.error = "Tell the doctor what's bothering you"
                return@setOnClickListener
            }

            binding.btnSubmit.isEnabled = false
            launchSafely(onDone = { binding.btnSubmit.isEnabled = true }) {
                ClinicRepo.book(doctor, symptoms, binding.etDuration.text.toString().trim())
                goHome(R.id.nav_queue)
            }
        }
    }
}
