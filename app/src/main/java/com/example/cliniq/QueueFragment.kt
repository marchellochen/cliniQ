package com.example.cliniq

import android.graphics.Typeface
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
import com.example.cliniq.databinding.ItemQueueTicketBinding
import com.example.cliniq.databinding.ViewVisitStepsBinding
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

    // One card per appointment id. Cards are updated in place, so a refresh doesn't make the page jump.
    private val cards = mutableMapOf<Long, ItemQueueTicketBinding>()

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

        binding.swipeRefresh.setColorSchemeResources(R.color.teal)
        binding.swipeRefresh.setOnRefreshListener {
            viewLifecycleOwner.lifecycleScope.launch {
                viewModel.refresh()
                binding.swipeRefresh.isRefreshing = false
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }

        // Refresh every 5 seconds while this tab is on screen. RESUMED, not STARTED:
        // the home pager keeps the neighbouring tabs STARTED even when they are hidden.
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    viewModel.refresh()
                    delay(5_000)
                }
            }
        }

        binding.btnBookAppointment.setOnClickListener {
            (requireActivity() as HomeActivity).showTab(R.id.nav_appointments)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        cards.clear()
        _binding = null
    }

    private fun render(state: QueueState) {
        val tickets = (state as? QueueState.Success)?.tickets.orEmpty()

        if (state is QueueState.Error) {
            binding.tvEmpty.text = "Couldn't load your queue"
            binding.tvEmptySub.text = "${state.message}\nPull down to try again."
        } else {
            binding.tvEmpty.text = "No active queue"
            binding.tvEmptySub.text = "Book a doctor to get a queue number."
        }
        binding.layoutEmpty.isVisible =
            state is QueueState.Error || (state is QueueState.Success && tickets.isEmpty())
        binding.btnBookAppointment.isVisible = state is QueueState.Success

        showCards(tickets)
    }

    private fun showCards(tickets: List<QueueTicket>) {
        val container = binding.layoutTickets
        cards.keys.retainAll(tickets.map { it.appointment.id }.toSet())

        val views = tickets.map { ticket ->
            val card = cards.getOrPut(ticket.appointment.id) {
                ItemQueueTicketBinding.inflate(layoutInflater, container, false)
            }
            bind(card, ticket)
            card.root
        }

        // Only rebuild the list when tickets were added, removed or reordered
        if (views != (0 until container.childCount).map(container::getChildAt)) {
            container.removeAllViews()
            views.forEach(container::addView)
        }
    }

    private fun bind(card: ItemQueueTicketBinding, ticket: QueueTicket) {
        val appt = ticket.appointment
        val status = appt.visitStatus
        val doctor = ticket.doctor
        val room = doctor?.room?.takeIf { it.isNotBlank() }

        card.tvStatus.showStatus(appt)

        val date = appt.visitDate
        card.tvSchedule.text = listOfNotNull(
            if (date == LocalDate.now()) "Today" else date?.format(dateFormat),
            ticket.session?.replaceFirstChar { it.uppercase() },
        ).joinToString(" · ")

        card.tvQueueNo.text = appt.queueNo
        card.tvDoctorName.text = doctor?.name ?: "Doctor #${appt.doctorId}"
        card.tvRoom.text = room.orEmpty()
        card.tvRoom.isVisible = room != null

        card.steps.root.isVisible = status != null
        if (status != null) card.steps.showStep(status.step)

        card.tvMessage.text = when (status) {
            VisitStatus.WAITING -> "Please check in at reception"
            VisitStatus.CHECKED_IN -> "Checked in – waiting for the doctor"
            VisitStatus.CALLED -> "It's your turn! Please go to ${room ?: "the doctor's room"}"
            VisitStatus.IN_PHARMACY -> "Please go to the pharmacy"
            else -> "Status: ${appt.status}"
        }
        val called = status == VisitStatus.CALLED
        card.tvMessage.setBackgroundResource(if (called) R.drawable.bg_note_primary else R.drawable.bg_info_box)
        card.tvMessage.setTextColor(requireContext().getColor(if (called) R.color.white else R.color.teal_dark))

        card.layoutPharmacyNo.isVisible = status == VisitStatus.IN_PHARMACY
        card.tvPharmacyNo.text = appt.pharmacyQueueNo ?: "–"

        val serving = ticket.nowServing
        card.layoutNowServing.isVisible = serving != null
        card.tvServingNo.text = serving?.queueNo ?: "–"
        card.tvWaitingCount.text = serving?.waitingCount?.toString() ?: "–"

        bindQr(card, appt)
        bindVitals(card, appt)
        bindResult(card, ticket)

        card.btnCancel.isVisible = status == VisitStatus.WAITING
        card.btnCancel.setOnClickListener { confirmCancel(appt) }
    }

    private fun bindQr(card: ItemQueueTicketBinding, appt: Appointment) {
        val token = appt.qrToken?.takeIf {
            it.isNotBlank() &&
                appt.visitStatus != VisitStatus.DONE && appt.visitStatus != VisitStatus.CANCELLED
        }
        card.layoutQr.isVisible = token != null

        // The image is only redrawn when the token changes
        if (token != null && card.ivQr.tag != token) {
            card.ivQr.setImageBitmap(qrBitmap(token))
            card.ivQr.tag = token
        }
    }

    private fun bindVitals(card: ItemQueueTicketBinding, appt: Appointment) {
        card.cardVitals.isVisible = (appt.visitStatus?.step ?: 0) >= VisitStatus.CHECKED_IN.step

        val systolic = appt.bloodPressureSystolic
        val diastolic = appt.bloodPressureDiastolic
        card.tvBloodPressure.text =
            if (systolic != null && diastolic != null) "$systolic/$diastolic mmHg" else "–"
        card.tvTemperature.text = appt.bodyTemperature?.let { "${number(it)} °C" } ?: "–"

        card.rowHeartRate.isVisible = appt.heartRate != null
        card.tvHeartRate.text = "${appt.heartRate} bpm"
        card.rowWeight.isVisible = appt.weightKg != null
        card.tvWeight.text = appt.weightKg?.let { "${number(it)} kg" }.orEmpty()
    }

    private fun bindResult(card: ItemQueueTicketBinding, ticket: QueueTicket) {
        card.cardResult.isVisible = ticket.appointment.visitStatus == VisitStatus.IN_PHARMACY
        card.tvDiagnosis.text = ticket.result?.diagnosis?.takeIf { it.isNotBlank() } ?: "–"
        card.tvNotes.text = ticket.result?.notes?.takeIf { it.isNotBlank() } ?: "–"
        card.tvPrescription.text =
            ticket.appointment.prescription?.takeIf { it.isNotBlank() } ?: "No medicine prescribed"
    }

    /** 70.0 becomes "70", 36.5 stays "36.5". */
    private fun number(value: Double) = value.toString().removeSuffix(".0")

    private fun ViewVisitStepsBinding.showStep(current: Int) {
        val icons = listOf(ivStep1, ivStep2, ivStep3, ivStep4)
        val titles = listOf(tvStep1, tvStep2, tvStep3, tvStep4)

        icons.zip(titles).forEachIndexed { i, (icon, title) ->
            val done = i < current || current == VisitStatus.DONE.step

            icon.setImageResource(
                when {
                    done -> R.drawable.ic_check_circle
                    i == current -> R.drawable.bg_circle
                    else -> R.drawable.bg_circle_outline
                }
            )
            title.setTextColor(root.context.getColor(if (i <= current) R.color.ink else R.color.muted))
            title.setTypeface(null, if (i == current) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    private fun confirmCancel(appt: Appointment) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Cancel appointment?")
            .setMessage("Your booking (${appt.queueNo}) will be released.")
            .setNegativeButton("Keep it", null)
            .setPositiveButton("Cancel appointment") { _, _ ->
                launchSafely {
                    ClinicRepo.cancelAppointment(appt.id)
                    viewModel.refresh()
                    Toast.makeText(requireContext(), "Appointment cancelled", Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }
}
