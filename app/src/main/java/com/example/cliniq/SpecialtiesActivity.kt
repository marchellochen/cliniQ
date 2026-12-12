package com.example.cliniq

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.cliniq.databinding.ActivitySpecialtiesBinding
import com.example.cliniq.databinding.ItemSpecialtyRowBinding

class SpecialtiesActivity : BaseActivity() {

    private lateinit var binding: ActivitySpecialtiesBinding

    private val bookingFlow: String
        get() = if (intent.getStringExtra(DoctorsActivity.EXTRA_BOOKING_FLOW) == DoctorsActivity.FLOW_APPOINTMENT) {
            DoctorsActivity.FLOW_APPOINTMENT
        } else {
            DoctorsActivity.FLOW_QUEUE
        }

    private var schedules: List<DoctorSchedule> = emptyList()
    private var branches: List<Pair<Int, String>> = emptyList()
    private var selectedBranch: Pair<Int, String>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySpecialtiesBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setupHeader(binding.header, "Find a specialist")

        binding.rvResults.layoutManager = LinearLayoutManager(this)
        binding.etSearchDoctor.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) = Unit
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) = Unit
            override fun afterTextChanged(s: Editable?) = render()
        })

        renderBranches()
        launchSafely {
            ClinicRepo.loadDoctors()
            render()
        }
        launchSafely {
            schedules = DoctorProfileRepository().getAllSchedules()
            branches = schedules
                .mapNotNull { s -> s.branchId?.let { id -> s.branchName?.takeIf { it.isNotBlank() }?.let { id to it } } }
                .distinctBy { it.first }
                .sortedBy { it.first }
            renderBranches()
            render()
        }
    }

    private fun shortBranch(name: String) = name.removePrefix("Medvera").trim().ifEmpty { name }

    private fun renderBranches() {
        val container = binding.layoutBranches
        container.removeAllViews()
        val options = listOf<Pair<Int, String>?>(null) + branches
        options.forEach { branch ->
            val on = branch?.first == selectedBranch?.first
            val chip = TextView(this).apply {
                text = branch?.let { shortBranch(it.second) } ?: "All branches"
                textSize = 13f
                gravity = Gravity.CENTER
                minHeight = dp(36)
                setPadding(dp(14), 0, dp(14), 0)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(getColor(if (on) R.color.white else R.color.ink_label))
                setBackgroundResource(if (on) R.drawable.bg_chip_on else R.drawable.bg_card)
                setOnClickListener {
                    selectedBranch = branch
                    renderBranches()
                    render()
                }
            }
            container.addView(chip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(36)).apply {
                marginEnd = dp(8)
            })
        }
    }

    private fun doctorsInBranch(): List<Doctor> {
        val branch = selectedBranch ?: return ClinicRepo.doctors
        val ids = schedules.filter { it.branchId == branch.first }.map { it.doctorId }.toSet()
        return ClinicRepo.doctors.filter { it.id in ids }
    }

    private fun render() {
        val query = binding.etSearchDoctor.text?.toString()?.trim().orEmpty()
        val doctors = doctorsInBranch()

        val specialties = SpecialtyCatalog.options
            .map { it to SpecialtyCatalog.doctorsFor(it, doctors) }
            .filter { it.second.isNotEmpty() }
            .filter { query.isEmpty() || it.first.name.contains(query, ignoreCase = true) || it.first.shortName.contains(query, ignoreCase = true) }

        val container = binding.layoutSpecialties
        container.removeAllViews()
        specialties.forEachIndexed { index, (option, list) ->
            val row = ItemSpecialtyRowBinding.inflate(LayoutInflater.from(this), container, false)
            row.divider.isVisible = index > 0
            row.ivIcon.setImageResource(option.iconRes)
            row.tvName.text = option.name
            row.tvCount.text = if (list.size == 1) "1 doctor" else "${list.size} doctors"
            row.row.setOnClickListener { openDoctors(list.first().specialty.trim(), option.name) }
            container.addView(row.root)
        }
        container.isVisible = specialties.isNotEmpty()

        val doctorMatches = if (query.isEmpty()) emptyList() else doctors.filter { it.name.contains(query, ignoreCase = true) }
        binding.tvResultsTitle.isVisible = doctorMatches.isNotEmpty()
        binding.rvResults.isVisible = doctorMatches.isNotEmpty()
        binding.rvResults.adapter = DoctorAdapter(doctorMatches, schedules.groupBy { it.doctorId }, true) { doctor ->
            startActivity(
                Intent(this, DoctorProfileActivity::class.java)
                    .putExtra("doctorId", doctor.id)
                    .putExtra(DoctorsActivity.EXTRA_BOOKING_FLOW, bookingFlow)
            )
        }

        binding.tvNoResults.isVisible = ClinicRepo.doctors.isNotEmpty() && specialties.isEmpty() && doctorMatches.isEmpty()
    }

    private fun openDoctors(specialty: String, title: String) {
        startActivity(
            Intent(this, DoctorsActivity::class.java)
                .putExtra("specialty", specialty)
                .putExtra(DoctorsActivity.EXTRA_TITLE, title)
                .putExtra(DoctorsActivity.EXTRA_BOOKING_FLOW, bookingFlow)
                .apply {
                    selectedBranch?.let {
                        putExtra(DoctorsActivity.EXTRA_BRANCH_ID, it.first)
                        putExtra(DoctorsActivity.EXTRA_BRANCH_NAME, it.second)
                    }
                }
        )
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
