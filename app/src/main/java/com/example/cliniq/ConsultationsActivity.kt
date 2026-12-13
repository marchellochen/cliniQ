package com.example.cliniq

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
import com.example.cliniq.databinding.ActivityConsultationsBinding
import com.example.cliniq.databinding.ItemConsultationPatientBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class ConsultationsActivity : BaseActivity() {

    private lateinit var binding: ActivityConsultationsBinding
    private val adapter = ConsultationAdapter { patient ->
        ConsultationFormActivity.open(this, patient)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (ClinicRepo.profile.isStaff != true) {
            Toast.makeText(this, "Only staff can open consultations", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        binding = ActivityConsultationsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setupHeader(binding.header, "Consultations")

        binding.rvPatients.layoutManager = LinearLayoutManager(this)
        binding.rvPatients.adapter = adapter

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
            val patients = ClinicRepo.loadConsultationQueue()
            adapter.submit(patients)
            setHeader(binding.header, "Consultations", when (patients.size) {
                0 -> null
                1 -> "1 patient in the room"
                else -> "${patients.size} patients in the room"
            })
            binding.tvEmpty.text =
                "No patient in the consultation room.\nScan a patient's QR code to call them in."
            binding.tvEmpty.isVisible = patients.isEmpty()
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
}

class ConsultationAdapter(
    private val onOpen: (ConsultationPatient) -> Unit,
) : RecyclerView.Adapter<ConsultationAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemConsultationPatientBinding) : RecyclerView.ViewHolder(binding.root)

    private var items: List<ConsultationPatient> = emptyList()

    fun submit(list: List<ConsultationPatient>) {
        items = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ViewHolder(ItemConsultationPatientBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val p = items[position]
        val b = holder.binding

        b.tvQueueNo.text = p.queueNo ?: "–"
        b.tvRoom.text = p.room.orEmpty()
        b.tvRoom.isVisible = !p.room.isNullOrBlank()
        b.tvPatient.text = p.patientName?.takeIf { it.isNotBlank() } ?: "Unknown patient"
        b.tvDoctor.text = p.doctorName.orEmpty()
        b.tvDoctor.isVisible = !p.doctorName.isNullOrBlank()

        val allergies = allergyList(p.allergies)
        b.tvAllergies.isVisible = allergies.isNotEmpty()
        b.tvAllergies.text = "Allergic to ${allergies.joinToString(", ")}"

        b.tvSymptoms.text = p.symptoms.orEmpty()
        b.tvSymptoms.isVisible = !p.symptoms.isNullOrBlank()

        holder.itemView.setOnClickListener { onOpen(p) }
    }
}
