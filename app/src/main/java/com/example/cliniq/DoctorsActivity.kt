package com.example.cliniq

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import coil.transform.CircleCropTransformation
import com.example.cliniq.databinding.ActivityDoctorsBinding
import com.example.cliniq.databinding.ItemDoctorBinding

class DoctorsActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityDoctorsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val specialty = intent.getStringExtra("specialty").orEmpty()
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "All doctors"
        val bookingFlow = intent.getStringExtra(EXTRA_BOOKING_FLOW) ?: FLOW_QUEUE

        setupHeader(binding.header, title)
        binding.rvDoctors.layoutManager = LinearLayoutManager(this)

        launchSafely {
            ClinicRepo.loadDoctors()
            val doctors = if (specialty.isEmpty()) {
                ClinicRepo.doctors
            } else {
                ClinicRepo.doctors.filter { it.specialty == specialty }
            }

            setHeader(binding.header, title, if (doctors.size == 1) "1 doctor" else "${doctors.size} doctors")
            binding.tvEmpty.isVisible = doctors.isEmpty()
            binding.rvDoctors.adapter = DoctorAdapter(doctors) { doctor ->
                val intent = Intent(this, DoctorProfileActivity::class.java)
                intent.putExtra("doctorId", doctor.id)
                intent.putExtra(EXTRA_BOOKING_FLOW, bookingFlow)
                startActivity(intent)
            }
        }
    }

    companion object {
        const val EXTRA_BOOKING_FLOW = "booking_flow"
        const val EXTRA_TITLE = "title"

        const val FLOW_APPOINTMENT = "appointment"
        const val FLOW_QUEUE = "queue"
    }
}

fun doctorInitials(name: String): String {
    val words = name.removePrefix("Dr. ").removePrefix("dr. ").split(" ").filter { it.isNotBlank() }
    return words.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "D" }
}

class DoctorAdapter(
    private val items: List<Doctor>,
    private val onClick: (Doctor) -> Unit
) : RecyclerView.Adapter<DoctorAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemDoctorBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ViewHolder(ItemDoctorBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val doctor = items[position]
        val b = holder.binding

        b.tvInitial.text = doctorInitials(doctor.name)
        b.ivPhoto.load(doctor.photoUrl?.takeIf { it.isNotBlank() }) {
            transformations(CircleCropTransformation())
            listener(onSuccess = { _, _ -> b.tvInitial.text = "" })
        }
        b.tvName.text = doctor.name
        b.tvMeta.text = "${doctor.specialty} · ${doctor.room}"
        b.root.setOnClickListener { onClick(doctor) }
    }
}
