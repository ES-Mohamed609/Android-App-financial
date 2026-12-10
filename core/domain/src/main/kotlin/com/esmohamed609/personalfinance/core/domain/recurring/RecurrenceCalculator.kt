package com.esmohamed609.personalfinance.core.domain.recurring

import com.esmohamed609.personalfinance.core.model.recurring.FrequencyUnit
import com.esmohamed609.personalfinance.core.model.recurring.RecurrenceSchedule
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Pure date math for recurring rules.
 *
 * Occurrence n of a rule is always `start + n * interval units`, computed from the start date. That
 * keeps month-end rules stable (31 Jan, 28 Feb, 31 Mar, ...) and makes every occurrence date a pure
 * function of the schedule, which the duplicate protection relies on.
 */
object RecurrenceCalculator {

    /** The [index]th occurrence (0 is [start]). */
    fun occurrenceAt(schedule: RecurrenceSchedule, start: LocalDate, index: Long): LocalDate {
        require(index >= 0) { "index must not be negative" }
        val steps = Math.multiplyExact(index, schedule.interval.toLong())
        return when (schedule.unit) {
            FrequencyUnit.DAY -> start.plusDays(steps)
            FrequencyUnit.WEEK -> start.plusWeeks(steps)
            FrequencyUnit.MONTH -> start.plusMonths(steps)
            FrequencyUnit.YEAR -> start.plusYears(steps)
        }
    }

    /**
     * The first occurrence on or after [date], or null when it would fall after [endDate].
     */
    fun firstOnOrAfter(
        schedule: RecurrenceSchedule,
        start: LocalDate,
        date: LocalDate,
        endDate: LocalDate? = null,
    ): LocalDate? {
        val result = if (!date.isAfter(start)) {
            start
        } else {
            val unit = when (schedule.unit) {
                FrequencyUnit.DAY -> ChronoUnit.DAYS
                FrequencyUnit.WEEK -> ChronoUnit.WEEKS
                FrequencyUnit.MONTH -> ChronoUnit.MONTHS
                FrequencyUnit.YEAR -> ChronoUnit.YEARS
            }
            // An estimate that is never too high, then step forward. Month and year lengths vary, so
            // the estimate can be one short; the loop fixes that.
            var index = unit.between(start, date) / schedule.interval
            while (occurrenceAt(schedule, start, index).isBefore(date)) index++
            occurrenceAt(schedule, start, index)
        }
        return result.takeIf { endDate == null || !it.isAfter(endDate) }
    }

    /** The first occurrence strictly after [date], or null when it would fall after [endDate]. */
    fun nextAfter(
        schedule: RecurrenceSchedule,
        start: LocalDate,
        date: LocalDate,
        endDate: LocalDate? = null,
    ): LocalDate? = firstOnOrAfter(schedule, start, date.plusDays(1), endDate)

    /**
     * Every occurrence from [from] (inclusive) up to [until] (inclusive), capped at [limit] dates.
     */
    fun occurrencesBetween(
        schedule: RecurrenceSchedule,
        start: LocalDate,
        from: LocalDate,
        until: LocalDate,
        endDate: LocalDate? = null,
        limit: Int = Int.MAX_VALUE,
    ): List<LocalDate> {
        val result = mutableListOf<LocalDate>()
        var next = firstOnOrAfter(schedule, start, from, endDate)
        while (next != null && !next.isAfter(until) && result.size < limit) {
            result += next
            next = nextAfter(schedule, start, next, endDate)
        }
        return result
    }

    /**
     * Where a rule continues after its schedule, start or end date was edited.
     *
     * A rule that has never handled a date is treated like a new one and starts at [start]. Otherwise
     * dates already handled are never repeated, and dates before the edit that the old schedule had
     * not reached are not back-filled under the new schedule.
     *
     * @param lastHandledDate the latest date that has an occurrence (posted or not), if any.
     * @param previousNext the rule's next date before the edit (null once ended).
     */
    fun nextAfterEdit(
        schedule: RecurrenceSchedule,
        start: LocalDate,
        endDate: LocalDate?,
        lastHandledDate: LocalDate?,
        previousNext: LocalDate?,
        today: LocalDate,
    ): LocalDate? {
        if (lastHandledDate == null) return firstOnOrAfter(schedule, start, start, endDate)
        // An overdue date the old schedule was about to record still counts, hence min(next, today).
        val notBefore = maxOf(start, lastHandledDate.plusDays(1), minOf(previousNext ?: today, today))
        return firstOnOrAfter(schedule, start, notBefore, endDate)
    }

    /**
     * Where a paused rule continues when resumed: dates that passed while paused are skipped, today
     * still counts.
     */
    fun nextAfterResume(
        schedule: RecurrenceSchedule,
        start: LocalDate,
        endDate: LocalDate?,
        previousNext: LocalDate?,
        today: LocalDate,
    ): LocalDate? {
        val notBefore = maxOf(previousNext ?: today, today)
        return firstOnOrAfter(schedule, start, notBefore, endDate)
    }
}
