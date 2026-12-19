package com.example.cliniq

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.cliniq.databinding.FragmentAdminQueueBinding
import com.example.cliniq.databinding.ItemAdminVisitBinding
import com.example.cliniq.databinding.ItemSectionHeaderBinding
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** A filter chip: its label, and the status of the visits it shows. */
class QueueFilter(val label: String, val status: String, val emptyText: String)

/** Today's visits with filter chips. Reception and Pharmacy differ only in what they show. */
abstract class AdminQueueFragment : Fragment() {

    protected abstract val title: String

    /** Up to three, shown as chips in this order. */
    protected abstract val filters: List<QueueFilter>

    /** Adds an "All" chip first, selected by default, that shows every filter in sections. */
    protected open val hasAllChip = false

    /** Two stat cards above the chips: In pharmacy and Completed today. */
    protected open val showSummary = false

    protected abstract val emptyIcon: Int
    protected abstract val emptyDescription: String

    /** Fills one card and sets what tapping it does. */
    protected abstract fun bind(card: ItemAdminVisitBinding, entry: QueueEntry)

    private var _binding: FragmentAdminQueueBinding? = null
    private val binding get() = _binding!!

    private val viewModel: TodayQueueViewModel by activityViewModels()

    private val adapter = EntryAdapter()

    /** The status being shown, or null for "All". */
    private var selected: String? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentAdminQueueBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        selected = if (savedInstanceState?.containsKey(KEY_FILTER) == true) {
            savedInstanceState.getString(KEY_FILTER)?.takeIf { it.isNotEmpty() }
        } else if (hasAllChip) null else filters.first().status

        binding.rvVisits.layoutManager = LinearLayoutManager(requireContext())
        binding.rvVisits.adapter = adapter

        binding.chipAll.isVisible = hasAllChip
        binding.chipAll.setOnClickListener {
            selected = null
            render(viewModel.state.value)
        }
        filterChips().forEachIndexed { index, chip ->
            chip.isVisible = index < filters.size
            chip.setOnClickListener {
                selected = filters[index].status
                render(viewModel.state.value)
            }
        }
        checkSelectedChip()

        binding.layoutSummary.isVisible = showSummary

        binding.swipeRefresh.setColorSchemeResources(R.color.teal)
        binding.swipeRefresh.setOnRefreshListener {
            viewLifecycleOwner.lifecycleScope.launch {
                viewModel.refresh()
                _binding?.swipeRefresh?.isRefreshing = false
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }

        // Every 10 seconds, only while this tab is the one on screen
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                takePendingStatus()
                while (true) {
                    viewModel.refresh()
                    delay(10_000)
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_FILTER, selected.orEmpty())
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun filterChips() = listOf(binding.chipFirst, binding.chipSecond, binding.chipThird)

    private fun checkSelectedChip() {
        val index = filters.indexOfFirst { it.status == selected }
        binding.chipAll.isChecked = selected == null && hasAllChip
        filterChips().forEachIndexed { i, chip -> chip.isChecked = i == index }
    }

    /** The Scan tab's stat cards open this tab with a filter already chosen. */
    private fun takePendingStatus() {
        val status = viewModel.pendingStatus ?: return
        if (filters.none { it.status == status }) return
        viewModel.pendingStatus = null
        selected = status
        checkSelectedChip()
        render(viewModel.state.value)
    }

    private fun render(state: TodayQueueState) {
        val entries = state.entries

        bindPageHeader(binding.header, title, entries)

        if (showSummary) {
            bindStatCard(binding.statFirst, R.drawable.ic_medication, "In pharmacy", entries?.countOf("in_pharmacy"))
            bindStatCard(binding.statSecond, R.drawable.ic_check_circle, "Completed today", entries?.countOf("done"))
        }

        val total = entries?.count { e -> filters.any { it.status == e.status } }
        binding.chipAll.text = if (total == null) "All" else "All ($total)"
        filterChips().zip(filters).forEach { (chip, filter) ->
            val count = entries?.count { it.status == filter.status }
            chip.text = if (count == null) filter.label else "${filter.label} ($count)"
        }

        val rows = buildList {
            val shownFilters = filters.filter { selected == null || it.status == selected }
            shownFilters.forEach { filter ->
                val list = entries.orEmpty().filter { it.status == filter.status }
                if (list.isEmpty()) return@forEach
                if (selected == null) add(Row.Header(filter.label))
                list.forEach { add(Row.Visit(it)) }
            }
        }
        adapter.submit(rows)

        // A failed refresh keeps the old list, with the reason above it
        binding.tvError.isVisible = state.error != null && entries != null
        binding.tvError.text = "Not up to date: ${state.error}"

        val empty = entries != null && rows.isEmpty()
        binding.emptyState.root.isVisible = empty
        if (empty) {
            EmptyState.bind(
                binding.emptyState,
                emptyIcon,
                filters.firstOrNull { it.status == selected }?.emptyText ?: "No patients today",
                emptyDescription,
                "Scan QR",
            ) { (activity as? RoleHomeActivity)?.showTab(R.id.nav_scan) }
        }

        binding.tvEmpty.isVisible = entries == null
        binding.tvEmpty.text =
            if (state.error != null) "${state.error}\nPull down to try again." else "Loading..."
    }

    /** "2026-12-15T03:20:00+00:00" becomes the local time, "10:20". */
    protected fun timeOf(timestamp: String?): String? = timestamp?.let {
        runCatching {
            OffsetDateTime.parse(it).atZoneSameInstant(ZoneId.systemDefault()).format(timeFormat)
        }.getOrNull()
    }

    private sealed interface Row {
        data class Header(val title: String) : Row
        data class Visit(val entry: QueueEntry) : Row
    }

    private inner class EntryAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        private var items: List<Row> = emptyList()

        fun submit(list: List<Row>) {
            if (list == items) return
            items = list
            notifyDataSetChanged()
        }

        override fun getItemViewType(position: Int) = if (items[position] is Row.Header) 0 else 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return if (viewType == 0) HeaderHolder(ItemSectionHeaderBinding.inflate(inflater, parent, false))
            else VisitHolder(ItemAdminVisitBinding.inflate(inflater, parent, false))
        }

