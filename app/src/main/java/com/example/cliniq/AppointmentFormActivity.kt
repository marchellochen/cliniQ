package com.example.cliniq

import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.example.cliniq.databinding.ActivityAppointmentFormBinding
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class AppointmentFormActivity : BaseActivity() {

    private lateinit var binding: ActivityAppointmentFormBinding

    private var selectedDoctor: Doctor? = null

    private data class SessionOption(
        val scheduleId: Int,
        val name: String,
        val timeRange: String,
        val branch: String?,
        val available: Boolean,
        val slotsLeft: Int?
    )

    private data class DateOption(
        val date: LocalDate,
        val available: Boolean,
        val sessions: List<SessionOption>
    )

    private var dates: List<DateOption> = emptyList()
    private var selectedDate: DateOption? = null
    private var selectedSession: SessionOption? = null
    private var paymentMethod = PAY_BPJS
    private var isSubmitting = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAppointmentFormBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setupHeader(binding.header, "Book appointment")

        selectedDoctor = ClinicRepo.doctorFor(intent.getIntExtra(EXTRA_DOCTOR_ID, -1))
        val doctor = selectedDoctor
        if (doctor == null) {
            showMessage("Doctor information not found. Please select again.")
            finish()
            return
        }

        binding.tvDoctorInitial.text = doctorInitials(doctor.name)
        binding.tvDoctorName.text = doctor.name
        binding.tvDoctorInfo.text = doctor.specialty
        binding.btnChangeDoctor.setOnClickListener { finish() }

        binding.cardBpjs.setOnClickListener { selectPayment(PAY_BPJS) }
        binding.cardPrivateInsurance.setOnClickListener { selectPayment(PAY_INSURANCE) }
        binding.cardSelfPay.setOnClickListener { selectPayment(PAY_SELF) }
        binding.etBpjsNumber.doAfterTextChanged { binding.bpjsLayout.error = null }
        binding.etInsuranceProvider.doAfterTextChanged { binding.insuranceProviderLayout.error = null }
        binding.etInsuranceNumber.doAfterTextChanged { binding.insuranceNumberLayout.error = null }
        binding.btnConfirmAppointment.setOnClickListener { submit() }

        selectPayment(PAY_BPJS)
        loadSchedules(doctor)
    }

    private fun loadSchedules(doctor: Doctor) {
        binding.btnConfirmAppointment.isEnabled = false
        binding.tvScheduleMonth.text = "Loading…"

        launchSafely(
            onDone = { binding.btnConfirmAppointment.isEnabled = true },
            onError = {
                binding.tvScheduleMonth.text = ""
                showMessage(it.message ?: "Could not load the doctor's schedule.")
            }
        ) {
            val today = LocalDate.now()
            val lastDay = today.plusDays(DAYS_AHEAD.toLong() - 1)
            val schedules = DoctorProfileRepository().getSchedules(doctor.id)
            val taken = ClinicRepo
                .loadAvailability(doctor.id, today.toString(), lastDay.toString())
                .associate { (it.scheduleId to it.appointmentDate.take(10)) to it.booked }
            val now = LocalTime.now()

            dates = (0 until DAYS_AHEAD).mapNotNull { offset ->
                val day = today.plusDays(offset.toLong())
                val sessions = schedules
                    .filter { it.dayOfWeek == day.dayOfWeek.value }
                    .map { schedule ->
                        val used = taken[schedule.scheduleId to day.toString()] ?: 0
                        val left = schedule.quota?.let { (it - used).coerceAtLeast(0) }
                        val ended = offset == 0 &&
                            runCatching { LocalTime.parse(schedule.endTime) }.getOrNull()?.isBefore(now) == true
                        SessionOption(
                            scheduleId = schedule.scheduleId,
                            name = schedule.session.replaceFirstChar { it.uppercase() },
                            timeRange = "${schedule.startTime.take(5)} – ${schedule.endTime.take(5)}",
                            branch = schedule.branchName?.removePrefix("Medvera")?.trim()?.takeIf { it.isNotBlank() },
                            available = !ended && (left == null || left > 0),
                            slotsLeft = left
                        )
                    }
                if (sessions.isEmpty()) null else DateOption(day, sessions.any { it.available }, sessions)
            }

            selectedDate = dates.firstOrNull { it.available }
            selectedSession = selectedDate?.sessions?.firstOrNull { it.available }
            renderDates()
            renderSessions()
        }
    }

    private fun renderDates() {
        val container = binding.layoutDateOptions
        container.removeAllViews()
        binding.tvNoDates.isVisible = dates.none { it.available }
        binding.tvScheduleMonth.text = (selectedDate?.date ?: dates.firstOrNull()?.date)
            ?.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)).orEmpty()

        val today = LocalDate.now()
        dates.forEach { option ->
            val on = option == selectedDate
            val status = when {
                !option.available -> "Full"
                option.date == today -> "Today"
                else -> "Open"
            }
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setBackgroundResource(if (on) R.drawable.bg_chip_on else R.drawable.bg_card)
                alpha = if (option.available) 1f else 0.45f
                isClickable = option.available
                contentDescription = "${option.date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH))}, $status"
                setOnClickListener {
                    selectedDate = option
                    selectedSession = option.sessions.firstOrNull { it.available }
                    renderDates()
                    renderSessions()
                }
            }
            card.addView(label(option.date.format(DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)), 12f, if (on) R.color.teal_on_dark else R.color.muted, false))
            card.addView(label(option.date.dayOfMonth.toString(), 22f, if (on) R.color.white else R.color.ink, true))
            card.addView(label(status, 11f, if (on) R.color.teal_on_dark else R.color.muted, true))
            container.addView(card, LinearLayout.LayoutParams(dp(64), dp(76)).apply { marginEnd = dp(8) })
        }
    }

    private fun renderSessions() {
        val container = binding.layoutSessionOptions
        container.removeAllViews()
        val date = selectedDate
        val sessions = date?.sessions.orEmpty()
        binding.tvNoSessions.isVisible = date != null && sessions.none { it.available }
        container.isVisible = sessions.isNotEmpty()

        sessions.forEachIndexed { index, session ->
            val on = session == selectedSession
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(10), dp(10), dp(10))
                setBackgroundResource(if (on) R.drawable.bg_card_selected else R.drawable.bg_card)
                alpha = if (session.available) 1f else 0.45f
                isClickable = session.available
                setOnClickListener {
                    selectedSession = session
                    renderSessions()
                }
            }
            card.addView(label(session.name, 15f, R.color.ink, true, Gravity.START))
            card.addView(label(session.timeRange, 13f, R.color.ink_label, false, Gravity.START))
            session.branch?.let { card.addView(label(it, 12f, R.color.muted, false, Gravity.START)) }
            val note = when {
                !session.available && session.slotsLeft == 0 -> "Full"
                !session.available -> "Closed"
                session.slotsLeft != null -> "${session.slotsLeft} slots left"
                else -> null
            }
            note?.let { card.addView(label(it, 12f, R.color.teal_dark, true, Gravity.START)) }
            container.addView(card, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (index > 0) marginStart = dp(10)
            })
        }
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean, gravity: Int = Gravity.CENTER) =
        TextView(this).apply {
            this.text = text
            textSize = size
            this.gravity = gravity
            setTextColor(getColor(color))
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    private fun selectPayment(method: String) {
        paymentMethod = method
        binding.rbBpjs.isChecked = method == PAY_BPJS
        binding.rbPrivateInsurance.isChecked = method == PAY_INSURANCE
        binding.rbSelfPay.isChecked = method == PAY_SELF
        binding.layoutBpjsDetails.isVisible = method == PAY_BPJS
        binding.layoutInsuranceDetails.isVisible = method == PAY_INSURANCE
        binding.cardBpjs.setBackgroundResource(if (method == PAY_BPJS) R.drawable.bg_option_selected else R.drawable.bg_card)
        binding.cardPrivateInsurance.setBackgroundResource(if (method == PAY_INSURANCE) R.drawable.bg_option_selected else R.drawable.bg_card)
        binding.cardSelfPay.setBackgroundResource(if (method == PAY_SELF) R.drawable.bg_option_selected else R.drawable.bg_card)
    }

    private fun submit() {
        val date = selectedDate
        val session = selectedSession
        if (date == null || !date.available) {
            showMessage("Please choose an open date.")
            return
        }
        if (session == null || !session.available) {
            showMessage("Please choose an open session.")
            return
        }

        val bpjs = binding.etBpjsNumber.text.toString().trim()
        val provider = binding.etInsuranceProvider.text.toString().trim()
        val policy = binding.etInsuranceNumber.text.toString().trim()
        when (paymentMethod) {
            PAY_BPJS -> if (bpjs.length != 13) {
                binding.bpjsLayout.error = "BPJS number has 13 digits"
                return
            }
            PAY_INSURANCE -> {
                if (provider.isEmpty()) binding.insuranceProviderLayout.error = "Enter your insurance provider"
                if (policy.isEmpty()) binding.insuranceNumberLayout.error = "Enter your policy or member number"
                if (provider.isEmpty() || policy.isEmpty()) return
            }
        }
        if (isSubmitting) return

        val request = AppointmentBookingRequest(
            scheduleId = session.scheduleId,
            appointmentDate = date.date.toString(),
            paymentMethod = paymentMethod,
            bpjsNumber = bpjs.takeIf { paymentMethod == PAY_BPJS },
            insuranceProvider = provider.takeIf { paymentMethod == PAY_INSURANCE },
            insuranceNumber = policy.takeIf { paymentMethod == PAY_INSURANCE },
            symptoms = binding.etSymptoms.text.toString().trim()
        )

        isSubmitting = true
        binding.btnConfirmAppointment.isEnabled = false
        binding.btnConfirmAppointment.text = "Booking…"
        launchSafely(
            onDone = {
                isSubmitting = false
                binding.btnConfirmAppointment.isEnabled = true
                binding.btnConfirmAppointment.text = "Confirm booking"
            }
        ) {
            ClinicRepo.bookScheduled(request)
            showMessage("Appointment booked. Your ticket is in the Queue tab.")
            goHome(R.id.nav_queue)
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun showMessage(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    companion object {
        const val EXTRA_DOCTOR_ID = "doctorId"
        private const val DAYS_AHEAD = 14
        private const val PAY_BPJS = "BPJS"
        private const val PAY_INSURANCE = "PRIVATE_INSURANCE"
        private const val PAY_SELF = "SELF_PAY"
    }
}
