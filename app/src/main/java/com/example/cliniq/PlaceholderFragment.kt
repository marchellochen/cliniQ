package com.example.cliniq

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import com.example.cliniq.databinding.FragmentPlaceholderBinding

/** Stand-in for a tab that is not built yet. */
class PlaceholderFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val binding = FragmentPlaceholderBinding.inflate(inflater, container, false)
        binding.tvTitle.text = requireArguments().getString(ARG_TITLE)
        binding.tvMessage.text = requireArguments().getString(ARG_MESSAGE)
        return binding.root
    }

    companion object {
        private const val ARG_TITLE = "title"
        private const val ARG_MESSAGE = "message"

        fun create(title: String, message: String) = PlaceholderFragment().apply {
            arguments = bundleOf(ARG_TITLE to title, ARG_MESSAGE to message)
        }
    }
}
