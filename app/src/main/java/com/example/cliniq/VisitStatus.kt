package com.example.cliniq

import android.graphics.Color
import android.widget.TextView
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId

/**
 * The visit flow stored in appointments.status.
 * [step] is the position on the Check-in, Doctor, Pharmacy, Done indicator.
 */
enum class VisitStatus(
    val label: String,
    val step: Int,
    val pill: Int,
    val pillText: String,
    private vararg val values: String,
) {
    // "booked", "awaiting_medicine" and "completed" come from the earlier flow
    WAITING("Waiting", 0, R.drawable.bg_pill_blue, "#1F5F99", "waiting", "booked"),
    CHECKED_IN("Checked in", 1, R.drawable.bg_pill_teal, "#0A5560", "checked_in"),
    CALLED("Your turn", 1, R.drawable.bg_pill_amber, "#8A4B0A", "called"),
    IN_PHARMACY("Pharmacy", 2, R.drawable.bg_pill_amber, "#8A4B0A", "in_pharmacy", "awaiting_medicine"),
    DONE("Completed", 3, R.drawable.bg_pill_green, "#1E6B3A", "done", "completed"),
    CANCELLED("Cancelled", -1, R.drawable.bg_pill_gray, "#5B6B6D", "cancelled");

    companion object {
        /** Null for a status this version of the app does not know. */
        fun of(raw: String): VisitStatus? = entries.firstOrNull { raw in it.values }
    }
}

val Appointment.visitStatus: VisitStatus? get() = VisitStatus.of(status)

/** The day of the visit: the booked date, or the day the queue number was taken. */
val Appointment.visitDate: LocalDate?
    get() = appointmentDate
        ?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
        ?: createdAt?.let {
            runCatching {
                OffsetDateTime.parse(it).atZoneSameInstant(ZoneId.systemDefault()).toLocalDate()
            }.getOrNull()
        }

/** A visit on a later day that has not started yet. */
val Appointment.isUpcoming: Boolean
    get() = visitStatus == VisitStatus.WAITING && visitDate?.isAfter(LocalDate.now()) == true

/** Shows the status as a coloured pill. An unknown status is shown as it is stored. */
fun TextView.showStatus(appt: Appointment) {
    val status = appt.visitStatus
    text = status?.label ?: appt.status
    setBackgroundResource(status?.pill ?: R.drawable.bg_pill_gray)
    setTextColor(Color.parseColor(status?.pillText ?: "#5B6B6D"))
}
