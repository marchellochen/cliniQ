package com.example.cliniq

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
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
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

        val ids = items.map { it.id }
        val prescriptions = orEmptyMap { ClinicRepo.loadPrescriptions(ids) }
        val results = orEmptyMap { ClinicRepo.loadResults(ids) }

        binding.rvHistory.adapter = HistoryAdapter(items, prescriptions, results)
        binding.tvEmpty.isVisible = items.isEmpty()
    }

    /** The visit list is still shown if these extra details fail to load. */
    private suspend fun <T> orEmptyMap(block: suspend () -> Map<Long, T>): Map<Long, T> = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        emptyMap()
    }
}

class HistoryAdapter(
    private val items: List<Appointment>,
    private val prescriptions: Map<Long, Prescription>,
    private val results: Map<Long, AppointmentResult>,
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

        b.tvStatus.showStatus(appt)

        val prescription = prescriptions[appt.id]
        b.layoutPrescription.isVisible = prescription != null
        bindVisit(b, appt, prescription)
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

    /** Diagnosis, medicine and payment of a finished visit. */
    private fun bindVisit(b: ItemHistoryBinding, appt: Appointment, old: Prescription?) {
        b.layoutVisit.isVisible = appt.visitStatus == VisitStatus.DONE
        if (appt.visitStatus != VisitStatus.DONE) return

        // Visits from the earlier flow keep these in the prescriptions table instead
        val diagnosis = results[appt.id]?.diagnosis?.takeIf { it.isNotBlank() }
            ?: old?.diagnosis?.takeIf { it.isNotBlank() }
        b.tvDiagnosis.text = diagnosis ?: "–"
        b.tvPrescription.text = appt.prescription?.takeIf { it.isNotBlank() }
            ?: old?.items?.takeIf { it.isNotEmpty() }?.joinToString { it.medicineName }
            ?: "No medicine prescribed"

        b.tvRedeemed.isVisible = appt.medicineRedeemed != null
        b.tvRedeemed.text =
            if (appt.medicineRedeemed == true) "Medicine redeemed" else "Medicine not redeemed"

        b.rowPayment.isVisible = appt.paymentAmount != null
        b.tvPayment.text = appt.paymentAmount?.let(::formatRupiah).orEmpty()
    }

    private fun dateText(appt: Appointment): String {
        val started = appt.visitStatus != VisitStatus.WAITING && appt.visitStatus != VisitStatus.CANCELLED
        if ((appt.visitStatus == VisitStatus.WAITING || started) && appt.appointmentDate != null) {
            return runCatching { LocalDate.parse(appt.appointmentDate.take(10)).format(dateOnly) }
                .getOrDefault(appt.appointmentDate)
        }
        return runCatching {
            OffsetDateTime.parse(appt.createdAt).atZoneSameInstant(ZoneId.systemDefault()).format(dateTime)
        }.getOrDefault(appt.createdAt.orEmpty())
    }
}

/** 150000.0 becomes "Rp 150.000". */
fun formatRupiah(amount: Double): String {
    val symbols = DecimalFormatSymbols(Locale.ROOT).apply { groupingSeparator = '.' }
    return "Rp " + DecimalFormat("#,##0", symbols).format(amount)
}
