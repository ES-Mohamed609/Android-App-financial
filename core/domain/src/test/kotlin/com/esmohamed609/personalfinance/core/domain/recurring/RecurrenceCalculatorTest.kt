package com.esmohamed609.personalfinance.core.domain.recurring

import com.esmohamed609.personalfinance.core.model.recurring.FrequencyUnit
import com.esmohamed609.personalfinance.core.model.recurring.RecurrenceSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class RecurrenceCalculatorTest {

    private fun d(text: String) = LocalDate.parse(text)

    @Test
    fun monthlyFromMonthEndClampsAndReturnsToTheThirtyFirst() {
        val dates = RecurrenceCalculator.occurrencesBetween(
            RecurrenceSchedule.Monthly, start = d("2026-01-31"), from = d("2026-01-01"), until = d("2026-05-31"),
        )
        assertEquals(
            listOf("2026-01-31", "2026-02-28", "2026-03-31", "2026-04-30", "2026-05-31").map(::d),
            dates,
        )
    }

    @Test
    fun monthlyInLeapYearUsesTheTwentyNinth() {
        assertEquals(
            d("2028-02-29"),
            RecurrenceCalculator.nextAfter(RecurrenceSchedule.Monthly, d("2028-01-31"), d("2028-01-31")),
        )
    }

    @Test
    fun yearlyOnLeapDayFallsBackToFebruaryTwentyEighth() {
        val dates = RecurrenceCalculator.occurrencesBetween(
            RecurrenceSchedule.Yearly, d("2024-02-29"), d("2024-01-01"), d("2028-12-31"),
        )
        assertEquals(listOf("2024-02-29", "2025-02-28", "2026-02-28", "2027-02-28", "2028-02-29").map(::d), dates)
    }

    @Test
    fun customIntervalsCountFromTheStartDate() {
        val everyTenDays = RecurrenceSchedule(FrequencyUnit.DAY, 10)
        assertEquals(d("2026-01-21"), RecurrenceCalculator.firstOnOrAfter(everyTenDays, d("2026-01-01"), d("2026-01-12")))
        assertEquals(d("2026-01-21"), RecurrenceCalculator.firstOnOrAfter(everyTenDays, d("2026-01-01"), d("2026-01-21")))

        assertEquals(
            d("2026-01-29"),
            RecurrenceCalculator.nextAfter(RecurrenceSchedule.Biweekly, d("2026-01-01"), d("2026-01-15")),
        )
        val quarterly = RecurrenceCalculator.occurrencesBetween(
            RecurrenceSchedule.Quarterly, d("2026-01-15"), d("2026-01-01"), d("2026-12-31"),
        )
        assertEquals(listOf("2026-01-15", "2026-04-15", "2026-07-15", "2026-10-15").map(::d), quarterly)
    }

    @Test
    fun beforeTheStartTheFirstOccurrenceIsTheStart() {
        assertEquals(
            d("2026-03-05"),
            RecurrenceCalculator.firstOnOrAfter(RecurrenceSchedule.Monthly, d("2026-03-05"), d("2025-01-01")),
        )
    }

    @Test
    fun endDateIsInclusiveAndStopsTheRule() {
        val schedule = RecurrenceSchedule.Monthly
        assertEquals(
            d("2026-03-10"),
            RecurrenceCalculator.nextAfter(schedule, d("2026-01-10"), d("2026-02-10"), endDate = d("2026-03-10")),
        )
        assertNull(RecurrenceCalculator.nextAfter(schedule, d("2026-01-10"), d("2026-03-10"), endDate = d("2026-03-10")))
    }

    @Test
    fun occurrencesBetweenRespectsTheLimit() {
        val dates = RecurrenceCalculator.occurrencesBetween(
            RecurrenceSchedule.Daily, d("2026-01-01"), d("2026-01-01"), d("2026-12-31"), limit = 5,
        )
        assertEquals(5, dates.size)
        assertEquals(d("2026-01-05"), dates.last())
    }

    @Test
    fun everyOccurrenceIsReachableFromAnyDateBetween() {
        // Exhaustive check that firstOnOrAfter never skips or invents a date, for every unit.
        val start = d("2024-01-31")
        listOf(
            RecurrenceSchedule.Daily, RecurrenceSchedule(FrequencyUnit.DAY, 3), RecurrenceSchedule.Biweekly,
            RecurrenceSchedule.Monthly, RecurrenceSchedule(FrequencyUnit.MONTH, 5), RecurrenceSchedule.Yearly,
        ).forEach { schedule ->
            val expected = (0L..40L).map { RecurrenceCalculator.occurrenceAt(schedule, start, it) }
            var day = start
            while (day.isBefore(expected.last())) {
                val first = RecurrenceCalculator.firstOnOrAfter(schedule, start, day)
                assertEquals("$schedule on $day", expected.first { !it.isBefore(day) }, first)
                day = day.plusDays(if (schedule.unit == FrequencyUnit.YEAR) 7 else 1)
            }
        }
    }

    @Test
    fun editKeepsAnOverdueDateAndNeverRepeatsAHandledOne() {
        val schedule = RecurrenceSchedule.Monthly
        // Handled 1 Nov; 1 Dec is overdue (app not opened yet); user edits the amount on 10 Dec.
        assertEquals(
            d("2026-12-01"),
            RecurrenceCalculator.nextAfterEdit(
                schedule, d("2026-01-01"), null, lastHandledDate = d("2026-11-01"),
                previousNext = d("2026-12-01"), today = d("2026-12-10"),
            ),
        )
        // Moving the day of month to the 5th does not back-fill 5 Nov.
        assertEquals(
            d("2026-12-05"),
            RecurrenceCalculator.nextAfterEdit(
                schedule, d("2026-01-05"), null, lastHandledDate = d("2026-11-01"),
                previousNext = d("2026-12-01"), today = d("2026-12-10"),
            ),
        )
    }

    @Test
    fun editOfANeverRunRuleStartsAtItsStart() {
        assertEquals(
            d("2026-11-01"),
            RecurrenceCalculator.nextAfterEdit(
                RecurrenceSchedule.Monthly, d("2026-11-01"), null, lastHandledDate = null,
                previousNext = d("2026-12-01"), today = d("2026-12-10"),
            ),
        )
    }

    @Test
    fun resumeSkipsDatesThatPassedWhilePausedButKeepsToday() {
        val schedule = RecurrenceSchedule.Daily
        assertEquals(
            d("2026-12-10"),
            RecurrenceCalculator.nextAfterResume(schedule, d("2026-01-01"), null, d("2026-11-01"), d("2026-12-10")),
        )
        // Paused and resumed before the next date: nothing changes.
        assertEquals(
            d("2026-12-20"),
            RecurrenceCalculator.nextAfterResume(
                RecurrenceSchedule.Monthly, d("2026-01-20"), null, d("2026-12-20"), d("2026-12-10"),
            ),
        )
    }
}
