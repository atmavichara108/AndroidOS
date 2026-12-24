package ru.rudra.androidos.pa.domain.intent

import java.time.LocalDate

/**
 * How often a recurring task repeats. The value is stored in the task's
 * `recurring` attribute; [labelRu] is what the clarification panel shows.
 */
enum class RecurrencePeriod(val attrValue: String, val labelRu: String) {
    DAILY("daily", "каждый день"),
    WEEKLY("weekly", "каждую неделю"),
    MONTHLY("monthly", "каждый месяц"),
}

/**
 * A recurrence rule of a repeating task (object, not a bare string, so the
 * spawn logic lives with the data): parses the stored attribute and computes
 * the next occurrence's due date. Pure and testable; the host calls it when a
 * recurring task reaches DONE and immediately spawns the next occurrence.
 *
 * Legacy captures marked recurring only as "true" (before periods existed)
 * fall back to WEEKLY.
 */
class RecurrenceRule private constructor(val period: RecurrencePeriod) {

    /** The next occurrence's due date, counted from [completedOn]. */
    fun nextDue(completedOn: LocalDate): LocalDate = when (period) {
        RecurrencePeriod.DAILY -> completedOn.plusDays(1)
        RecurrencePeriod.WEEKLY -> completedOn.plusWeeks(1)
        RecurrencePeriod.MONTHLY -> completedOn.plusMonths(1)
    }

    /** The value to store back into the spawned occurrence's `recurring` attr. */
    fun toAttrValue(): String = period.attrValue

    companion object {
        fun parse(attrValue: String?): RecurrenceRule? = when (attrValue) {
            null -> null
            "true" -> RecurrenceRule(RecurrencePeriod.WEEKLY)
            else -> RecurrencePeriod.entries
                .firstOrNull { it.attrValue == attrValue }
                ?.let { RecurrenceRule(it) }
        }

        fun of(period: RecurrencePeriod): RecurrenceRule = RecurrenceRule(period)
    }
}
