package com.example.cliniq

import android.content.Intent
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.example.cliniq.databinding.ActivityHomeBinding
import kotlin.math.abs

/** One bottom navigation item and the page it shows. */
class HomeTab(val itemId: Int, val create: () -> Fragment)

/** Home for doctors and admins: same header, pager and bottom navigation as the patient home. */
abstract class RoleHomeActivity : BaseActivity() {

    protected abstract val menuRes: Int

    /** Same order as the items in [menuRes]. */
    protected abstract val tabs: List<HomeTab>

    private var binding: ActivityHomeBinding? = null

    /** Opens one of this home's tabs. */
    fun showTab(itemId: Int) {
        binding?.bottomNav?.selectedItemId = itemId
    }

    /** Another screen asked to come back to a certain tab. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val tab = intent.getIntExtra(EXTRA_TAB, 0)
        if (tab != 0) binding?.bottomNav?.selectedItemId = tab
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isFinishing) return

        val binding = ActivityHomeBinding.inflate(layoutInflater)
        this.binding = binding
        setContentView(binding.root)
        supportActionBar?.hide()

        binding.bottomNav.menu.clear()
        binding.bottomNav.inflateMenu(menuRes)

        val pages = tabs
        binding.pager.adapter = object : FragmentStateAdapter(this) {
            override fun getItemCount() = pages.size
            override fun createFragment(position: Int) = pages[position].create()
        }

        binding.bottomNav.setOnItemSelectedListener { item ->
            val page = pages.indexOfFirst { it.itemId == item.itemId }
            if (page != -1 && page != binding.pager.currentItem) {
                binding.pager.setCurrentItem(page, abs(page - binding.pager.currentItem) == 1)
            }
            true
        }

        // Back button: return to the first tab from another tab
        val backToFirst = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                binding.pager.currentItem = 0
            }
        }
        onBackPressedDispatcher.addCallback(this, backToFirst)

        binding.pager.registerOnPageChangeCallback(
            object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    binding.bottomNav.selectedItemId = pages[position].itemId
                    backToFirst.isEnabled = position != 0
                }
            }
        )
    }

    companion object {
        const val EXTRA_TAB = "tab"
    }
}