        override fun getItemCount() = items.size

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val row = items[position]) {
                is Row.Header -> (holder as HeaderHolder).binding.root.text = row.title
                is Row.Visit -> bind((holder as VisitHolder).card, row.entry)
            }
        }

        inner class HeaderHolder(val binding: ItemSectionHeaderBinding) : RecyclerView.ViewHolder(binding.root)
        inner class VisitHolder(val card: ItemAdminVisitBinding) : RecyclerView.ViewHolder(card.root)
    }

    private companion object {
        const val KEY_FILTER = "filter"
        val timeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    }
}

class ReceptionFragment : AdminQueueFragment() {

    override val title = "Reception"

    override val hasAllChip = true
    override val emptyIcon = R.drawable.ic_schedule
    override val emptyDescription = "Patients show up here once they book. Scan their QR code when they arrive."

    override val filters = listOf(
        QueueFilter("Not checked in", "waiting", "Everyone has checked in"),
        QueueFilter("Waiting for doctor", "checked_in", "No one is waiting for the doctor"),
        QueueFilter("With doctor", "called", "No one is with the doctor"),
    )

    override fun bind(card: ItemAdminVisitBinding, entry: QueueEntry) {
        card.tvQueueNo.text = entry.queueNo ?: "–"
        card.tvPatient.text = entry.patientName ?: "Unknown patient"
        card.tvDoctor.text = listOfNotNull(
            entry.doctorName,
            entry.room,
            entry.session?.replaceFirstChar { it.uppercase() },
        ).joinToString(" · ")
        card.tvPrescription.isVisible = false
        card.tvAllergies.isVisible = false
        card.tvTime.isVisible = false

        val open = if (entry.status == "waiting" && entry.appointmentId != null) {
            View.OnClickListener { CheckInActivity.open(it.context, CheckInPatient.from(entry)) }
        } else null
        card.root.setOnClickListener(open)
        card.root.isClickable = open != null
    }
}

class PharmacyFragment : AdminQueueFragment() {

    override val title = "Pharmacy"

    override val showSummary = true
    override val emptyIcon = R.drawable.ic_medication
    override val emptyDescription = "Patients appear here after the doctor finishes their consultation."

    override val filters = listOf(
        QueueFilter("In pharmacy", "in_pharmacy", "No one is waiting at the pharmacy"),
        QueueFilter("Completed", "done", "No completed visits yet today"),
    )

    override fun bind(card: ItemAdminVisitBinding, entry: QueueEntry) {
        val done = entry.status == "done"

        card.tvQueueNo.text = entry.pharmacyQueueNo ?: "–"
        card.tvQueueNo.textSize = 32f
        card.tvPatient.text = entry.patientName ?: "Unknown patient"
        card.tvDoctor.text = entry.doctorName.orEmpty()
        card.tvPrescription.isVisible = true
        card.tvPrescription.text =
            entry.prescription?.takeIf { it.isNotBlank() } ?: "No medicine prescribed"
        card.tvAllergies.isVisible = allergyList(entry.allergies).isNotEmpty()
        card.tvAllergies.text = "Has allergies"
        card.tvTime.isVisible = done
        card.tvTime.text = timeOf(entry.completedAt)?.let { "Completed at $it" } ?: "Completed"

        val open = if (entry.status == "in_pharmacy" && entry.appointmentId != null) {
            View.OnClickListener { PharmacyDetailActivity.open(it.context, PharmacyVisit.from(entry)) }
        } else null
        card.root.setOnClickListener(open)
        card.root.isClickable = open != null
    }
}
