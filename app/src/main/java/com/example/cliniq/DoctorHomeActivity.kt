package com.example.cliniq

class DoctorHomeActivity : RoleHomeActivity() {

    override val requiredRole = UserRole.DOCTOR

    override val menuRes = R.menu.doctor_nav_menu

    override val tabs
        get() = listOf(
            HomeTab(R.id.nav_today_queue) {
                DoctorQueueFragment()
            },
            HomeTab(R.id.nav_staff_profile) { StaffProfileFragment() },
        )
}
