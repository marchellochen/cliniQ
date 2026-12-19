package com.example.cliniq

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.util.Patterns
import android.view.View
import android.widget.GridLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.example.cliniq.databinding.ActivitySignupBinding
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputLayout

class SignupActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySignupBinding

    private var step = 1
    private var dob: String? = null
    private var bloodType: String? = null
    private val bloodButtons = mutableListOf<MaterialButton>()

    private val bloodTypes = listOf("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-")

    private val stepBack = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = showStep(step - 1)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivitySignupBinding.inflate(layoutInflater)
        setContentView(binding.root)
        supportActionBar?.hide()

        step = savedInstanceState?.getInt(KEY_STEP) ?: 1
        dob = savedInstanceState?.getString(KEY_DOB)
        bloodType = savedInstanceState?.getString(KEY_BLOOD)

        onBackPressedDispatcher.addCallback(this, stepBack)

        buildBloodTypes()

        setupLiveValidation()

        binding.etDob.setOnClickListener {
            pickDob(dob) { picked ->
                dob = picked
                showDob()
                binding.tilDob.error = null
            }
        }
        showDob()

        binding.btnMale.setOnClickListener { selectGender(binding.btnMale) }
        binding.btnFemale.setOnClickListener { selectGender(binding.btnFemale) }

        binding.cbAgreement.setOnCheckedChangeListener { _, checked ->
            if (checked) binding.tvAgreementError.isVisible = false
        }

        binding.tvReadTerms.setOnClickListener { showTerms() }

        binding.btnHeaderBack.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        binding.btnBack.setOnClickListener { showStep(step - 1) }
        binding.btnNext.setOnClickListener { onNext() }
        binding.tvGoLogin.setOnClickListener { finish() }

        showStep(step)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_STEP, step)
        outState.putString(KEY_DOB, dob)
        outState.putString(KEY_BLOOD, bloodType)
    }

    private fun showStep(target: Int) {
        step = target.coerceIn(1, 3)

        binding.layoutStep1.isVisible = step == 1
        binding.layoutStep2.isVisible = step == 2
        binding.layoutStep3.isVisible = step == 3

        val (title, subtitle) = when (step) {
            1 -> "Your personal details" to "Use the details exactly as they appear on your ID card (KTP)."
            2 -> "Set up your login" to "You'll use your email and password to log in."
            else -> "Health information" to "Optional. Skip anything you're not sure about."
        }
        binding.tvStepCount.text = "Step $step of 3"
        binding.tvStepTitle.text = title
        binding.tvStepSubtitle.text = subtitle

        listOf(binding.stepBar1, binding.stepBar2, binding.stepBar3).forEachIndexed { index, bar ->
            val color = if (index < step) R.color.teal else R.color.step_inactive
            bar.backgroundTintList = ColorStateList.valueOf(getColor(color))
        }
        listOf(binding.tvStepLabel1, binding.tvStepLabel2, binding.tvStepLabel3).forEachIndexed { index, label ->
            val current = index + 1 == step
            label.setTextColor(getColor(if (index < step) R.color.teal else R.color.muted))
            label.setTypeface(null, if (current) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
        }

        binding.btnBack.isVisible = step > 1
        binding.btnNext.text = if (step == 3) "Create account" else "Continue"
        stepBack.isEnabled = step > 1

        binding.scroll.scrollTo(0, 0)
    }

    private fun onNext() {
        val valid = when (step) {
            1 -> validateStep1()
            2 -> validateStep2()
            else -> validateStep3()
        }
        if (!valid) return

        if (step < 3) showStep(step + 1) else createAccount()
    }

    private fun setupLiveValidation() {
        binding.etName.clearErrorOnType(binding.tilName)
        binding.etEmail.clearErrorOnType(binding.tilEmail)
        binding.etPhone.clearErrorOnType(binding.tilPhone)

        binding.etNik.doAfterTextChanged {
            val length = it?.length ?: 0
            binding.tilNik.error = null
            binding.tilNik.helperText =
                if (length == 16) "✓ NIK looks good" else "Used to verify your identity at the clinic."
            binding.tilNik.setHelperTextColor(
                ColorStateList.valueOf(getColor(if (length == 16) R.color.status_done else R.color.gray))
            )
        }

        binding.etPassword.doAfterTextChanged {
            binding.tilPassword.error = null
            showStrength(it?.toString().orEmpty())
            checkConfirmMatches()
        }

        binding.etConfirm.doAfterTextChanged { checkConfirmMatches() }
    }

    private fun TextView.clearErrorOnType(layout: TextInputLayout) =
        doAfterTextChanged { layout.error = null }

    private fun showStrength(password: String) {
        binding.layoutStrength.isVisible = password.isNotEmpty()
        if (password.isEmpty()) return

        val score = listOf(
            password.length >= 8,
            password.any { it.isLetter() } && password.any { it.isDigit() },
            password.any { it.isUpperCase() } && password.any { it.isLowerCase() },
            password.length >= 12 || password.any { !it.isLetterOrDigit() },
        ).count { it }.coerceAtLeast(1)

        val (label, color) = when (score) {
            1 -> "Weak" to R.color.danger
            2 -> "Fair" to R.color.status_pharmacy
            3 -> "Good" to R.color.teal
            else -> "Strong" to R.color.status_done
        }

        binding.pbStrength.setProgressCompat(score, true)
        binding.pbStrength.setIndicatorColor(getColor(color))
        binding.tvStrength.text = label
        binding.tvStrength.setTextColor(getColor(color))
    }

    private fun checkConfirmMatches() {
        val confirm = binding.etConfirm.text.toString()
        binding.tilConfirm.error =
            if (confirm.isNotEmpty() && confirm != binding.etPassword.text.toString()) "Passwords don't match"
            else null
    }

    private fun showDob() {
        binding.etDob.setText(formatDob(dob))
        binding.tilDob.helperText = ageFrom(dob)?.let { "Age: $it years" }
    }

    private fun validateStep1(): Boolean {
        var ok = true

        if (binding.etName.value().length < 3) {
            binding.tilName.error = "Please enter your full name"
            ok = false
        }
        if (!binding.etNik.value().matches(Regex("\\d{16}"))) {
            binding.tilNik.error = "NIK must be exactly 16 digits"
            ok = false
        }
        if (dob == null) {
            binding.tilDob.error = "Please select your date of birth"
            ok = false
        }
        if (!binding.btnMale.isChecked && !binding.btnFemale.isChecked) {
            binding.tvGenderError.isVisible = true
            ok = false
        }
        return ok
    }

    private fun validateStep2(): Boolean {
        var ok = true
        val password = binding.etPassword.text.toString()

        if (!Patterns.EMAIL_ADDRESS.matcher(binding.etEmail.value()).matches()) {
            binding.tilEmail.error = "Please enter a valid email address"
            ok = false
        }
        if (phoneDigits().length !in 9..13) {
            binding.tilPhone.error = "Please enter a valid mobile number"
            ok = false
        }
        if (password.length < 8 || password.none { it.isLetter() } || password.none { it.isDigit() }) {
            binding.tilPassword.error = "Use at least 8 characters with letters and numbers"
            ok = false
        }
        if (binding.etConfirm.text.toString() != password) {
            binding.tilConfirm.error = "Passwords don't match"
            ok = false
        }
        return ok
    }

    private fun validateStep3(): Boolean {
        if (!binding.cbAgreement.isChecked) {
            binding.tvAgreementError.isVisible = true
            return false
        }
        return true
    }

    private fun phoneDigits(): String =
        binding.etPhone.value().filter { it.isDigit() }.removePrefix("62").removePrefix("0")

    private fun TextView.value(): String = text.toString().trim()

    private fun TextView.optional(): String? = value().ifEmpty { null }

    private fun selectGender(selected: MaterialButton) {
        binding.btnMale.isChecked = selected == binding.btnMale
        binding.btnFemale.isChecked = selected == binding.btnFemale
        binding.tvGenderError.isVisible = false
    }

    private fun buildBloodTypes() {
        val gap = (8 * resources.displayMetrics.density).toInt()
        val height = (44 * resources.displayMetrics.density).toInt()
        bloodTypes.forEachIndexed { index, type ->
            val button = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
            button.textSize = 15f
            button.setTypeface(null, android.graphics.Typeface.BOLD)
            button.isCheckable = true
            button.text = type
            button.isAllCaps = false
            button.letterSpacing = 0f
            button.insetTop = 0
            button.insetBottom = 0
            button.cornerRadius = gap
            button.strokeWidth = (1.5f * resources.displayMetrics.density).toInt()
            button.strokeColor = getColorStateList(R.color.option_stroke)
            button.backgroundTintList = getColorStateList(R.color.option_bg)
            button.setTextColor(getColorStateList(R.color.option_text))
            button.rippleColor = getColorStateList(R.color.teal_50)
            button.layoutParams = GridLayout.LayoutParams(
                GridLayout.spec(index / 4),
                GridLayout.spec(index % 4, 1f)
            ).apply {
                width = 0
                this.height = height
                if (index % 4 != 0) marginStart = gap
                if (index >= 4) topMargin = gap
            }
            button.setOnClickListener { chooseBloodType(if (bloodType == type) null else type) }
            bloodButtons += button
            binding.gridBloodType.addView(button)
        }
        binding.tvBloodUnknown.setOnClickListener {
            chooseBloodType(if (bloodType == NOT_SURE) null else NOT_SURE)
        }
        chooseBloodType(bloodType)
    }

    private fun chooseBloodType(type: String?) {
        bloodType = type
        bloodButtons.forEach { it.isChecked = it.text == type }
        binding.tvBloodUnknown.text = if (type == NOT_SURE) "✓ I don't know" else "I don't know"
    }

    private fun showTerms() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Terms & Privacy Policy")
            .setMessage(
                "cliniQ stores your identity, contact and health information to manage " +
                    "appointments, queues and prescriptions at our clinics.\n\n" +
                    "• Your data is only visible to you and to clinic staff involved in your care.\n" +
                    "• Health information is used by doctors and pharmacists to treat you safely.\n" +
                    "• You can update your profile at any time.\n" +
                    "• We never sell your data to third parties."
            )
            .setPositiveButton("I agree") { _, _ -> binding.cbAgreement.isChecked = true }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun createAccount() {
        val name = binding.etName.value()
        val email = binding.etEmail.value()
        val password = binding.etPassword.text.toString()
        val profile = Profile(
            fullName = name,
            nik = binding.etNik.value(),
            dateOfBirth = dob,
            phone = "+62" + phoneDigits(),
            gender = if (binding.btnMale.isChecked) "Male" else "Female",
            bloodType = bloodType,
            allergies = binding.etAllergies.optional(),
            conditions = binding.etConditions.optional(),
            medications = binding.etMedications.optional(),
        )

        binding.btnNext.isEnabled = false
        binding.btnBack.isEnabled = false
        binding.btnNext.text = "Creating account..."

        launchSafely(
            onDone = {
                binding.btnNext.isEnabled = true
                binding.btnBack.isEnabled = true
                binding.btnNext.text = "Create account"
            },
            onError = { e ->
                val msg = e.message.orEmpty()
                if (msg.contains("already", ignoreCase = true)) {
                    showStep(2)
                    binding.tilEmail.error = "This email is already registered"
                } else {
                    toast(msg.ifBlank { "Sign up failed. Please try again." })
                }
            }
        ) {
            ClinicRepo.signUp(
                name,
                email,
                password,
                details = mapOf(
                    "nik" to profile.nik,
                    "date_of_birth" to profile.dateOfBirth,
                    "phone" to profile.phone,
                    "gender" to profile.gender,
                    "blood_type" to profile.bloodType,
                    "allergies" to profile.allergies,
                    "conditions" to profile.conditions,
                    "medications" to profile.medications,
                ),
            )

            if (ClinicRepo.hasSession()) {
                runCatching { ClinicRepo.saveProfile(profile) }

                // Login looks up the role and opens the matching home
                startActivity(
                    Intent(this, LoginActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                finish()
            } else {
                MaterialAlertDialogBuilder(this)
                    .setTitle("Check your email")
                    .setMessage("We sent a confirmation link to $email. Confirm it, then log in.")
                    .setCancelable(false)
                    .setPositiveButton("Go to login") { _, _ -> finish() }
                    .show()
            }
        }
    }

    private fun toast(message: String) =
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    companion object {
        private const val KEY_STEP = "step"
        private const val KEY_DOB = "dob"
        private const val KEY_BLOOD = "blood"
        private const val NOT_SURE = "Not sure"
    }
}
