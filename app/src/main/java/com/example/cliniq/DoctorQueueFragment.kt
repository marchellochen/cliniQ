package com.example.cliniq

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.cliniq.databinding.FragmentDoctorQueueBinding
import com.example.cliniq.databinding.ItemDoctorPatientBinding
import com.example.cliniq.databinding.ItemSectionHeaderBinding
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The doctor's patients for today, with the current patient and a Call Next Patient button. */
class DoctorQueueFragment : Fragment() {

    private var _binding: FragmentDoctorQueueBinding? = null
    private val binding get() = _binding!!

    private val viewModel: DoctorQueueViewModel by viewModels()
    private val adapter = QueueAdapter { PatientDetailActivity.open(requireContext(), it) }

    private var calling = false
    private var canCall = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentDoctorQueueBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.rvPatients.layoutManager = LinearLayoutManager(requireContext())
        binding.rvPatients.adapter = adapter

        binding.swipeRefresh.setColorSchemeResources(R.color.teal)
        binding.swipeRefresh.setOnRefreshListener {
            viewLifecycleOwner.lifecycleScope.launch {
                viewModel.refresh()
                _binding?.swipeRefresh?.isRefreshing = false
            }
        }

        binding.btnCallNext.setOnClickListener { callNext() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }

        // Every 10 seconds, only while this tab is the one on screen
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    viewModel.refresh()
                    delay(10_000)
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun callNext() {
        if (calling) return
        calling = true
        updateCallButton()

        launchSafely(onDone = {
            calling = false
            _binding?.let { updateCallButton() }
        }) {
            val result = DoctorRepository.callPatient(null)
            viewModel.refresh()
            val id = result.appointmentId
            if (result.success && id != null) {
                val entry = viewModel.state.value.entries?.firstOrNull { it.appointmentId == id }
                if (entry != null) PatientDetailActivity.open(requireContext(), entry)
            } else {
                android.widget.Toast.makeText(
                    requireContext(),
                    result.message ?: "Request failed",
                    android.widget.Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    private fun updateCallButton() {
        binding.btnCallNext.isEnabled = canCall && !calling
    }

    private fun render(state: DoctorQueueState) {
        val entries = state.entries

        val current = entries?.firstOrNull { it.status == DoctorStatus.CALLED }
        binding.tvCurrent.text =
            if (current != null) "${current.queueNo ?: "–"} · ${current.displayName}"
            else "No patient in consultation"

        val checkedIn = entries?.count { it.status == DoctorStatus.CHECKED_IN } ?: 0
        val notArrived = entries?.count { it.status == DoctorStatus.WAITING } ?: 0
        val finished = entries?.count { it.isFinished } ?: 0
        binding.tvCheckedIn.text = "Checked in\n$checkedIn"
        binding.tvNotArrived.text = "Not arrived\n$notArrived"
        binding.tvFinished.text = "Finished\n$finished"

        canCall = current == null && checkedIn > 0
        updateCallButton()

        adapter.submit(rowsFor(entries.orEmpty()))

        // A failed refresh keeps the old list, with the reason above it
        binding.tvError.isVisible = state.error != null && entries != null
        binding.tvError.text = "Not up to date: ${state.error}"

        val empty = entries != null && adapter.itemCount == 0
        binding.tvEmpty.isVisible = empty || entries == null
        binding.tvEmpty.text = when {
            entries != null -> "No patients today"
            state.error != null -> "${state.error}\nPull down to try again."
            else -> "Loading..."
        }
    }

    private fun rowsFor(entries: List<DoctorQueueEntry>): List<Row> {
        val sections = listOf(
            "In consultation" to entries.filter { it.status == DoctorStatus.CALLED },
            "Ready" to entries.filter { it.status == DoctorStatus.CHECKED_IN },
            "Not arrived yet" to entries.filter { it.status == DoctorStatus.WAITING },
            "Finished" to entries.filter { it.isFinished },
            // A status this app does not know is shown rather than hidden
            "Other" to entries.filter {
                it.status !in KNOWN && it.status != DoctorStatus.CANCELLED
            },
        )
        return sections.filter { it.second.isNotEmpty() }.flatMap { (title, list) ->
            listOf<Row>(Row.Header(title)) + list.map { Row.Patient(it) }
        }
    }

    sealed interface Row {
        data class Header(val title: String) : Row
        data class Patient(val entry: DoctorQueueEntry) : Row
    }

    private class QueueAdapter(
        private val onOpen: (DoctorQueueEntry) -> Unit,
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        private var rows: List<Row> = emptyList()

        fun submit(list: List<Row>) {
            if (list == rows) return
            rows = list
            notifyDataSetChanged()
        }

        override fun getItemCount() = rows.size

        override fun getItemViewType(position: Int) = if (rows[position] is Row.Header) 0 else 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return if (viewType == 0) HeaderHolder(ItemSectionHeaderBinding.inflate(inflater, parent, false))
            else PatientHolder(ItemDoctorPatientBinding.inflate(inflater, parent, false))
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val row = rows[position]) {
                is Row.Header -> (holder as HeaderHolder).binding.root.text = row.title
                is Row.Patient -> bindPatient((holder as PatientHolder).binding, row.entry)
            }
        }

        private fun bindPatient(b: ItemDoctorPatientBinding, e: DoctorQueueEntry) {
            b.tvQueueNo.text = e.queueNo ?: "–"
            b.tvPatient.text = e.displayName
            b.tvInfo.text = listOfNotNull(
                e.age?.let { "$it yrs" },
                e.gender?.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            b.tvInfo.isVisible = b.tvInfo.text.isNotEmpty()

            b.tvSymptoms.text = e.symptoms.orEmpty()
            b.tvSymptoms.isVisible = !e.symptoms.isNullOrBlank()

            // Vitals exist only once the patient has checked in
            val vitals = if (e.status != DoctorStatus.WAITING) e.vitalsLine() else null
            b.tvVitals.text = vitals.orEmpty()
            b.tvVitals.isVisible = vitals != null

            val allergies = allergyList(e.allergies)
            b.tvAllergies.isVisible = allergies.isNotEmpty()
            b.tvAllergies.text = "Allergy: ${allergies.joinToString(", ")}"

            b.root.alpha = if (e.status == DoctorStatus.WAITING) 0.55f else 1f
            b.root.setOnClickListener { onOpen(e) }
        }

        class HeaderHolder(val binding: ItemSectionHeaderBinding) : RecyclerView.ViewHolder(binding.root)
        class PatientHolder(val binding: ItemDoctorPatientBinding) : RecyclerView.ViewHolder(binding.root)
    }

    private companion object {
        val KNOWN = setOf(
            DoctorStatus.WAITING, DoctorStatus.CHECKED_IN, DoctorStatus.CALLED,
            DoctorStatus.IN_PHARMACY, DoctorStatus.DONE,
        )
    }
}
