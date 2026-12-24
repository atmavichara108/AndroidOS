package ru.rudra.androidos.pa.domain.calendar

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * A time-scoped entity projected for a calendar (docs/roadmap.md: personal
 * productivity contour). Kept separate from the storage [Entity] model so the
 * domain can describe what should be on someone's calendar without knowing
 * whether the sink is the phone's system calendar, a file or a peer.
 *
 * [startsAt]/[endsAt] are ISO-8601 instants; [endsAt] may be absent when the
 * capture named only a moment.
 */
data class CalendarEvent(
    val title: String,
    val startsAt: String,
    val endsAt: String? = null,
    val location: String? = null,
    val description: String? = null,
    val allDay: Boolean = false,
)

object CalendarEventPlanner {

    /** How long a calendar entry runs when the capture named only its start. */
    val defaultDuration: Duration = Duration.ofMinutes(30)

    /**
     * Builds the calendar projection for a time-scoped capture. An entry that
     * starts at [triggerAt] and has no explicit end runs for
     * [defaultDuration], so the phone's calendar shows a sane block rather than
     * an instantaneous point.
     */
    fun single(title: String, triggerAt: String, location: String? = null): CalendarEvent {
        val start = Instant.parse(triggerAt)
        return CalendarEvent(
            title = title,
            startsAt = start.toString(),
            endsAt = start.plus(defaultDuration).toString(),
            location = location,
        )
    }

    /**
     * Builds the calendar projection for a date-only deadline (e.g. a
     * task's dueAt): an all-day entry spanning [date] itself. All-day
     * boundaries are UTC midnights per the CalendarContract convention; the
     * sink sets the provider's IS_ALLDAY flag, so no clock time is shown.
     */
    fun allDay(title: String, date: LocalDate, location: String? = null): CalendarEvent =
        CalendarEvent(
            title = title,
            startsAt = date.atStartOfDay(ZoneOffset.UTC).toInstant().toString(),
            endsAt = date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toString(),
            location = location,
            allDay = true,
        )
}