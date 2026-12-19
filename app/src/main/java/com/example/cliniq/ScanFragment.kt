package com.example.cliniq

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.cliniq.databinding.FragmentScanBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.example.cliniq.databinding.ItemRecentScanBinding
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** Admin: scan a patient's QR code and open whatever the visit needs next. */
class ScanFragment : Fragment() {

    private var _binding: FragmentScanBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ScanViewModel by viewModels()
    private val queue: TodayQueueViewModel by activityViewModels()

    private val scanner = registerForActivityResult(ScanContract()) { result ->
        // contents is null when the admin backed out of the camera
        result.contents?.let(viewModel::submit)
    }

    private val cameraPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) openScanner() else onCameraDenied()
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentScanBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnScan.setOnClickListener { startScan() }
        binding.btnManual.setOnClickListener { askForCode() }

        binding.statWaiting.root.setOnClickListener { openTab(R.id.nav_reception, "waiting") }
        binding.statCheckedIn.root.setOnClickListener { openTab(R.id.nav_reception, "checked_in") }
        binding.statPharmacy.root.setOnClickListener { openTab(R.id.nav_pharmacy, "in_pharmacy") }
        binding.statDone.root.setOnClickListener { openTab(R.id.nav_pharmacy, "done") }

        renderCounts(queue.state.value)
        renderRecent(viewModel.recent.value)

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                launch { viewModel.state.collect(::render) }
                launch { queue.state.collect(::renderCounts) }
                launch { viewModel.recent.collect(::renderRecent) }
                // Load when the tab opens, then every 10 seconds while it stays on screen
                launch {
                    while (true) {
                        queue.refresh()
                        delay(10_000)
                    }
                }
            }
        }
    }

    private fun openTab(tab: Int, status: String) {
        queue.pendingStatus = status
        (activity as? RoleHomeActivity)?.showTab(tab)
    }

    private fun renderCounts(state: TodayQueueState) {
        val entries = state.entries
        bindPageHeader(binding.header, "Scan", entries)
        bindStatCard(binding.statWaiting, R.drawable.ic_schedule, "Not checked in", entries?.countOf("waiting"))
        bindStatCard(binding.statCheckedIn, R.drawable.ic_hourglass_empty, "Waiting for doctor", entries?.countOf("checked_in"))
        bindStatCard(binding.statPharmacy, R.drawable.ic_medication, "In pharmacy", entries?.countOf("in_pharmacy"))
        bindStatCard(binding.statDone, R.drawable.ic_check_circle, "Completed", entries?.countOf("done"))
    }

    private fun renderRecent(scans: List<RecentScan>) {
        binding.layoutRecent.isVisible = scans.isNotEmpty()
        val list = binding.listRecent
        list.removeAllViews()
        val timeFormat = DateFormat.getTimeInstance(DateFormat.SHORT)
        scans.forEach { scan ->
            val row = ItemRecentScanBinding.inflate(layoutInflater, list, true)
            row.ivIcon.setImageResource(
                if (scan.action == RecentScans.CHECKED_IN) R.drawable.ic_medical_services
                else R.drawable.ic_check_circle
            )
            row.tvPatient.text = listOfNotNull(scan.queueNo, scan.patientName?.takeIf { it.isNotBlank() })
                .joinToString(" · ").ifEmpty { "Unknown patient" }
            row.tvAction.text = scan.action
            row.tvTime.text = timeFormat.format(Date(scan.timeMillis))
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun startScan() {
        val granted = ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

        if (granted) openScanner() else cameraPermission.launch(Manifest.permission.CAMERA)
    }

    private fun openScanner() {
        scanner.launch(
            ScanOptions()
                .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                .setPrompt("Scan patient QR code")
                .setBeepEnabled(true)
                .setOrientationLocked(false)
        )
    }

    private fun onCameraDenied() {
        viewModel.warn("Camera permission is needed to scan. You can enter the code manually.")

        // Android no longer shows the permission question, so the only way left is Settings
        if (!shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Camera access is off")
                .setMessage("Allow camera access in Settings to scan QR codes.")
                .setNegativeButton("Not now", null)
                .setPositiveButton("Open settings") { _, _ ->
                    startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", requireContext().packageName, null),
                        )
                    )
                }
                .show()
        }
    }

    private fun askForCode() {
        val input = EditText(requireContext()).apply {
            hint = "Code from the patient's ticket"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        val margin = (20 * resources.displayMetrics.density).toInt()
        val frame = FrameLayout(requireContext()).apply {
            setPadding(margin, 0, margin, 0)
            addView(input)
        }

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Enter code manually")
            .setView(frame)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Continue") { _, _ -> viewModel.submit(input.text.toString()) }
            .show()
    }

    private fun render(state: ScanState) {
        if (state is ScanState.Open) {
            viewModel.reset()
            open(state.result)
            return
        }

        val warning = state as? ScanState.Warning
        val info = state as? ScanState.Info

        binding.progress.isVisible = state is ScanState.Loading
        binding.layoutHero.isVisible = state is ScanState.Idle
        binding.cardResult.isVisible = warning != null || info != null
        binding.layoutDetails.isVisible = info != null
        binding.tvResultQueue.isVisible = info != null
        binding.btnScan.isEnabled = state !is ScanState.Loading
        binding.btnManual.isEnabled = state !is ScanState.Loading
        binding.btnScan.text = if (warning != null || info != null) "Scan again" else "Scan QR"

        if (warning != null) {
            binding.ivResult.setImageResource(R.drawable.ic_warning)
            binding.tvResultTitle.text = warning.message
        }
        if (info != null) {
            val result = info.result
            binding.ivResult.setImageResource(R.drawable.ic_check_circle)
            binding.tvResultTitle.text = info.message
            binding.tvResultQueue.text = result.queueNo.orEmpty()
            binding.tvResultPatient.text = result.patientName ?: "–"
            binding.tvResultDoctor.text = result.doctorName ?: "–"
            binding.tvResultRoom.text = result.room ?: "–"
        }
    }

    private fun open(result: AdminScanResult) {
        if (result.stage == "pharmacy") {
            PharmacyDetailActivity.open(requireContext(), PharmacyVisit.from(result))
        } else {
            CheckInActivity.open(requireContext(), CheckInPatient.from(result))
        }
    }
}
