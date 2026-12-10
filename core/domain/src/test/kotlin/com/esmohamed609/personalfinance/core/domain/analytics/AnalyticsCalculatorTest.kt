package com.esmohamed609.personalfinance.core.domain.analytics

import com.esmohamed609.personalfinance.core.model.analytics.AnalyticsAccount
import com.esmohamed609.personalfinance.core.model.analytics.AnalyticsSnapshot
import com.esmohamed609.personalfinance.core.model.analytics.BalanceMovement
import com.esmohamed609.personalfinance.core.model.analytics.BucketSize
import com.esmohamed609.personalfinance.core.model.analytics.BudgetLimit
import com.esmohamed609.personalfinance.core.model.analytics.CashFlowEntry
import com.esmohamed609.personalfinance.core.model.analytics.CashFlowKind
import com.esmohamed609.personalfinance.core.model.analytics.CashFlowTotals
import com.esmohamed609.personalfinance.core.model.analytics.ReportPeriod
import com.esmohamed609.personalfinance.core.model.analytics.ReportPeriodType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

class AnalyticsCalculatorTest {

    private val today = LocalDate.of(2026, 12, 10)
    private var nextId = 1

    private fun income(amount: Long, date: LocalDate, account: Long = 1, currency: String = "EGP") =
        entry(CashFlowKind.INCOME, amount, date, "income:1", "Salary", account, currency)

    private fun expense(
        amount: Long,
        date: LocalDate,
        category: String = "expense:food",
        name: String = "Food",
        account: Long = 1,
        currency: String = "EGP",
        excluded: Boolean = false,
    ) = entry(CashFlowKind.EXPENSE, amount, date, category, name, account, currency, excluded)

    private fun entry(
        kind: CashFlowKind,
        amount: Long,
        date: LocalDate,
        categoryKey: String,
        categoryName: String,
        account: Long,
        currency: String,
        excluded: Boolean = false,
    ) = CashFlowEntry(
        id = "${kind.name.lowercase()}:${nextId++}",
        kind = kind,
        amount = amount,
        currencyCode = currency,
        date = date,
        accountId = account,
        accountName = "Account $account",
        categoryKey = categoryKey,
        categoryName = categoryName,
        title = categoryName,
        excludedFromReports = excluded,
    )

    private fun account(
        id: Long,
        opening: Long = 0,
        openedOn: LocalDate = LocalDate.of(2025, 1, 1),
        archivedOn: LocalDate? = null,
        currency: String = "EGP",
    ) = AnalyticsAccount(id, "Account $id", currency, opening, openedOn, archivedOn, 0xFF10B981)

    // Totals and rules

    @Test
    fun totals_separateIncomeAndExpensesAndSkipExcludedEntries() {
        val entries = listOf(
            income(10_000, today),
            expense(2_500, today),
            expense(999_999, today, excluded = true),
            expense(700, today, currency = "USD"),
        )
        val totals = AnalyticsCalculator.totals(entries, "EGP", ReportPeriod.containing(ReportPeriodType.MONTH, today))
        assertEquals(CashFlowTotals(10_000, 2_500), totals)
        assertEquals(7_500, totals.netSavings)
    }

    @Test
    fun totals_includeBothEndsOfThePeriodOnly() {
        val period = ReportPeriod.containing(ReportPeriodType.MONTH, today)
        val entries = listOf(
            expense(1, LocalDate.of(2026, 11, 30)),
            expense(10, LocalDate.of(2026, 12, 1)),
            expense(100, LocalDate.of(2026, 12, 31)),
            expense(1_000, LocalDate.of(2027, 1, 1)),
        )
        assertEquals(110, AnalyticsCalculator.totals(entries, "EGP", period).expenses)
    }

    @Test
    fun sum_throwsInsteadOfOverflowing() {
        assertThrows(ArithmeticException::class.java) { AnalyticsCalculator.sum(listOf(Long.MAX_VALUE, 1)) }
    }

    @Test
    fun savingsRate_isNullWithoutIncomeAndRoundsHalfUp() {
        assertNull(AnalyticsCalculator.savingsRate(CashFlowTotals(0, 500)))
        assertEquals(BigDecimal("33.3"), AnalyticsCalculator.savingsRate(CashFlowTotals(300, 200)))
        assertEquals(BigDecimal("66.7"), AnalyticsCalculator.savingsRate(CashFlowTotals(300, 100)))
        assertEquals(BigDecimal("-50.0"), AnalyticsCalculator.savingsRate(CashFlowTotals(200, 300)))
    }

