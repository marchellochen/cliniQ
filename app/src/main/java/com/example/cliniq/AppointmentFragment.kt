package com.example.cliniq

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.example.cliniq.databinding.FragmentAppointmentBinding

class AppointmentFragment : Fragment() {

    private var _binding: FragmentAppointmentBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAppointmentBinding.inflate(
            inflater,
            container,
            false
        )

        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Browse medical specialties
        binding.btnBrowseSpecialties.setOnClickListener {
            startActivity(
                Intent(requireContext(), SpecialtiesActivity::class.java)
                    .putExtra(DoctorsActivity.EXTRA_BOOKING_FLOW, DoctorsActivity.FLOW_APPOINTMENT)
            )
        }

        // Browse all available doctors
        binding.btnBrowseDoctors.setOnClickListener {
            startActivity(
                Intent(requireContext(), DoctorsActivity::class.java)
                    .putExtra(DoctorsActivity.EXTRA_BOOKING_FLOW, DoctorsActivity.FLOW_APPOINTMENT)
            )
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
