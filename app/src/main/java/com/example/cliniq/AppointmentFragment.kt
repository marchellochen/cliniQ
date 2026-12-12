package com.example.cliniq

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.example.cliniq.databinding.FragmentAppointmentBinding
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

class AppointmentFragment : Fragment() {

    private var _binding: FragmentAppointmentBinding? = null
    private val binding get() = _binding!!

    private val sessions = mutableMapOf<Int, DoctorSchedule>()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAppointmentBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnSearch.setOnClickListener { open(SpecialtiesActivity::class.java) }
        binding.rowSpecialties.setOnClickListener { open(SpecialtiesActivity::class.java) }
        binding.rowAllDoctors.setOnClickListener { open(DoctorsActivity::class.java) }
        binding.cardNextVisit.setOnClickListener {
            (requireActivity() as HomeActivity).showTab(R.id.nav_queue)
        }
        binding.swipeRefresh.setColorSchemeResources(R.color.teal)
        binding.swipeRefresh.setOnRefreshListener { load() }
        render()
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    private fun load() {
        launchSafely(onDone = { _binding?.swipeRefresh?.isRefreshing = false }) {
            if (ClinicRepo.doctors.isEmpty()) ClinicRepo.loadDoctors()
            ClinicRepo.refreshActive()
            val scheduleId = ClinicRepo.appointment?.takeIf { it.status == "booked" }?.scheduleId
            if (scheduleId != null && scheduleId !in sessions) {
                ClinicRepo.loadSchedule(scheduleId)?.let { sessions[scheduleId] = it }
            }
            render()
        }
    }

    private fun render() {
        val doctors = ClinicRepo.doctors
        val specialties = SpecialtyCatalog.options.count { SpecialtyCatalog.doctorsFor(it, doctors).isNotEmpty() }
        binding.tvSpecialtyCount.text = if (doctors.isEmpty()) "" else "$specialties specialties"
        binding.tvDoctorCount.text = if (doctors.isEmpty()) "" else "${doctors.size} doctors"

        val appt = ClinicRepo.appointment?.takeIf { it.status == "booked" }
        binding.layoutNextVisit.isVisible = appt != null
        if (appt == null) return

        val doctor = ClinicRepo.doctorFor(appt.doctorId)
        val date = appt.appointmentDate?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
        val schedule = appt.scheduleId?.let { sessions[it] }
        binding.tvNextDay.text = date?.dayOfWeek?.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).orEmpty()
        binding.tvNextDate.text = date?.dayOfMonth?.toString() ?: "–"
        binding.tvNextDoctor.text = doctor?.name ?: "Appointment"
        binding.tvNextSpecialty.text = doctor?.specialty.orEmpty()
        binding.tvNextSpecialty.isVisible = !doctor?.specialty.isNullOrBlank()
        binding.tvNextSession.text = schedule?.let {
            "${it.session.replaceFirstChar { c -> c.uppercase() }}, ${it.startTime.take(5)} – ${it.endTime.take(5)}"
        }.orEmpty()
        binding.tvNextSession.isVisible = schedule != null
        binding.tvNextQueue.text = "Queue ${appt.queueNo}"
    }

    private fun open(target: Class<*>) {
        startActivity(
            Intent(requireContext(), target)
                .putExtra(DoctorsActivity.EXTRA_BOOKING_FLOW, DoctorsActivity.FLOW_APPOINTMENT)
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