    @Test
    fun dailyAverage_roundsHalfUpAndHandlesZeroDays() {
        assertEquals(0, AnalyticsCalculator.dailyAverage(1_000, 0))
        assertEquals(334, AnalyticsCalculator.dailyAverage(1_001, 3))
        assertEquals(5, AnalyticsCalculator.dailyAverage(9, 2))
    }

    // Categories

    @Test
    fun expensesByCategory_sortsByAmountAndComputesShares() {
        val entries = listOf(
            expense(3_000, today, "expense:rent", "Rent"),
            expense(500, today, "expense:food", "Food"),
            expense(500, today, "expense:food", "Food"),
            expense(2_000, today, "expense:fun", "Fun"),
            income(9_999, today),
        )
        val result = AnalyticsCalculator.expensesByCategory(entries)
        assertEquals(listOf("Rent", "Fun", "Food"), result.map { it.categoryName })
        assertEquals(listOf(3_000L, 2_000L, 1_000L), result.map { it.amount })
        assertEquals(2, result[2].count)
        assertEquals(listOf("50.0", "33.3", "16.7"), result.map { it.percent.toPlainString() })
    }

    // Periods and historical dates

    @Test
    fun periods_followCalendarBoundariesIncludingLeapYears() {
        val feb = ReportPeriod.containing(ReportPeriodType.MONTH, LocalDate.of(2028, 2, 14))
        assertEquals(LocalDate.of(2028, 2, 29), feb.end)
        assertEquals(LocalDate.of(2028, 1, 31), feb.previous().end)
        assertEquals(LocalDate.of(2028, 3, 31), feb.next().end)

        val q4 = ReportPeriod.containing(ReportPeriodType.QUARTER, today)
        assertEquals(LocalDate.of(2026, 10, 1), q4.start)
        assertEquals(LocalDate.of(2026, 12, 31), q4.end)
        assertEquals(LocalDate.of(2026, 7, 1), q4.previous().start)
        assertEquals(LocalDate.of(2027, 1, 1), q4.next().start)

        val year = ReportPeriod.containing(ReportPeriodType.YEAR, LocalDate.of(2028, 6, 1))
        assertEquals(366, year.lengthInDays)
        assertEquals(365, year.previous().lengthInDays)
    }

    @Test
    fun weeks_startOnTheLocaleFirstDayAndCrossYearBoundaries() {
        // Thursday 1 January 2026.
        val monday = ReportPeriod.containing(ReportPeriodType.WEEK, LocalDate.of(2026, 1, 1))
        assertEquals(LocalDate.of(2025, 12, 29), monday.start)
        assertEquals(LocalDate.of(2026, 1, 4), monday.end)

        val saturday = ReportPeriod.containing(ReportPeriodType.WEEK, LocalDate.of(2026, 1, 1), java.time.DayOfWeek.SATURDAY)
        assertEquals(LocalDate.of(2025, 12, 27), saturday.start)
        assertEquals(LocalDate.of(2026, 1, 2), saturday.end)
        assertEquals(LocalDate.of(2025, 12, 20), saturday.previous().start)
    }

    @Test
    fun customPeriod_previousHasSameLengthAndEndsTheDayBefore() {
        val custom = ReportPeriod.custom(LocalDate.of(2026, 3, 10), LocalDate.of(2026, 3, 1))
        assertEquals(LocalDate.of(2026, 3, 1), custom.start)
        assertEquals(10, custom.lengthInDays)
        val previous = custom.previous()
        assertEquals(LocalDate.of(2026, 2, 19), previous.start)
        assertEquals(LocalDate.of(2026, 2, 28), previous.end)
    }

    @Test
    fun elapsedDays_countsOnlyDaysThatHavePassed() {
        val month = ReportPeriod.containing(ReportPeriodType.MONTH, today)
        assertEquals(10, month.elapsedDays(today))
        assertEquals(31, month.elapsedDays(LocalDate.of(2027, 2, 1)))
        assertEquals(0, month.elapsedDays(LocalDate.of(2026, 11, 30)))
    }

