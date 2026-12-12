package com.example.cliniq

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.cliniq.databinding.FragmentQueueBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class QueueFragment : Fragment() {

    private var _binding: FragmentQueueBinding? = null
    private val binding get() = _binding!!

    private val viewModel: QueueViewModel by viewModels()

    // The QR code is only redrawn when the token changes
    private var shownQr: String? = null

    private val dateFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentQueueBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Pull down to refresh
        binding.swipeRefresh.setColorSchemeResources(R.color.teal)
        binding.swipeRefresh.setOnRefreshListener {
            viewLifecycleOwner.lifecycleScope.launch {
                viewModel.refresh()
                binding.swipeRefresh.isRefreshing = false
            }
        }

        // Draw whatever the ViewModel has
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }

        // While this tab is on screen, refresh every 5 seconds.
        // Stops when the ticket is completed and pauses when the tab is left.
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    viewModel.refresh()
                    val status = (viewModel.state.value as? QueueState.Success)
                        ?.data?.appointment?.status
                    if (status == "done" || status == "completed") break
                    delay(5_000)
                }
            }
        }

        binding.btnCancel.setOnClickListener {
            val appt = ClinicRepo.appointment ?: return@setOnClickListener

            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Cancel appointment?")
                .setMessage(
                    if (appt.status == "booked") "Your booking (${appt.queueNo}) will be released."
                    else "You'll lose your place in the queue (${appt.queueNo})."
                )
                .setNegativeButton("Keep it", null)
                .setPositiveButton("Cancel appointment") { _, _ ->
                    binding.btnCancel.isEnabled = false
                    launchSafely(onDone = { binding.btnCancel.isEnabled = true }) {
                        ClinicRepo.cancelAppointment()
                        viewModel.refresh()
                        toast("Appointment cancelled")
                    }
                }
                .show()
        }

        binding.btnCheckIn.setOnClickListener {
            binding.btnCheckIn.isEnabled = false
            launchSafely(onDone = { binding.btnCheckIn.isEnabled = true }) {
                ClinicRepo.checkIn()
                viewModel.refresh()
                toast("Checked in. You're in the queue!")
            }
        }

        binding.btnDone.setOnClickListener {
            binding.btnDone.isEnabled = false
            launchSafely(onDone = { binding.btnDone.isEnabled = true }) {
                ClinicRepo.completePickup()
                viewModel.refresh()
                toast("Medicine received. Session complete!")
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        shownQr = null
        _binding = null
    }

    private fun render(state: QueueState) {
        when (state) {
            QueueState.Loading -> {
                binding.layoutEmpty.isVisible = false
                binding.tvLive.isVisible = false
                binding.layoutTicket.isVisible = false
                binding.layoutPharmacy.isVisible = false
                binding.prescriptionCard.root.isVisible = false
            }

            is QueueState.Error -> {
                binding.tvEmpty.text = "Couldn't load your queue"
                binding.tvEmptySub.text = "${state.message}\nPull down to try again."
                binding.layoutEmpty.isVisible = true
                binding.tvLive.isVisible = false
                binding.layoutTicket.isVisible = false
                binding.layoutPharmacy.isVisible = false
                binding.prescriptionCard.root.isVisible = false
            }

            is QueueState.Success -> renderTicket(state.data)
        }
    }

    private fun renderTicket(data: QueueData) {
        val appt = data.appointment
        val status = appt?.status

        binding.tvEmpty.text = "No active queue"
        binding.tvEmptySub.text = "Book a doctor from Home to get a queue number."
        binding.layoutEmpty.isVisible = appt == null
        binding.tvLive.isVisible = status == "waiting" || status == "called" || status == "awaiting_medicine"
        binding.layoutPharmacy.isVisible = status == "awaiting_medicine"
        binding.layoutTicket.isVisible =
            status == "booked" || status == "waiting" || status == "called" ||
                status == "done" || status == "completed"

        val prescription = data.prescription
        binding.prescriptionCard.root.isVisible = prescription != null
        if (prescription != null) {
            binding.prescriptionCard.render(prescription, ClinicRepo.profile.allergies)
        }

        if (appt == null) {
            shownQr = null
            return
        }

        if (status == "awaiting_medicine") {
            renderPharmacy(appt)
            return
        }

        when (status) {
            "called" -> setStatus("Your turn", R.drawable.bg_pill_amber, "#8A4B0A")
            "booked" -> setStatus("Booked", R.drawable.bg_pill_blue, "#1F5F99")
            "done", "completed" -> setStatus("Completed", R.drawable.bg_pill_green, "#1E6B3A")
            else -> setStatus("Waiting", R.drawable.bg_pill_teal, "#0A5560")
        }

        val doctor = data.doctor
        val room = doctor?.room?.takeIf { it.isNotBlank() }
        binding.tvQueueNo.text = appt.queueNo
        binding.tvDoctorName.text = doctor?.name.orEmpty()
        binding.tvDoctorInfo.text = listOfNotNull(
            doctor?.specialty?.takeIf { it.isNotBlank() },
            room
        ).joinToString(" · ")
        binding.tvDoctorInfo.isVisible = binding.tvDoctorInfo.text.isNotEmpty()

        val date = appt.appointmentDate?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
        val isToday = date == LocalDate.now()
        binding.tvSchedule.text = listOfNotNull(
            if (isToday) "Today" else date?.format(dateFormat),
            data.session?.replaceFirstChar { it.uppercase() },
        ).joinToString(" · ")

        val called = status == "called"
        binding.layoutTurnBanner.isVisible = called
        binding.layoutNext.isVisible = called
        binding.tvTurnRoom.text = if (room != null) "Please go to $room now." else "Please go to the doctor's room now."

        val showQr = status == "waiting" && !appt.qrToken.isNullOrBlank()
        binding.layoutQr.isVisible = showQr
        if (showQr && shownQr != appt.qrToken) {
            binding.ivQr.setImageBitmap(qrBitmap(appt.qrToken!!))
            shownQr = appt.qrToken
        }

        val serving = data.nowServing
        binding.cardNowServing.isVisible = (status == "waiting" || called) && serving != null
        binding.tvServingNo.text = serving?.queueNo ?: "–"
        if (called) {
            binding.tvServingNo.text = appt.queueNo
            binding.tvServingNo.setTextColor(Color.parseColor("#8A4B0A"))
            binding.tvServingSub.text = "that's you"
            binding.tvServingSub.isVisible = true
            binding.tvStat2Label.text = "Room"
            binding.tvWaitingCount.text = room ?: "–"
            binding.tvStat2Sub.isVisible = false
        } else {
            binding.tvServingNo.setTextColor(requireContext().getColor(R.color.ink))
            binding.tvServingSub.isVisible = false
            binding.tvStat2Label.text = "Ahead of you"
            val ahead = ClinicRepo.peopleAhead
            binding.tvWaitingCount.text = ahead.toString()
            binding.tvStat2Sub.text = if (ahead == 1) "person" else "people"
            binding.tvStat2Sub.isVisible = true
        }

        binding.btnCheckIn.isVisible = status == "booked" && isToday
        binding.btnCancel.isVisible = status == "waiting" || status == "booked"
    }

    private fun renderPharmacy(appt: Appointment) {
        val step = pharmacyStep(appt)
        binding.tvPharmacyNo.text = appt.pharmacyQueueNo ?: "–"
        binding.tvPharmacyFrom.text = "from ${appt.queueNo}"
        binding.tvPharmacyHint.text = pharmacyHint(appt)
        binding.pharmacyTracker.render(appt)

        val ready = step == 2
        binding.tvPharmacyStatus.text = when (step) {
            0 -> "Sent to pharmacy"
            1 -> "Preparing"
            2 -> "Medicine ready"
            else -> "Collected"
        }
        binding.tvPharmacyStatus.setBackgroundResource(if (ready) R.drawable.bg_pill_amber else R.drawable.bg_pill_teal)
        binding.tvPharmacyStatus.setTextColor(Color.parseColor(if (ready) "#8A4B0A" else "#0A5560"))
        binding.tvPharmacyHint.setBackgroundResource(if (ready) R.drawable.bg_note_amber else R.drawable.bg_info_box)
        binding.tvPharmacyHint.setTextColor(Color.parseColor(if (ready) "#6B3A06" else "#0A5560"))

        binding.btnDone.isVisible = appt.pharmacyStatus == null || appt.pharmacyStatus == "ready"
    }

    private fun setStatus(text: String, background: Int, color: String) {
        binding.tvStatus.text = text
        binding.tvStatus.setBackgroundResource(background)
        binding.tvStatus.setTextColor(Color.parseColor(color))
    }

    private fun toast(msg: String) =
        Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
}
