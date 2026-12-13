package com.example.cliniq

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.cliniq.databinding.ActivityPharmacyBinding
import com.example.cliniq.databinding.ItemPharmacyTicketBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class PharmacyActivity : BaseActivity() {

    private lateinit var binding: ActivityPharmacyBinding
    private val adapter = PharmacyAdapter(::onAction)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (ClinicRepo.profile.isStaff != true) {
            Toast.makeText(this, "Only staff can open the pharmacy queue", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        binding = ActivityPharmacyBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setupHeader(binding.header, "Pharmacy")

        binding.rvQueue.layoutManager = LinearLayoutManager(this)
        binding.rvQueue.adapter = adapter

        binding.swipeRefresh.setColorSchemeResources(R.color.teal)
        binding.swipeRefresh.setOnRefreshListener {
            lifecycleScope.launch { load(showErrors = true) }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                var first = true
                while (true) {
                    load(showErrors = first)
                    first = false
                    delay(10_000)
                }
            }
        }
    }

    private suspend fun load(showErrors: Boolean) {
        try {
            val tickets = ClinicRepo.loadPharmacyQueue()
            adapter.submit(tickets)
            setHeader(binding.header, "Pharmacy", if (tickets.isEmpty()) null else "${tickets.size} waiting for medicine")
            binding.tvEmpty.text = "No patients waiting for medicine"
            binding.tvEmpty.isVisible = tickets.isEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (showErrors) {
                binding.tvEmpty.text = "${e.message ?: "Something went wrong"}\nPull down to try again."
                binding.tvEmpty.isVisible = adapter.itemCount == 0
                Toast.makeText(this, e.message ?: "Something went wrong", Toast.LENGTH_LONG).show()
            }
        } finally {
            binding.swipeRefresh.isRefreshing = false
        }
    }

    private fun onAction(ticket: PharmacyTicket) {
        val next = nextPharmacyStatus(ticket.pharmacyStatus)

        if (next == "collected") {
            MaterialAlertDialogBuilder(this)
                .setTitle("Hand over medicine?")
                .setMessage("${ticket.pharmacyQueueNo.orEmpty()} · ${ticket.patientName.orEmpty()}")
                .setNegativeButton("Not yet", null)
                .setPositiveButton("Handed over") { _, _ -> update(ticket, next) }
                .show()
        } else {
            update(ticket, next)
        }
    }

    private fun update(ticket: PharmacyTicket, status: String) {
        adapter.setBusy(ticket.appointmentId, true)
        launchSafely(onDone = { adapter.setBusy(ticket.appointmentId, false) }) {
            ClinicRepo.setPharmacyStatus(ticket.appointmentId, status)
            load(showErrors = true)
        }
    }
}

fun nextPharmacyStatus(current: String?): String = when (current) {
    "preparing" -> "ready"
    "ready" -> "collected"
    else -> "preparing"
}

class PharmacyAdapter(
    private val onAction: (PharmacyTicket) -> Unit,
) : RecyclerView.Adapter<PharmacyAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemPharmacyTicketBinding) : RecyclerView.ViewHolder(binding.root)

    private var items: List<PharmacyTicket> = emptyList()
    private val busy = mutableSetOf<Long>()

    fun submit(list: List<PharmacyTicket>) {
        items = list
        notifyDataSetChanged()
    }

    fun setBusy(appointmentId: Long, isBusy: Boolean) {
        if (isBusy) busy.add(appointmentId) else busy.remove(appointmentId)
        val index = items.indexOfFirst { it.appointmentId == appointmentId }
        if (index != -1) notifyItemChanged(index)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ViewHolder(ItemPharmacyTicketBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val t = items[position]
        val b = holder.binding

        b.tvQueueNo.text = t.pharmacyQueueNo ?: "–"
        b.tvPatient.text = t.patientName?.takeIf { it.isNotBlank() } ?: "Unknown patient"
        b.tvDoctor.text = t.doctorName.orEmpty()
        b.tvDoctor.isVisible = t.doctorName != null

        val (label, background, color) = when (t.pharmacyStatus) {
            "preparing" -> Triple("Preparing", R.drawable.bg_pill_amber, "#8A4B0A")
            "ready" -> Triple("Ready", R.drawable.bg_pill_green, "#1E6B3A")
            else -> Triple("New", R.drawable.bg_pill_blue, "#1F5F99")
        }
        b.tvStatus.text = label
        b.tvStatus.setBackgroundResource(background)
        b.tvStatus.setTextColor(Color.parseColor(color))

        val allergies = allergyList(t.allergies)
        val matches = allergyMatches(t.items, t.allergies)
        b.tvAllergies.isVisible = allergies.isNotEmpty()
        b.tvAllergies.text = "Allergic to ${allergies.joinToString(", ")}"
        b.tvAllergyMatch.isVisible = matches.isNotEmpty()
        b.tvAllergyMatch.text = matches.joinToString("\n") { (medicine, allergy) ->
            "$medicine matches the allergy \"$allergy\". Check with the doctor before handing it over."
        }

        b.layoutMedicines.showMedicines(t.items, matches.map { it.first }.toSet())
        b.layoutMedicines.isVisible = t.items.isNotEmpty()
        b.tvNoMedicine.isVisible = t.items.isEmpty()
        b.tvNotes.text = "Note: ${t.notes.orEmpty()}"
        b.tvNotes.isVisible = !t.notes.isNullOrBlank()

        b.btnAction.text = when (nextPharmacyStatus(t.pharmacyStatus)) {
            "preparing" -> "Start preparing"
            "ready" -> "Mark as ready"
            else -> "Handed over to patient"
        }
        b.btnAction.isEnabled = t.appointmentId !in busy
        b.btnAction.setOnClickListener { onAction(t) }
    }
}
