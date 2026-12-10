package com.esmohamed609.personalfinance.feature.reports

import com.esmohamed609.personalfinance.core.model.analytics.ReportPeriod
import com.esmohamed609.personalfinance.core.model.analytics.ReportPeriodType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale

class ReportsFormatTest {
    private val day = LocalDate.of(2026, 12, 10)

    @Test
    fun compactAmounts() {
        assertEquals("950", ReportsFormat.compact(95_000, "EGP"))
        assertEquals("12.5K", ReportsFormat.compact(1_250_000, "EGP"))
        assertEquals("-3M", ReportsFormat.compact(-300_000_000, "EGP"))
        assertEquals("1.5K", ReportsFormat.compact(1_500_000, "KWD")) // three decimals
    }

    @Test
    fun percentages() {
        assertEquals("42.5%", ReportsFormat.percent(BigDecimal("42.5")))
        assertEquals("40%", ReportsFormat.percent(BigDecimal("40.0")))
        assertEquals("+3.2%", ReportsFormat.signedPercent(BigDecimal("3.2")))
        assertEquals("-1%", ReportsFormat.signedPercent(BigDecimal("-1.0")))
        assertEquals("–", ReportsFormat.percent(null))
    }

    @Test
    fun periodTitles() {
        val uk = Locale.UK
        assertEquals("December 2026", ReportsFormat.periodTitle(ReportPeriod.containing(ReportPeriodType.MONTH, day), uk))
        assertEquals("Q4 2026", ReportsFormat.periodTitle(ReportPeriod.containing(ReportPeriodType.QUARTER, day), uk))
        assertEquals("2026", ReportsFormat.periodTitle(ReportPeriod.containing(ReportPeriodType.YEAR, day), uk))
        assertEquals("7 – 13 Dec 2026", ReportsFormat.periodTitle(ReportPeriod.containing(ReportPeriodType.WEEK, day), uk))
        assertEquals(
            "29 Dec 2025 – 4 Jan 2026",
            ReportsFormat.periodTitle(ReportPeriod.containing(ReportPeriodType.WEEK, LocalDate.of(2026, 1, 1)), uk),
        )
    }
}
