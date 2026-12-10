package com.esmohamed609.personalfinance.core.model.analytics

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** The kinds of period a report can cover. */
enum class ReportPeriodType { WEEK, MONTH, QUARTER, YEAR, CUSTOM }

/**
 * An inclusive range of calendar days in the user's time zone.
 *
 * Periods are built from [LocalDate]s, so month lengths, leap years and quarter boundaries come from
 * the calendar and never from a fixed number of days.
 */
data class ReportPeriod(
    val type: ReportPeriodType,
    val start: LocalDate,
    val end: LocalDate,
    /** First day of the week, from the user's locale. Only matters for [ReportPeriodType.WEEK]. */
    val firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY,
) {
    init {
        require(!start.isAfter(end)) { "start must not be after end" }
    }

    /** Number of days in the period, both ends included. */
    val lengthInDays: Long get() = ChronoUnit.DAYS.between(start, end) + 1

    operator fun contains(date: LocalDate): Boolean = !date.isBefore(start) && !date.isAfter(end)

    /**
     * The period just before this one: the previous calendar week, month, quarter or year, or for a
     * custom range the same number of days immediately before it.
     */
    fun previous(): ReportPeriod = when (type) {
        ReportPeriodType.CUSTOM -> custom(start.minusDays(lengthInDays), start.minusDays(1), firstDayOfWeek)
        else -> containing(type, start.minusDays(1), firstDayOfWeek)
    }

    /** The period just after this one. */
    fun next(): ReportPeriod = when (type) {
        ReportPeriodType.CUSTOM -> custom(end.plusDays(1), end.plusDays(lengthInDays), firstDayOfWeek)
        else -> containing(type, end.plusDays(1), firstDayOfWeek)
    }

    /** Days of the period that have already happened by [today]; 0 when it lies in the future. */
    fun elapsedDays(today: LocalDate): Long = when {
        today.isBefore(start) -> 0
        today.isAfter(end) -> lengthInDays
        else -> ChronoUnit.DAYS.between(start, today) + 1
    }

    companion object {
        /** The calendar week, month, quarter or year that contains [date]. */
        fun containing(
            type: ReportPeriodType,
            date: LocalDate,
            firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY,
        ): ReportPeriod = when (type) {
            ReportPeriodType.WEEK -> {
                val start = date.with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
                ReportPeriod(type, start, start.plusDays(6), firstDayOfWeek)
            }
            ReportPeriodType.MONTH -> {
                val month = YearMonth.from(date)
                ReportPeriod(type, month.atDay(1), month.atEndOfMonth(), firstDayOfWeek)
            }
            ReportPeriodType.QUARTER -> {
                val firstMonth = (date.monthValue - 1) / 3 * 3 + 1
                val start = YearMonth.of(date.year, firstMonth)
                ReportPeriod(type, start.atDay(1), start.plusMonths(2).atEndOfMonth(), firstDayOfWeek)
            }
            ReportPeriodType.YEAR ->
                ReportPeriod(type, date.withDayOfYear(1), date.withDayOfYear(date.lengthOfYear()), firstDayOfWeek)
            ReportPeriodType.CUSTOM -> custom(date, date, firstDayOfWeek)
        }

        /** A custom range; the ends are swapped if given in reverse. */
        fun custom(from: LocalDate, to: LocalDate, firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY): ReportPeriod =
            if (from.isAfter(to)) {
                ReportPeriod(ReportPeriodType.CUSTOM, to, from, firstDayOfWeek)
            } else {
                ReportPeriod(ReportPeriodType.CUSTOM, from, to, firstDayOfWeek)
            }
    }
}

/** Size of the buckets a period's charts are split into. */
enum class BucketSize { DAY, WEEK, MONTH, YEAR }
