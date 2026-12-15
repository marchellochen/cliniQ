package com.example.cliniq

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.cliniq.databinding.ViewScreenHeaderBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Runs network code in a coroutine (so the UI doesn't freeze) and shows any error as a Toast.
 * [onDone] always runs afterwards, e.g. to re-enable a button.
 */
fun AppCompatActivity.launchSafely(
    onDone: () -> Unit = {},
    onError: (Exception) -> Unit = {
        Toast.makeText(
            this,
            it.message ?: "Something went wrong",
            Toast.LENGTH_LONG
        ).show()
    },
    block: suspend () -> Unit
) {
    lifecycleScope.launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onError(e)
        }
        onDone()
    }
}

/** Shared helpers for every screen except Login and Signup. */
open class BaseActivity : AppCompatActivity() {

    /** The only role allowed to see this screen. */
    protected open val requiredRole: UserRole = UserRole.PATIENT

    /**
     * Sends anyone with another role (or no known role, e.g. after Android restarted the app)
     * back through Login, which opens the right home. Subclasses that do work in onCreate
     * and are not for patients should return early when [isFinishing] is true.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (SessionHolder.role != requiredRole) {
            startActivity(
                Intent(this, LoginActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            )
            finish()
        }
    }

    protected fun setupHeader(header: ViewScreenHeaderBinding, title: String, subtitle: String? = null) {
        supportActionBar?.hide()
        header.btnBack.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        setHeader(header, title, subtitle)
    }

    protected fun setHeader(header: ViewScreenHeaderBinding, title: String, subtitle: String? = null) {
        header.tvTitle.text = title
        header.tvSubtitle.text = subtitle.orEmpty()
        header.tvSubtitle.visibility = if (subtitle.isNullOrBlank()) View.GONE else View.VISIBLE
    }

    protected fun setupBar(title: String, showBack: Boolean = true) {
        supportActionBar?.title = title
        supportActionBar?.setDisplayHomeAsUpEnabled(showBack)
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }

    /** Jump back to Home (or to the given tab) and close everything stacked above it. */
    protected fun goHome(tab: Int? = null) {
        val intent = Intent(this, HomeActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (tab != null) intent.putExtra(HomeActivity.EXTRA_TAB, tab)

        startActivity(intent)
        finish()
    }
}
