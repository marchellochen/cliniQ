package com.example.cliniq

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.cliniq.databinding.FragmentAdminProfileBinding
import com.example.cliniq.databinding.ViewMenuRowBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Admin Profile tab: who is logged in, today's activity, About, Help and Log out. */
class AdminProfileFragment : Fragment() {

    private var _binding: FragmentAdminProfileBinding? = null
    private val binding get() = _binding!!

    private val queue: TodayQueueViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentAdminProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        menuRow(binding.rowAbout, R.drawable.ic_info, "About CliniQ", ::showAbout)
        menuRow(binding.rowHelp, R.drawable.ic_help_outline, "Help", ::showHelp)
        binding.btnLogout.setOnClickListener { confirmLogout() }

        renderUser()
        renderActivity(queue.state.value)

        launchSafely {
            ClinicRepo.loadProfile()
            _binding?.let { renderUser() }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                launch { queue.state.collect(::renderActivity) }
                launch {
                    while (true) {
                        queue.refresh()
                        delay(10_000)
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun menuRow(row: ViewMenuRowBinding, icon: Int, title: String, onClick: () -> Unit) {
        row.ivIcon.setImageResource(icon)
        row.tvTitle.text = title
        row.root.setOnClickListener { onClick() }
    }

    private fun renderUser() {
        val name = ClinicRepo.displayName
        binding.tvInitial.text = initialsOf(name)
        binding.tvName.text = name
        binding.tvEmail.text = ClinicRepo.email
    }

    private fun renderActivity(state: TodayQueueState) {
        val entries = state.entries
        bindPageHeader(binding.header, "Profile", entries)
        bindStatCard(
            binding.statCheckedIn, R.drawable.ic_medical_services, "Checked in today",
            entries?.count { it.checkedInAt != null },
        )
        bindStatCard(binding.statCompleted, R.drawable.ic_check_circle, "Completed today", entries?.countOf("done"))
    }

    private fun showAbout() {
        val version = runCatching {
            requireContext().packageManager.getPackageInfo(requireContext().packageName, 0).versionName
        }.getOrNull() ?: "–"
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("About CliniQ")
            .setMessage("CliniQ\nVersion $version")
            .setPositiveButton("OK", null)
            .show()
    }

    private fun showHelp() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Help")
            .setMessage(
                "Scan: scan a patient's QR code, or enter the code manually. " +
                    "A new arrival opens check-in, where you record vitals. " +
                    "After the doctor, the same code opens the pharmacy visit.\n\n" +
                    "Reception: see who has not arrived, who is waiting for the doctor " +
                    "and who is with the doctor. Tap a patient who has not arrived to check them in.\n\n" +
                    "Pharmacy: see who is waiting for medicine. Tap a patient to record " +
                    "whether the medicine was redeemed and the payment, then complete the visit."
            )
            .setPositiveButton("OK", null)
            .show()
    }

    private fun confirmLogout() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Log out?")
            .setMessage("You will need to log in again to use CliniQ.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Log out") { _, _ ->
                launchSafely {
                    ClinicRepo.logout()
                    startActivity(
                        Intent(requireContext(), LoginActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    )
                }
            }
            .show()
    }
}
