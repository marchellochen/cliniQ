package com.example.cliniq

import android.app.Activity
import android.content.Intent

class AdminHomeActivity : RoleHomeActivity() {

    override val requiredRole = UserRole.ADMIN

    override val menuRes = R.menu.admin_nav_menu

    override val tabs
        get() = listOf(
            HomeTab(R.id.nav_scan) { ScanFragment() },
            HomeTab(R.id.nav_reception) { ReceptionFragment() },
            HomeTab(R.id.nav_pharmacy) { PharmacyFragment() },
            HomeTab(R.id.nav_staff_profile) { AdminProfileFragment() },
        )

    companion object {
        /** Closes whatever is stacked on the admin home and shows the Scan tab. */
        fun showScanTab(from: Activity) {
            from.startActivity(
                Intent(from, AdminHomeActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(EXTRA_TAB, R.id.nav_scan)
            )
            from.finish()
        }
    }
}