    @Test
    fun bucketRanges_coverThePeriodExactlyWithoutGaps() {
        val month = ReportPeriod.containing(ReportPeriodType.MONTH, today)
        val weeks = AnalyticsCalculator.bucketRanges(month, BucketSize.WEEK)
        assertEquals(LocalDate.of(2026, 12, 1), weeks.first().start)
        assertEquals(LocalDate.of(2026, 12, 6), weeks.first().endInclusive) // Sunday
        assertEquals(LocalDate.of(2026, 12, 28), weeks.last().start)
        assertEquals(LocalDate.of(2026, 12, 31), weeks.last().endInclusive)
        weeks.zipWithNext().forEach { (a, b) -> assertEquals(a.endInclusive.plusDays(1), b.start) }

        val year = ReportPeriod.containing(ReportPeriodType.YEAR, LocalDate.of(2028, 5, 5))
        val months = AnalyticsCalculator.bucketRanges(year, BucketSize.MONTH)
        assertEquals(12, months.size)
        assertEquals(LocalDate.of(2028, 2, 29), months[1].endInclusive)
    }

    @Test
    fun bucketSize_dependsOnPeriodTypeAndCustomLength() {
        assertEquals(BucketSize.DAY, AnalyticsCalculator.bucketSizeFor(ReportPeriod.containing(ReportPeriodType.WEEK, today)))
        assertEquals(BucketSize.WEEK, AnalyticsCalculator.bucketSizeFor(ReportPeriod.containing(ReportPeriodType.MONTH, today)))
        assertEquals(BucketSize.MONTH, AnalyticsCalculator.bucketSizeFor(ReportPeriod.containing(ReportPeriodType.QUARTER, today)))
        assertEquals(BucketSize.MONTH, AnalyticsCalculator.bucketSizeFor(ReportPeriod.containing(ReportPeriodType.YEAR, today)))
        assertEquals(BucketSize.DAY, AnalyticsCalculator.bucketSizeFor(ReportPeriod.custom(today, today.plusDays(13))))
        assertEquals(BucketSize.WEEK, AnalyticsCalculator.bucketSizeFor(ReportPeriod.custom(today, today.plusDays(60))))
        assertEquals(BucketSize.YEAR, AnalyticsCalculator.bucketSizeFor(ReportPeriod.custom(today, today.plusYears(5))))
    }

    @Test
    fun buckets_trackRunningSavings() {
        val quarter = ReportPeriod.containing(ReportPeriodType.QUARTER, today)
        val entries = listOf(
            income(1_000, LocalDate.of(2026, 10, 31)),
            expense(400, LocalDate.of(2026, 10, 1)),
            expense(900, LocalDate.of(2026, 11, 15)),
            income(500, LocalDate.of(2026, 12, 1)),
        )
        val buckets = AnalyticsCalculator.buckets(entries, "EGP", quarter)
        assertEquals(listOf(600L, -900L, 500L), buckets.map { it.totals.netSavings })
        assertEquals(listOf(600L, -300L, 200L), buckets.map { it.cumulativeSavings })
        assertEquals(BigDecimal("60.0"), buckets[0].savingsRate)
        assertNull(buckets[1].savingsRate)
    }

    @Test
    fun trendMonths_extendShortPeriodsAndCapLongOnes() {
        val week = ReportPeriod.containing(ReportPeriodType.WEEK, today)
        assertEquals((5L downTo 0).map { YearMonth.of(2026, 12).minusMonths(it) }, AnalyticsCalculator.trendMonths(week))

        val year = ReportPeriod.containing(ReportPeriodType.YEAR, today)
        val months = AnalyticsCalculator.trendMonths(year)
        assertEquals(12, months.size)
        assertEquals(YearMonth.of(2026, 1), months.first())

        val long = ReportPeriod.custom(LocalDate.of(2010, 1, 1), today)
        assertEquals(AnalyticsCalculator.MAX_TREND_MONTHS, AnalyticsCalculator.trendMonths(long).size)
    }

    @Test
    fun bestSavingMonth_ignoresEmptyMonthsAndPrefersLatestOnTies() {
        val entries = listOf(
            income(1_000, LocalDate.of(2026, 9, 5)),
            income(1_000, LocalDate.of(2026, 11, 5)),
            expense(100, LocalDate.of(2026, 12, 2)),
        )
        val months = AnalyticsCalculator.monthlySummaries(
            entries,
            "EGP",
            AnalyticsCalculator.trendMonths(ReportPeriod.containing(ReportPeriodType.MONTH, today)),
        )
        assertEquals(YearMonth.of(2026, 11), AnalyticsCalculator.bestSavingMonth(months)?.month)
        assertNull(AnalyticsCalculator.bestSavingMonth(months.map { it.copy(totals = CashFlowTotals.ZERO) }))
    }

