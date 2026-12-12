package com.example.cliniq

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.example.cliniq.databinding.ActivitySpecialtiesBinding
import com.example.cliniq.databinding.ItemSpecialtyRowBinding

class SpecialtiesActivity : BaseActivity() {

    private lateinit var binding: ActivitySpecialtiesBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySpecialtiesBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setupHeader(binding.header, "Find a specialist")

        binding.etSearchDoctor.doAfterTextChanged { render() }

        launchSafely {
            ClinicRepo.loadDoctors()
            render()
        }
    }

    private fun render() {
        val query = binding.etSearchDoctor.text.toString().trim()
        val container = binding.layoutSpecialties
        container.removeAllViews()

        for (option in SpecialtyCatalog.options) {
            val doctors = SpecialtyCatalog.doctorsFor(option, ClinicRepo.doctors)
            if (doctors.isEmpty()) continue
            if (query.isNotEmpty() && !option.name.contains(query, ignoreCase = true)) continue

            val row = ItemSpecialtyRowBinding.inflate(LayoutInflater.from(this), container, false)
            row.divider.isVisible = container.childCount > 0
            row.ivIcon.setImageResource(option.iconRes)
            row.tvName.text = option.name
            row.tvCount.text = if (doctors.size == 1) "1 doctor" else "${doctors.size} doctors"
            row.row.setOnClickListener { openDoctors(doctors.first().specialty, option.name) }
            container.addView(row.root)
        }

        container.isVisible = container.childCount > 0
        binding.tvNoResults.isVisible = ClinicRepo.doctors.isNotEmpty() && container.childCount == 0
    }

    private fun openDoctors(specialty: String, title: String) {
        val intent = Intent(this, DoctorsActivity::class.java)
        intent.putExtra("specialty", specialty)
        intent.putExtra(DoctorsActivity.EXTRA_TITLE, title)
        intent.putExtra(
            DoctorsActivity.EXTRA_BOOKING_FLOW,
            getIntent().getStringExtra(DoctorsActivity.EXTRA_BOOKING_FLOW) ?: DoctorsActivity.FLOW_QUEUE
        )
        startActivity(intent)
    }
}
