package com.example.cliniq

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

import androidx.appcompat.widget.AppCompatImageView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment

import com.example.cliniq.databinding.FragmentHomeBinding
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    // =====================================
    // CREATE VIEW
    // =====================================

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding = FragmentHomeBinding.inflate(inflater, container, false)

        return binding.root
    }


    // =====================================
    // VIEW INITIALIZATION
    // =====================================

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnBook.setOnClickListener { openSpecialties(DoctorsActivity.FLOW_QUEUE) }
        binding.btnFindDoctor.setOnClickListener { openSpecialties(DoctorsActivity.FLOW_APPOINTMENT) }
        binding.tvUpcomingBook.setOnClickListener { openSpecialties(DoctorsActivity.FLOW_APPOINTMENT) }
        binding.cardSearch.setOnClickListener { openSpecialties(DoctorsActivity.FLOW_QUEUE) }
        binding.tvSeeAll.setOnClickListener { openSpecialties(DoctorsActivity.FLOW_QUEUE) }

        binding.btnScanQr.setOnClickListener {
            startActivity(Intent(requireContext(), StaffScanActivity::class.java))
        }
        binding.btnConsultations.setOnClickListener {
            startActivity(Intent(requireContext(), ConsultationsActivity::class.java))
        }
        binding.btnPharmacy.setOnClickListener {
            startActivity(Intent(requireContext(), PharmacyActivity::class.java))
        }

        binding.cardActive.setOnClickListener { showQueueTab() }
        binding.cardUpcoming.setOnClickListener { showQueueTab() }
    }

    private fun showQueueTab() {
        (requireActivity() as HomeActivity).showTab(R.id.nav_queue)
    }

    // =====================================
    // NAVIGATION
    // =====================================

    private fun openSpecialties(flow: String) {

        val context = requireContext()
        val host = requireActivity() as HomeActivity

        // Activate the correct bottom navigation tab.
        val targetTab = if (flow == DoctorsActivity.FLOW_QUEUE) {
            R.id.nav_queue
        } else {
            R.id.nav_appointments
        }

        host.showTab(targetTab)

        // Open specialty selection and pass the booking flow.
        val intent = Intent(
            context,
            SpecialtiesActivity::class.java
        ).apply {
            putExtra(
                DoctorsActivity.EXTRA_BOOKING_FLOW,
                flow
            )
        }

        startActivity(intent)
    }


    private fun openDoctors(
        specialty: String,
        flow: String = DoctorsActivity.FLOW_QUEUE
    ) {

        val context = requireContext()
        val host = requireActivity() as HomeActivity

        val targetTab = if (flow == DoctorsActivity.FLOW_QUEUE) {
            R.id.nav_queue
        } else {
            R.id.nav_appointments
        }

        host.showTab(targetTab)

        val intent = Intent(
            context,
            DoctorsActivity::class.java
        ).apply {
            putExtra("specialty", specialty)

            putExtra(
                DoctorsActivity.EXTRA_BOOKING_FLOW,
                flow
            )
        }

        startActivity(intent)
    }


    // =====================================
    // REFRESH HOME DATA
    // =====================================

    override fun onResume() {
        super.onResume()

        render()

        launchSafely(
            onDone = {
                if (_binding != null) {
                    render()
                }
            }
        ) {
            ClinicRepo.refreshHome()
        }
    }


    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }


    private fun render() {
        binding.tvGreeting.text = greeting()
        binding.tvPatientName.text = ClinicRepo.displayName
        binding.tvAvatar.text = initials(ClinicRepo.displayName)

        binding.layoutStaff.isVisible = ClinicRepo.profile.isStaff == true

        val message = ClinicRepo.lastMessage
        binding.tvMessage.isVisible = message != null
        binding.tvMessage.text = message.orEmpty()

        val appt = ClinicRepo.appointment
        val today = LocalDate.now().toString()
        val day = appt?.appointmentDate?.take(10)
        val bookedLater = appt?.status == "booked" && day != null && day != today

        renderActive(appt?.takeUnless { bookedLater })
        renderUpcoming(appt?.takeIf { it.status == "booked" })
        renderSpecialties()
    }

    private fun renderActive(appt: Appointment?) {
        binding.cardActive.isVisible = appt != null
        if (appt == null) return

        val doctor = ClinicRepo.doctorFor(appt.doctorId)
        val room = doctor?.room?.takeIf { it.isNotBlank() }
        val doctorLine = listOfNotNull(doctor?.name, room).joinToString(" · ")

        binding.tvActiveLabel.text = "Your number"
        binding.tvActive.text = appt.queueNo
        binding.layoutActiveSide.isVisible = false
        binding.btnTicket.text = "View ticket"
        binding.tvQueueDescription.text = doctorLine

        when (appt.status) {
            "booked" -> {
                binding.tvQueueStatus.text = "Today's appointment"
                setActivePill("Check in", R.drawable.bg_pill_amber, "#8A4B0A")
                binding.tvQueueDescription.text = "Check in when you arrive at the clinic."
            }
            "called" -> {
                binding.tvQueueStatus.text = "Today's queue"
                setActivePill("Your turn", R.drawable.bg_pill_amber, "#8A4B0A")
                binding.tvQueueDescription.text =
                    if (room != null) "Please go to $room now." else "Please go to the doctor's room now."
            }
            "awaiting_medicine" -> {
                val ready = appt.pharmacyStatus == "ready"
                binding.tvQueueStatus.text = "Pharmacy"
                binding.tvActiveLabel.text = "Pharmacy number"
                binding.tvActive.text = appt.pharmacyQueueNo ?: "–"
                if (ready) setActivePill("Medicine ready", R.drawable.bg_pill_amber, "#8A4B0A")
                else setActivePill("Preparing", R.drawable.bg_pill_teal, "#0A5560")
                binding.tvQueueDescription.text = pharmacyHint(appt)
                binding.btnTicket.text = "Details"
            }
            "done", "completed" -> {
                binding.tvQueueStatus.text = "Today's visit"
                setActivePill("Completed", R.drawable.bg_pill_green, "#1E6B3A")
            }
            else -> {
                val ahead = ClinicRepo.peopleAhead
                binding.tvQueueStatus.text = "Today's queue"
                setActivePill(
                    if (ahead == 0) "You're next" else "$ahead ahead of you",
                    R.drawable.bg_pill_amber,
                    "#8A4B0A"
                )
                binding.layoutActiveSide.isVisible = true
                binding.tvActiveSideLabel.text = "Ahead of you"
                binding.tvActiveSide.text = ahead.toString()
            }
        }
    }

    private fun setActivePill(text: String, background: Int, color: String) {
        binding.tvActivePill.text = text
        binding.tvActivePill.setBackgroundResource(background)
        binding.tvActivePill.setTextColor(Color.parseColor(color))
    }

    private fun renderUpcoming(appt: Appointment?) {
        val date = appt?.appointmentDate
            ?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
        binding.cardUpcoming.isVisible = appt != null
        binding.layoutUpcomingEmpty.isVisible = appt == null
        if (appt == null) return

        val doctor = ClinicRepo.doctorFor(appt.doctorId)
        binding.tvUpcomingDay.text = date?.dayOfWeek?.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).orEmpty()
        binding.tvUpcomingDate.text = date?.dayOfMonth?.toString() ?: "–"
        binding.tvUpcomingDoctor.text = doctor?.name ?: "Appointment"
        binding.tvUpcomingInfo.text = "Queue ${appt.queueNo}"
    }

    private fun greeting(): String = when (LocalTime.now().hour) {
        in 4..11 -> "Good morning,"
        in 12..16 -> "Good afternoon,"
        in 17..21 -> "Good evening,"
        else -> "Hello,"
    }

    private fun initials(name: String): String =
        name.split(" ").filter { it.isNotBlank() }.take(2)
            .joinToString("") { it.first().uppercase() }
            .ifEmpty { "?" }

    private fun renderSpecialties() {
        val container = binding.layoutSpecialties
        container.removeAllViews()
        binding.tvSpecialtyEmpty.isVisible = false

        val density = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        SpecialtyCatalog.options.forEach { option ->
            val actualSpecialty = SpecialtyCatalog.specialtyFor(option, ClinicRepo.doctors)

            val tile = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(dp(76), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(10)
                    topMargin = dp(10)
                }
                isClickable = true
                isFocusable = true
                alpha = if (actualSpecialty != null) 1f else 0.5f
            }

            val icon = AppCompatImageView(requireContext()).apply {
                setImageResource(option.iconRes)
                imageTintList = ColorStateList.valueOf(requireContext().getColor(R.color.teal))
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setPadding(dp(18), dp(18), dp(18), dp(18))
                setBackgroundResource(R.drawable.bg_card)
                contentDescription = option.name
            }
            tile.addView(icon, LinearLayout.LayoutParams(dp(76), dp(60)))

            val title = TextView(requireContext()).apply {
                text = option.shortName
                textSize = 12f
                gravity = Gravity.CENTER
                maxLines = 1
                setTextColor(requireContext().getColor(R.color.ink_label))
                setTypeface(typeface, Typeface.BOLD)
            }
            tile.addView(
                title,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { topMargin = dp(6) }
            )

            tile.setOnClickListener {
                if (actualSpecialty != null) {
                    openDoctors(actualSpecialty, DoctorsActivity.FLOW_QUEUE)
                } else {
                    Toast.makeText(requireContext(), "No doctors are available in this specialty yet.", Toast.LENGTH_SHORT).show()
                }
            }

            container.addView(tile)
        }
    }
}
