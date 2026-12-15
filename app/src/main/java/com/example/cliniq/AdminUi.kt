package com.example.cliniq

import android.view.View
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import com.example.cliniq.databinding.ViewEmptyStateBinding
import com.example.cliniq.databinding.ViewPageHeaderBinding
import com.example.cliniq.databinding.ViewStatCardBinding
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Today's date, and the branch when the queue rows say which one. */
fun bindPageHeader(header: ViewPageHeaderBinding, title: String, entries: List<QueueEntry>?) {
    header.tvTitle.text = title
    val date = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", Locale.ENGLISH))
    val branch = entries?.firstNotNullOfOrNull { it.branchName?.takeIf(String::isNotBlank) }
    header.tvSubtitle.text = listOfNotNull(date, branch).joinToString(" · ")
}

/** [value] null shows "–" until the first load succeeds. */
fun bindStatCard(
    card: ViewStatCardBinding,
    @DrawableRes icon: Int,
    label: String,
    value: Int?,
    warning: Boolean = false,
) {
    card.ivIcon.setImageResource(icon)
    card.ivIcon.setBackgroundResource(if (warning) R.drawable.bg_icon_circle_error else R.drawable.bg_icon_circle)
    ImageViewCompat.setImageTintList(
        card.ivIcon,
        android.content.res.ColorStateList.valueOf(
            if (warning) ContextCompat.getColor(card.root.context, R.color.field_error)
            else com.google.android.material.color.MaterialColors.getColor(card.root, androidx.appcompat.R.attr.colorPrimary)
        ),
    )
    card.tvLabel.text = label
    card.tvValue.text = value?.toString() ?: "–"
}

fun List<QueueEntry>.countOf(status: String) = count { it.status == status }

object EmptyState {

    /** Icon in a tinted circle, a title, a description, and an optional button. */
    fun bind(
        view: ViewEmptyStateBinding,
        @DrawableRes icon: Int,
        title: String,
        description: String,
        buttonText: String? = null,
        onButton: (() -> Unit)? = null,
    ) {
        view.ivImage.setImageResource(icon)
        view.tvTitle.text = title
        view.tvDescription.text = description
        view.btnAction.isVisible = buttonText != null
        view.btnAction.text = buttonText
        view.btnAction.setOnClickListener(onButton?.let { action -> View.OnClickListener { action() } })
    }

    /**
     * Swaps the icon circle for an illustration drawable, about 180dp wide.
     * The layout itself stays the same.
     */
    fun setIllustration(view: ViewEmptyStateBinding, @DrawableRes illustration: Int) {
        val density = view.root.resources.displayMetrics.density
        view.ivImage.apply {
            background = null
            setPadding(0, 0, 0, 0)
            ImageViewCompat.setImageTintList(this, null)
            adjustViewBounds = true
            layoutParams = (layoutParams as ViewGroup.LayoutParams).apply {
                width = (180 * density).toInt()
                height = ViewGroup.LayoutParams.WRAP_CONTENT
            }
            setImageResource(illustration)
        }
    }
}

/** A scan that ended in a check-in or a completed visit. Kept only while the app is running. */
data class RecentScan(
    val queueNo: String?,
    val patientName: String?,
    val action: String,
    val timeMillis: Long,
)

object RecentScans {
    private val _items = MutableStateFlow<List<RecentScan>>(emptyList())
    val items: StateFlow<List<RecentScan>> = _items.asStateFlow()

    fun add(queueNo: String?, patientName: String?, action: String) {
        val scan = RecentScan(queueNo, patientName, action, System.currentTimeMillis())
        _items.value = (listOf(scan) + _items.value).take(5)
    }

    const val CHECKED_IN = "Checked in"
    const val COMPLETED = "Visit completed"
}
