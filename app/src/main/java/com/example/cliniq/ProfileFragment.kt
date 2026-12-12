package com.example.cliniq

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.example.cliniq.databinding.FragmentProfileBinding

class ProfileFragment : Fragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnEdit.setOnClickListener {
            startActivity(Intent(requireContext(), EditProfileActivity::class.java))
        }

        binding.btnLogout.setOnClickListener {
            launchSafely {
                ClinicRepo.logout()
                startActivity(
                    Intent(requireContext(), LoginActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        render()
        if (ClinicRepo.profile.id == null) {
            launchSafely {
                ClinicRepo.refreshHome()
                render()
            }
        }
    }

    private fun render() {
        val profile = ClinicRepo.profile
        val name = ClinicRepo.displayName
        binding.tvInitial.text = name.split(" ").filter { it.isNotBlank() }.take(2)
            .joinToString("") { it.first().uppercase() }.ifEmpty { "?" }
        binding.tvName.text = name
        binding.tvEmail.text = ClinicRepo.email

        binding.tvNik.text = valueOrDash(profile.nik)
        binding.tvDob.text = valueOrDash(formatDob(profile.dateOfBirth))
        binding.tvGender.text = valueOrDash(profile.gender)
        binding.tvPhone.text = valueOrDash(profile.phone)

        binding.tvBloodType.text = valueOrDash(profile.bloodType)
        binding.tvAllergies.text = valueOrNone(profile.allergies)
        binding.tvConditions.text = valueOrNone(profile.conditions)
        binding.tvMedications.text = valueOrNone(profile.medications)
    }

    private fun valueOrDash(value: String?) = value?.takeIf { it.isNotBlank() } ?: "–"

    private fun valueOrNone(value: String?) = value?.takeIf { it.isNotBlank() } ?: "None"

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
