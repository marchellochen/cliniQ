package com.example.cliniq

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.cliniq.databinding.FragmentHistoryBinding
import com.example.cliniq.databinding.ItemHistoryBinding
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class HistoryFragment : Fragment() {

    private var _binding: FragmentHistoryBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentHistoryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.rvHistory.layoutManager = LinearLayoutManager(requireContext())
        binding.swipeRefresh.setColorSchemeResources(R.color.teal)
        binding.swipeRefresh.setOnChildScrollUpCallback { _, _ -> binding.rvHistory.canScrollVertically(-1) }
        binding.swipeRefresh.setOnRefreshListener { load() }
    }

    override fun onResume() {
        super.onResume()
        binding.swipeRefresh.isRefreshing = true
        load()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun load() = launchSafely(onDone = { _binding?.swipeRefresh?.isRefreshing = false }) {
        ClinicRepo.loadDoctors()
        val items = ClinicRepo.loadHistory()

        val prescriptions = try {
            ClinicRepo.loadPrescriptions(items.map { it.id })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyMap()
        }

        binding.rvHistory.adapter = HistoryAdapter(items, prescriptions)
        binding.tvEmpty.isVisible = items.isEmpty()
    }
}

class HistoryAdapter(
    private val items: List<Appointment>,
    private val prescriptions: Map<Long, Prescription>,
) : RecyclerView.Adapter<HistoryAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemHistoryBinding) : RecyclerView.ViewHolder(binding.root)

    private val dateTime = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH)
    private val dateOnly = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ViewHolder(ItemHistoryBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val appt = items[position]
        val b = holder.binding
        val doctor = ClinicRepo.doctorFor(appt.doctorId)

        b.tvDate.text = dateText(appt)
        b.tvDoctor.text = doctor?.name ?: "Doctor #${appt.doctorId}"
        b.tvMeta.text = listOfNotNull(
            doctor?.specialty,
            "Queue ${appt.queueNo}",
            appt.pharmacyQueueNo?.let { "Pharmacy $it" }
        ).joinToString(" · ")
        b.tvSymptoms.text = appt.symptoms
        b.tvSymptoms.isVisible = appt.symptoms.isNotBlank() && appt.symptoms != "-"

        val (label, background, color) = when (appt.status) {
            "booked" -> Triple("Booked", R.drawable.bg_pill_blue, "#1F5F99")
            "waiting" -> Triple("Waiting", R.drawable.bg_pill_teal, "#0A5560")
            "called" -> Triple("Your turn", R.drawable.bg_pill_amber, "#8A4B0A")
            "awaiting_medicine" -> Triple("Medicine", R.drawable.bg_pill_amber, "#8A4B0A")
            "completed", "done" -> Triple("Completed", R.drawable.bg_pill_green, "#1E6B3A")
            else -> Triple("Cancelled", R.drawable.bg_pill_gray, "#5B6B6D")
        }
        b.tvStatus.text = label
        b.tvStatus.setBackgroundResource(background)
        b.tvStatus.setTextColor(Color.parseColor(color))

        val prescription = prescriptions[appt.id]
        b.layoutPrescription.isVisible = prescription != null
        if (prescription != null) {
            b.root.setOnClickListener {
                PrescriptionDetailActivity.open(
                    it.context,
                    prescription,
                    doctorLine = doctor?.name.orEmpty(),
                    dateLine = listOfNotNull(doctor?.specialty, b.tvDate.text.toString()).joinToString(" · "),
                )
            }
        } else {
            b.root.setOnClickListener(null)
            b.root.isClickable = false
        }
    }

    private fun dateText(appt: Appointment): String {
        if (appt.status == "booked" && appt.appointmentDate != null) {
            return runCatching { LocalDate.parse(appt.appointmentDate.take(10)).format(dateOnly) }
                .getOrDefault(appt.appointmentDate)
        }
        return runCatching {
            OffsetDateTime.parse(appt.createdAt).atZoneSameInstant(ZoneId.systemDefault()).format(dateTime)
        }.getOrDefault(appt.createdAt.orEmpty())
    }
}
