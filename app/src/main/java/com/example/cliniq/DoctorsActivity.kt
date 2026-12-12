package com.example.cliniq

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import coil.transform.CircleCropTransformation
import com.example.cliniq.databinding.ActivityDoctorsBinding
import com.example.cliniq.databinding.ItemDoctorBinding
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

class DoctorsActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityDoctorsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val specialty = intent.getStringExtra("specialty")?.trim().orEmpty()
        val title = intent.getStringExtra(EXTRA_TITLE) ?: specialty.ifBlank { "All doctors" }
        val bookingFlow = intent.getStringExtra(EXTRA_BOOKING_FLOW) ?: FLOW_QUEUE
        val branchId = intent.getIntExtra(EXTRA_BRANCH_ID, -1).takeIf { it != -1 }
        val branchName = intent.getStringExtra(EXTRA_BRANCH_NAME)

        setupHeader(binding.header, title)
        binding.rvDoctors.layoutManager = LinearLayoutManager(this)

        launchSafely {
            ClinicRepo.loadDoctors()
            val schedules = DoctorProfileRepository().getAllSchedules()
            val branchDoctorIds = branchId?.let { id -> schedules.filter { it.branchId == id }.map { it.doctorId }.toSet() }

            val doctors = ClinicRepo.doctors
                .filter { specialty.isBlank() || it.specialty.trim().equals(specialty, ignoreCase = true) }
                .filter { branchDoctorIds == null || it.id in branchDoctorIds }
            val byDoctor = schedules
                .filter { branchId == null || it.branchId == branchId }
                .groupBy { it.doctorId }
            val sorted = doctors.sortedWith(
                compareBy<Doctor> { nextVisit(byDoctor[it.id].orEmpty()) == null }
                    .thenBy { nextVisit(byDoctor[it.id].orEmpty())?.first }
                    .thenBy { it.name.lowercase().removePrefix("dr. ") }
            )

            val count = if (doctors.size == 1) "1 doctor" else "${doctors.size} doctors"
            setHeader(binding.header, title, "$count · ${branchName ?: "all branches"}")

            binding.tvEmpty.isVisible = doctors.isEmpty()
            binding.rvDoctors.adapter = DoctorAdapter(sorted, byDoctor, specialty.isBlank()) { doctor ->
                startActivity(
                    Intent(this, DoctorProfileActivity::class.java)
                        .putExtra("doctorId", doctor.id)
                        .putExtra(EXTRA_BOOKING_FLOW, bookingFlow)
                )
            }
        }
    }

    companion object {
        const val EXTRA_BOOKING_FLOW = "booking_flow"
        const val EXTRA_TITLE = "title"
        const val EXTRA_BRANCH_ID = "branch_id"
        const val EXTRA_BRANCH_NAME = "branch_name"

        const val FLOW_APPOINTMENT = "appointment"
        const val FLOW_QUEUE = "queue"
    }
}

fun nextVisit(schedules: List<DoctorSchedule>, days: Int = 14): Pair<LocalDate, Boolean>? {
    val today = LocalDate.now()
    val now = LocalTime.now()
    for (offset in 0 until days) {
        val day = today.plusDays(offset.toLong())
        val open = schedules.any { s ->
            s.dayOfWeek == day.dayOfWeek.value &&
                (offset > 0 || runCatching { LocalTime.parse(s.endTime) }.getOrNull()?.isAfter(now) != false)
        }
        if (open) return day to (offset == 0)
    }
    return null
}

fun practiceDays(schedules: List<DoctorSchedule>): String =
    schedules.map { it.dayOfWeek }.distinct().sorted()
        .joinToString(" · ") { DayOfWeek.of(it.coerceIn(1, 7)).getDisplayName(TextStyle.SHORT, Locale.ENGLISH) }

fun doctorInitials(name: String): String =
    name.replaceFirst(Regex("(?i)^dr\\.?\\s*"), "")
        .split(" ", ",")
        .filter { it.isNotBlank() && it.first().isLetter() && !it.contains('.') }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifEmpty { "D" }

class DoctorAdapter(
    private val items: List<Doctor>,
    private val schedules: Map<Int, List<DoctorSchedule>>? = null,
    private val showSpecialty: Boolean = false,
    private val onClick: (Doctor) -> Unit
) : RecyclerView.Adapter<DoctorAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemDoctorBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ViewHolder(ItemDoctorBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val doctor = items[position]
        val b = holder.binding
        val context = b.root.context

        b.tvInitial.text = doctorInitials(doctor.name)
        b.ivPhoto.load(doctor.photoUrl?.takeIf { it.isNotBlank() }) {
            transformations(CircleCropTransformation())
            listener(onSuccess = { _, _ -> b.tvInitial.text = "" })
        }
        b.tvName.text = doctor.name
        b.tvMeta.text = listOfNotNull(
            doctor.specialty.takeIf { showSpecialty && it.isNotBlank() },
            doctor.room.takeIf { it.isNotBlank() },
            doctor.experienceYears?.takeIf { !showSpecialty }?.let { "$it yrs experience" }
        ).joinToString(" · ").ifEmpty { doctor.specialty }

        val list = schedules?.get(doctor.id).orEmpty()
        b.layoutNext.isVisible = schedules != null
        b.root.alpha = 1f
        if (schedules != null) {
            val next = nextVisit(list)
            when {
                next == null && list.isEmpty() -> {
                    b.tvNext.text = "No schedule yet"
                    b.tvNext.setBackgroundResource(R.drawable.bg_pill_gray)
                    b.tvNext.setTextColor(context.getColor(R.color.muted))
                    b.tvDays.text = "Check back later"
                    b.root.alpha = 0.6f
                }
                next == null -> {
                    b.tvNext.text = "Not in the next 2 weeks"
                    b.tvNext.setBackgroundResource(R.drawable.bg_pill_gray)
                    b.tvNext.setTextColor(context.getColor(R.color.muted))
                    b.tvDays.text = practiceDays(list)
                }
                next.second -> {
                    b.tvNext.text = "Available today"
                    b.tvNext.setBackgroundResource(R.drawable.bg_pill_teal)
                    b.tvNext.setTextColor(context.getColor(R.color.teal_dark))
                    b.tvDays.text = practiceDays(list)
                }
                else -> {
                    b.tvNext.text = "Next: " + next.first.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH))
                    b.tvNext.setBackgroundResource(R.drawable.bg_pill_blue)
                    b.tvNext.setTextColor(Color.parseColor("#1F5F99"))
                    b.tvDays.text = practiceDays(list)
                }
            }
        }

        b.root.setOnClickListener { onClick(doctor) }
    }
}