    // Balances and net worth

    @Test
    fun netWorth_isHistoricalAndCountsTransfersButNotOtherCurrencies() {
        val snapshot = AnalyticsSnapshot(
            accounts = listOf(
                account(1, opening = 10_000, openedOn = LocalDate.of(2026, 1, 1)),
                account(2, opening = 0, openedOn = LocalDate.of(2026, 6, 1)),
                account(3, opening = 50_000, currency = "USD"),
            ),
            entries = listOf(
                income(5_000, LocalDate.of(2026, 3, 1), account = 1),
                expense(2_000, LocalDate.of(2026, 7, 1), account = 2),
                expense(1, LocalDate.of(2026, 7, 2), account = 1, excluded = true),
            ),
            movements = listOf(
                BalanceMovement(1, LocalDate.of(2026, 6, 15), -3_000),
                BalanceMovement(2, LocalDate.of(2026, 6, 15), 3_000),
            ),
        )
        assertEquals(0, AnalyticsCalculator.netWorthOn(snapshot, "EGP", LocalDate.of(2025, 12, 31)))
        assertEquals(10_000, AnalyticsCalculator.netWorthOn(snapshot, "EGP", LocalDate.of(2026, 2, 28)))
        assertEquals(15_000, AnalyticsCalculator.netWorthOn(snapshot, "EGP", LocalDate.of(2026, 6, 15)))
        // Excluded entries still move balances.
        assertEquals(12_999, AnalyticsCalculator.netWorthOn(snapshot, "EGP", today))

        val balances = AnalyticsCalculator.balancesOn(snapshot, "EGP", LocalDate.of(2026, 6, 20))
        assertEquals(12_000L, balances.entries.single { it.key.id == 1L }.value)
        assertEquals(3_000L, balances.entries.single { it.key.id == 2L }.value)
    }

    @Test
    fun netWorth_dropsArchivedAccountsFromTheirArchiveDay() {
        val snapshot = AnalyticsSnapshot(
            accounts = listOf(account(1, opening = 100), account(2, opening = 900, archivedOn = LocalDate.of(2026, 12, 1))),
        )
        assertEquals(1_000, AnalyticsCalculator.netWorthOn(snapshot, "EGP", LocalDate.of(2026, 11, 30)))
        assertEquals(100, AnalyticsCalculator.netWorthOn(snapshot, "EGP", LocalDate.of(2026, 12, 1)))
    }

    @Test
    fun accountDistribution_sharesOnlyPositiveBalances() {
        val snapshot = AnalyticsSnapshot(
            accounts = listOf(account(1, opening = 3_000), account(2, opening = 1_000), account(3, opening = -500)),
        )
        val result = AnalyticsCalculator.accountDistribution(snapshot, "EGP", today)
        assertEquals(listOf(1L, 2L, 3L), result.map { it.accountId })
        assertEquals(listOf("75.0", "25.0", "0.0"), result.map { it.percent.toPlainString() })
    }

    @Test
    fun netWorthChange_comparesMonthStartWithMonthEnd() {
        val snapshot = AnalyticsSnapshot(
            accounts = listOf(account(1, opening = 10_000)),
            entries = listOf(
                income(2_000, LocalDate.of(2026, 11, 30)),
                income(1_000, LocalDate.of(2026, 12, 1)),
                expense(3_000, LocalDate.of(2026, 12, 9)),
            ),
        )
        val change = AnalyticsCalculator.netWorthChange(snapshot, "EGP", YearMonth.of(2026, 12), today)
        assertEquals(12_000, change.startValue)
        assertEquals(10_000, change.endValue)
        assertEquals(-2_000, change.amount)
        assertEquals(BigDecimal("-16.7"), change.percent)
    }

    // Budgets

