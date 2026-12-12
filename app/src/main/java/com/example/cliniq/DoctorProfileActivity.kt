package com.example.cliniq

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import coil.load
import coil.transform.CircleCropTransformation
import com.example.cliniq.databinding.ActivityDoctorProfileBinding
import com.example.cliniq.databinding.ItemScheduleBinding
import com.example.cliniq.databinding.ViewDoctorHeaderBinding
import com.example.cliniq.databinding.ViewInfoItemBinding
import kotlinx.coroutines.launch

class DoctorProfileActivity : BaseActivity() {

    private lateinit var binding: ActivityDoctorProfileBinding

    private val doctorId by lazy { intent.getIntExtra("doctorId", -1) }

    private val isAppointmentFlow by lazy {
        intent.getStringExtra(DoctorsActivity.EXTRA_BOOKING_FLOW) == DoctorsActivity.FLOW_APPOINTMENT
    }

    private val viewModel: DoctorProfileViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                DoctorProfileViewModel(doctorId) as T
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDoctorProfileBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setupHeader(binding.screenHeader, "Doctor")

        if (doctorId == -1) {
            finish()
            return
        }

        binding.btnBook.text = if (isAppointmentFlow) "Book appointment" else "Get queue number"

        binding.btnRetry.setOnClickListener { viewModel.load() }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }
    }

    private fun render(state: DoctorProfileState) {
        binding.progress.visibility = if (state is DoctorProfileState.Loading) View.VISIBLE else View.GONE
        binding.errorView.visibility = if (state is DoctorProfileState.Error) View.VISIBLE else View.GONE
        binding.scrollContent.visibility = if (state is DoctorProfileState.Success) View.VISIBLE else View.GONE
        binding.btnBook.isEnabled = state is DoctorProfileState.Success && state.schedules.isNotEmpty()
        binding.btnBook.alpha = if (binding.btnBook.isEnabled) 1f else 0.5f

        when (state) {
            is DoctorProfileState.Error -> binding.tvError.text = state.message
            is DoctorProfileState.Success -> showProfile(state.doctor, state.schedules)
            DoctorProfileState.Loading -> Unit
        }
    }

    private fun showProfile(doctor: Doctor, schedules: List<DoctorSchedule>) {
        val header = ViewDoctorHeaderBinding.bind(binding.header.root)
        header.tvName.text = doctor.name
        header.tvSpecialty.text = doctor.specialty
        header.tvInitial.text = doctorInitials(doctor.name)
        header.ivPhoto.load(doctor.photoUrl?.takeIf { it.isNotBlank() }) {
            transformations(CircleCropTransformation())
            listener(onSuccess = { _, _ -> header.tvInitial.text = "" })
        }

        header.infoRow.removeAllViews()
        header.infoRow2.removeAllViews()
        doctor.room.takeIf { it.isNotBlank() }?.let { header.infoRow.addView(infoItem(header.infoRow, R.drawable.ic_location, it)) }
        doctor.experienceYears?.let {
            header.infoRow.addView(infoItem(header.infoRow, R.drawable.ic_work, "$it years experience", 16))
        }
        val branchNames = schedules.mapNotNull { it.branchName?.takeIf { n -> n.isNotBlank() } }.distinct()
        if (branchNames.isNotEmpty()) {
            val label = if (branchNames.size == 1) branchNames.first() else "${branchNames.size} branches"
            header.infoRow2.addView(infoItem(header.infoRow2, R.drawable.ic_branch, label))
        }
        header.infoRow2.visibility = if (branchNames.isEmpty()) View.GONE else View.VISIBLE

        val bio = doctor.bio?.takeIf { it.isNotBlank() }
        binding.tvBio.text = bio.orEmpty()
        binding.tvBio.visibility = if (bio == null) View.GONE else View.VISIBLE
        binding.tvAboutTitle.visibility = binding.tvBio.visibility

        binding.scheduleList.removeAllViews()
        schedules.forEachIndexed { index, schedule ->
            binding.scheduleList.addView(scheduleRow(binding.scheduleList, schedule, index > 0))
        }
        binding.scheduleList.visibility = if (schedules.isEmpty()) View.GONE else View.VISIBLE
        binding.tvNoSchedule.visibility = if (schedules.isEmpty()) View.VISIBLE else View.GONE

        binding.btnBook.setOnClickListener {
            val target = if (isAppointmentFlow) AppointmentFormActivity::class.java else FormActivity::class.java
            startActivity(Intent(this, target).putExtra("doctorId", doctor.id))
        }
    }

    private fun infoItem(parent: ViewGroup, icon: Int, text: String, marginStart: Int = 0): View {
        val item = ViewInfoItemBinding.inflate(LayoutInflater.from(this), parent, false)
        item.ivIcon.setImageResource(icon)
        item.ivIcon.imageTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.muted))
        item.tvText.text = text
        item.tvText.setTextColor(getColor(R.color.ink_label))
        (item.root.layoutParams as? ViewGroup.MarginLayoutParams)?.marginStart = marginStart.dp()
        return item.root
    }

    private fun scheduleRow(parent: ViewGroup, schedule: DoctorSchedule, showDivider: Boolean): View {
        val row = ItemScheduleBinding.inflate(LayoutInflater.from(this), parent, false)
        row.divider.visibility = if (showDivider) View.VISIBLE else View.GONE
        row.tvDay.text = java.time.DayOfWeek.of(schedule.dayOfWeek.coerceIn(1, 7))
            .getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH)
        row.tvSession.text = schedule.session.replaceFirstChar { it.uppercase() }
        row.tvBranch.text = schedule.branchName.orEmpty().removePrefix("Medvera").trim()
        row.tvBranch.visibility = if (schedule.branchName.isNullOrBlank()) View.GONE else View.VISIBLE
        row.tvTime.text = "${schedule.startTime.take(5)} – ${schedule.endTime.take(5)}"
        return row.root
    }

    private fun Int.dp() = (this * resources.displayMetrics.density).toInt()
}
