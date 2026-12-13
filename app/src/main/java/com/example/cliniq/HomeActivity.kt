package com.example.cliniq

import android.content.Intent
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.viewpager2.widget.ViewPager2
import com.example.cliniq.databinding.ActivityHomeBinding
import kotlin.math.abs

/**
 * Main screen after login:
 * A swipeable pager with a fixed header and bottom navigation.
 */
class HomeActivity : BaseActivity() {

    private lateinit var binding: ActivityHomeBinding

    // Same order as the pages in MainPagerAdapter
    private val tabs = listOf(
        R.id.nav_home,
        R.id.nav_appointments,
        R.id.nav_queue,
        R.id.nav_history,
        R.id.nav_profile
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityHomeBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Hide the default ActionBar.
        // The header is already defined in activity_home.xml.
        supportActionBar?.hide()

        // Setup ViewPager
        binding.pager.adapter = MainPagerAdapter(this)
        binding.pager.offscreenPageLimit = tabs.size - 1

        // Tap bottom navigation -> change page
        binding.bottomNav.setOnItemSelectedListener { item ->

            val page = tabs.indexOf(item.itemId)

            if (page != -1 && page != binding.pager.currentItem) {
                val smooth =
                    abs(page - binding.pager.currentItem) == 1

                binding.pager.setCurrentItem(page, smooth)
            }

            true
        }

        // Back button: return to Home from another tab
        val backToHome = object : OnBackPressedCallback(false) {

            override fun handleOnBackPressed() {
                binding.pager.currentItem = 0
            }
        }

        onBackPressedDispatcher.addCallback(this, backToHome)

        // Swipe ViewPager -> update bottom navigation
        binding.pager.registerOnPageChangeCallback(
            object : ViewPager2.OnPageChangeCallback() {

                override fun onPageSelected(position: Int) {
                    binding.bottomNav.selectedItemId = tabs[position]
                    backToHome.isEnabled = position != 0
                }
            }
        )
    }

    /**
     * Allows a fragment to jump to another tab.
     */
    fun showTab(itemId: Int) {
        binding.bottomNav.selectedItemId = itemId
    }

    /**
     * Handle navigation requests from other screens.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)

        val tab = intent.getIntExtra(EXTRA_TAB, 0)

        showTab(
            if (tab != 0) tab else R.id.nav_home
        )
    }

    companion object {
        const val EXTRA_TAB = "tab"
    }
}