    @Test
    fun budgetConsumption_usesOnlyThatMonthsSpendingInTheCategory() {
        val snapshot = AnalyticsSnapshot(
            entries = listOf(
                expense(600, LocalDate.of(2026, 12, 3), "expense:food", "Food"),
                expense(700, LocalDate.of(2026, 12, 4), "expense:food", "Food"),
                expense(5_000, LocalDate.of(2026, 11, 30), "expense:food", "Food"),
                expense(100, LocalDate.of(2026, 12, 4), "expense:fun", "Fun"),
            ),
            budgets = listOf(
                BudgetLimit("expense:food", "Food", YearMonth.of(2026, 12), 1_000, "EGP"),
                BudgetLimit("expense:fun", "Fun", YearMonth.of(2026, 12), 400, "EGP"),
                BudgetLimit("expense:food", "Food", YearMonth.of(2026, 11), 1_000, "EGP"),
            ),
        )
        val result = AnalyticsCalculator.budgetConsumption(snapshot, "EGP", YearMonth.of(2026, 12))
        assertEquals(listOf("Food", "Fun"), result.map { it.categoryName })
        assertEquals(1_300, result[0].spent)
        assertTrue(result[0].isOverBudget)
        assertEquals(BigDecimal("130.0"), result[0].percentUsed)
        assertEquals(300, result[1].remaining)
        assertFalse(result[1].isOverBudget)
    }

    // Whole report

    @Test
    fun report_pullsAllMetricsTogether() {
        val snapshot = AnalyticsSnapshot(
            accounts = listOf(account(1, opening = 1_000), account(9, currency = "USD")),
            entries = listOf(
                income(10_000, LocalDate.of(2026, 12, 1)),
                expense(3_000, LocalDate.of(2026, 12, 2), "expense:rent", "Rent"),
                expense(1_000, LocalDate.of(2026, 12, 5), "expense:food", "Food"),
                income(4_000, LocalDate.of(2026, 11, 10)),
                expense(1_000, LocalDate.of(2026, 11, 11)),
                expense(50_000, LocalDate.of(2026, 12, 5), currency = "USD", account = 9),
            ),
        )
        val period = ReportPeriod.containing(ReportPeriodType.MONTH, today)
        val report = AnalyticsCalculator.report(snapshot, period, today)

        assertEquals("EGP", report.currencyCode)
        assertEquals(listOf("EGP", "USD"), report.availableCurrencies)
        assertEquals(today, report.asOf)
        with(report.metrics) {
            assertEquals(10_000, totalIncome)
            assertEquals(4_000, totalExpenses)
            assertEquals(6_000, netSavings)
            assertEquals(BigDecimal("60.0"), savingsRate)
            assertEquals(400, averageDailySpending) // 4,000 over the 10 days so far
            assertEquals("Rent", highestSpendingCategory?.categoryName)
            assertEquals(YearMonth.of(2026, 12), bestSavingMonth?.month)
            assertEquals(1_000 + 3_000 + 6_000L, netWorth)
            assertEquals(6_000, monthlyChange.amount)
            assertEquals(CashFlowTotals(4_000, 1_000), previousTotals)
        }
        assertTrue(report.hasActivity)
        assertEquals(5, report.buckets.size)

        val usd = AnalyticsCalculator.report(snapshot, period, today, requestedCurrency = "USD")
        assertEquals(50_000, usd.metrics.totalExpenses)
        assertEquals(-50_000, usd.metrics.netWorth)
    }

    @Test
    fun report_forPastPeriodReadsBalancesAtItsEnd() {
        val snapshot = AnalyticsSnapshot(
            accounts = listOf(account(1, opening = 0)),
            entries = listOf(income(1_000, LocalDate.of(2025, 6, 1)), income(5_000, LocalDate.of(2026, 1, 1))),
        )
        val lastYear = ReportPeriod.containing(ReportPeriodType.YEAR, LocalDate.of(2025, 3, 3))
        val report = AnalyticsCalculator.report(snapshot, lastYear, today)
        assertEquals(LocalDate.of(2025, 12, 31), report.asOf)
        assertEquals(1_000, report.metrics.netWorth)
        assertEquals(YearMonth.of(2025, 12), report.budgetMonth)
        assertEquals(AnalyticsCalculator.dailyAverage(0, 365), report.metrics.averageDailySpending)
    }

    @Test
    fun report_withoutDataIsEmptyButValid() {
        val report = AnalyticsCalculator.report(AnalyticsSnapshot.EMPTY, ReportPeriod.containing(ReportPeriodType.WEEK, today), today)
        assertEquals("EGP", report.currencyCode)
        assertFalse(report.hasActivity)
        assertNull(report.metrics.savingsRate)
        assertNull(report.metrics.highestSpendingCategory)
        assertNull(report.metrics.bestSavingMonth)
        assertEquals(7, report.buckets.size)
    }
}
