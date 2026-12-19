package com.example.cliniq

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.cliniq.databinding.ActivityLoginBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.launch

class LoginActivity : AppCompatActivity() {
    private lateinit var binding: ActivityLoginBinding
    private val sessionViewModel: SessionViewModel by viewModels()
    private var roleErrorDialog: androidx.appcompat.app.AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)
        supportActionBar?.hide()
        applyInsets()

        if (BuildConfig.SUPABASE_URL.isBlank() || BuildConfig.SUPABASE_ANON_KEY.isBlank()) {
            Toast.makeText(this, "Add SUPABASE_URL and SUPABASE_ANON_KEY to local.properties, then rebuild", Toast.LENGTH_LONG).show()
            return
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                sessionViewModel.state.collect(::render)
            }
        }

        // Already logged in from a previous run? Skip straight to that role's home.
        binding.root.visibility = View.INVISIBLE
        launchSafely {
            supabase.auth.awaitInitialization()
            if (ClinicRepo.hasSession()) sessionViewModel.resolveRole()
            else binding.root.visibility = View.VISIBLE
        }

        binding.btnLogin.setOnClickListener {
            val email = binding.etEmail.text.toString().trim()
            val pass = binding.etPassword.text.toString()
            if (email.isEmpty() || pass.isEmpty()) {
                Toast.makeText(this, "Enter email and password", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            binding.btnLogin.isEnabled = false
            launchSafely(
                onDone = {
                    binding.btnLogin.isEnabled = sessionViewModel.state.value !is SessionState.Loading
                },
                onError = { e ->
                    if (e.message?.contains("invalid_credentials", ignoreCase = true) == true) {
                        binding.emailLayout.error = "Invalid email or password"
                        binding.passwordLayout.error = "Invalid email or password"
                    } else if (e.message?.contains("not_confirmed", ignoreCase = true) == true ||
                        e.message?.contains("not confirmed", ignoreCase = true) == true
                    ) {
                        Toast.makeText(
                            this,
                            "Please confirm your email first. Check your inbox.",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        Toast.makeText(
                            this,
                            e.message ?: "Login failed",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            ) {
                ClinicRepo.signIn(email, pass)
                sessionViewModel.resolveRole()
            }
        }
        binding.tvForgotPassword.setOnClickListener {
            val email = binding.etEmail.text.toString().trim()
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                binding.emailLayout.error = "Enter your email above first"
                return@setOnClickListener
            }
            binding.emailLayout.error = null
            binding.tvForgotPassword.isEnabled = false
            launchSafely(onDone = { binding.tvForgotPassword.isEnabled = true }) {
                ClinicRepo.sendPasswordReset(email)
                Toast.makeText(
                    this,
                    "If this email is registered, a reset link has been sent.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        binding.tvGoSignup.setOnClickListener { startActivity(Intent(this, SignupActivity::class.java)) }
    }

    private fun applyInsets() {
        val headerTop = binding.loginHeaderContent.paddingTop
        val sheetBottom = binding.loginSheet.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            binding.loginHeaderContent.updatePadding(top = headerTop + bars.top)
            binding.loginSheet.updatePadding(bottom = sheetBottom + bars.bottom)
            insets
        }
    }

    private fun render(state: SessionState) {
        binding.btnLogin.isEnabled = state !is SessionState.Loading

        when (state) {
            is SessionState.Ready -> openHome(state.role)
            is SessionState.Failed -> {
                binding.root.visibility = View.VISIBLE
                showRoleError(state.message)
            }
            else -> Unit
        }
    }

    private fun showRoleError(message: String) {
        if (roleErrorDialog?.isShowing == true) return

        roleErrorDialog = MaterialAlertDialogBuilder(this)
            .setTitle("Couldn't load your account")
            .setMessage(message)
            .setCancelable(false)
            .setPositiveButton("Try again") { _, _ -> sessionViewModel.resolveRole() }
            .setNegativeButton("Log out") { _, _ ->
                sessionViewModel.reset()
                launchSafely { ClinicRepo.logout() }
            }
            .show()
    }

    /** Clears the back stack, so Back never returns to Login. */
    private fun openHome(role: UserRole) {
        val home = when (role) {
            UserRole.PATIENT -> HomeActivity::class.java
            UserRole.DOCTOR -> DoctorHomeActivity::class.java
            UserRole.ADMIN -> AdminHomeActivity::class.java
        }
        startActivity(
            Intent(this, home)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        finish()
    }
}
