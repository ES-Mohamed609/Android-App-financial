package com.esmohamed609.personalfinance.core.domain.analytics

import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies
import com.esmohamed609.personalfinance.core.model.analytics.AccountBalanceShare
import com.esmohamed609.personalfinance.core.model.analytics.AnalyticsAccount
import com.esmohamed609.personalfinance.core.model.analytics.AnalyticsSnapshot
import com.esmohamed609.personalfinance.core.model.analytics.BucketSize
import com.esmohamed609.personalfinance.core.model.analytics.BudgetConsumption
import com.esmohamed609.personalfinance.core.model.analytics.CashFlowEntry
import com.esmohamed609.personalfinance.core.model.analytics.CashFlowKind
import com.esmohamed609.personalfinance.core.model.analytics.CashFlowTotals
import com.esmohamed609.personalfinance.core.model.analytics.CategoryTotal
import com.esmohamed609.personalfinance.core.model.analytics.FinancialReport
import com.esmohamed609.personalfinance.core.model.analytics.MonthSummary
import com.esmohamed609.personalfinance.core.model.analytics.NetWorthChange
import com.esmohamed609.personalfinance.core.model.analytics.PeriodBucket
import com.esmohamed609.personalfinance.core.model.analytics.ReportMetrics
import com.esmohamed609.personalfinance.core.model.analytics.ReportPeriod
import com.esmohamed609.personalfinance.core.model.analytics.ReportPeriodType
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * Pure report math shared by Reports and the Home dashboard, so every screen shows the same numbers.
 *
 * Rules:
 * - Amounts are Long minor units; sums throw on overflow instead of wrapping.
 * - Only one currency is used at a time. Other currencies are never converted or added.
 * - Entries marked [CashFlowEntry.excludedFromReports] count for balances but not for income or
 *   spending. Transfers are [com.esmohamed609.personalfinance.core.model.analytics.BalanceMovement]s
 *   and never count as income or spending.
 * - Every date is a calendar day in the user's time zone; ranges include both ends.
 * - Percentages are BigDecimal with one decimal, rounded half up.
 */
object AnalyticsCalculator {

    /** Months the monthly trend always shows, so short periods still have context. */
    const val MIN_TREND_MONTHS = 6

    /** Upper bound on months in the trend, so very long custom ranges stay readable. */
    const val MAX_TREND_MONTHS = 36

    // region Basic math

    /** Exact sum that throws instead of wrapping around on overflow. */
    fun sum(amounts: Iterable<Long>): Long = amounts.fold(0L) { acc, value -> Math.addExact(acc, value) }

    /** [part] as a percentage of [whole] with one decimal, rounded half up; null when [whole] <= 0. */
    fun percentOf(part: Long, whole: Long): BigDecimal? {
        if (whole <= 0L) return null
        return BigDecimal.valueOf(part).multiply(BigDecimal(100))
            .divide(BigDecimal.valueOf(whole), 1, RoundingMode.HALF_UP)
    }

    /** Net savings as a share of income; null when there was no income. */
    fun savingsRate(totals: CashFlowTotals): BigDecimal? = percentOf(totals.netSavings, totals.income)

    /** [total] spread over [days], rounded half up to a minor unit; 0 when [days] is 0. */
    fun dailyAverage(total: Long, days: Long): Long {
        if (days <= 0L) return 0L
        return BigDecimal.valueOf(total).divide(BigDecimal.valueOf(days), 0, RoundingMode.HALF_UP).longValueExact()
    }

    // endregion

    // region Currencies

    /**
     * Currencies that have records or accounts: the app's default first, then by how much they are
     * used, then by code.
     */
    fun currencies(snapshot: AnalyticsSnapshot): List<String> {
        val counts = (snapshot.entries.map { it.currencyCode } + snapshot.accounts.map { it.currencyCode })
            .groupingBy { it }
            .eachCount()
        return counts.keys.sortedWith(
            compareByDescending<String> { it == SupportedCurrencies.DEFAULT }
                .thenByDescending { counts.getValue(it) }
                .thenBy { it },
        )
    }

    /** [requested] when it has data, otherwise the first of [currencies], otherwise the default. */
    fun resolveCurrency(snapshot: AnalyticsSnapshot, requested: String?): String {
        val available = currencies(snapshot)
        return requested?.takeIf { it in available } ?: available.firstOrNull() ?: SupportedCurrencies.DEFAULT
    }

    // endregion

    // region Cash flow

    /** Income and spending entries that count for reports, in [currency], dated in [from]..[to]. */
    fun reportable(entries: List<CashFlowEntry>, currency: String, from: LocalDate, to: LocalDate): List<CashFlowEntry> =
        entries.filter {
            !it.excludedFromReports && it.currencyCode == currency && !it.date.isBefore(from) && !it.date.isAfter(to)
        }

    /** Income and expense totals of [entries], which must already be filtered to one currency. */
    fun totals(entries: List<CashFlowEntry>): CashFlowTotals = CashFlowTotals(
        income = sum(entries.filter { it.kind == CashFlowKind.INCOME }.map { it.amount }),
        expenses = sum(entries.filter { it.kind == CashFlowKind.EXPENSE }.map { it.amount }),
    )

    /** Totals in [currency] over [period]. */
    fun totals(entries: List<CashFlowEntry>, currency: String, period: ReportPeriod): CashFlowTotals =
        totals(reportable(entries, currency, period.start, period.end))

    /** Spending per category, largest first, with each category's share of all spending. */
    fun expensesByCategory(entries: List<CashFlowEntry>): List<CategoryTotal> {
        val expenses = entries.filter { it.kind == CashFlowKind.EXPENSE }
        val total = sum(expenses.map { it.amount })
        return expenses.groupBy { it.categoryKey }
            .map { (key, list) ->
                val amount = sum(list.map { it.amount })
                CategoryTotal(
                    categoryKey = key,
                    // The most recent name wins if a category was renamed between records.
                    categoryName = list.maxBy { it.date }.categoryName,
                    amount = amount,
                    count = list.size,
                    percent = percentOf(amount, total) ?: BigDecimal.ZERO.setScale(1),
                )
            }
            .sortedWith(compareByDescending<CategoryTotal> { it.amount }.thenBy { it.categoryName })
    }

    // endregion

    // region Time buckets

    /** Bucket size that keeps a period's charts readable. */
    fun bucketSizeFor(period: ReportPeriod): BucketSize = when (period.type) {
        ReportPeriodType.WEEK -> BucketSize.DAY
        ReportPeriodType.MONTH -> BucketSize.WEEK
        ReportPeriodType.QUARTER, ReportPeriodType.YEAR -> BucketSize.MONTH
        ReportPeriodType.CUSTOM -> when {
            period.lengthInDays <= 14 -> BucketSize.DAY
            period.lengthInDays <= 92 -> BucketSize.WEEK
            period.lengthInDays <= 731 -> BucketSize.MONTH
            else -> BucketSize.YEAR
        }
    }

    /**
     * Consecutive ranges that cover [period] exactly. Weeks start on the period's first day of the
     * week, months and years on the calendar; the first and last range are clipped to the period.
     */
    fun bucketRanges(period: ReportPeriod, size: BucketSize): List<ClosedRange<LocalDate>> {
        val ranges = mutableListOf<ClosedRange<LocalDate>>()
        var cursor = period.start
        while (!cursor.isAfter(period.end)) {
            val naturalEnd = when (size) {
                BucketSize.DAY -> cursor
                BucketSize.WEEK -> cursor.with(TemporalAdjusters.nextOrSame(period.firstDayOfWeek.minus(1)))
                BucketSize.MONTH -> YearMonth.from(cursor).atEndOfMonth()
                BucketSize.YEAR -> cursor.withDayOfYear(cursor.lengthOfYear())
            }
            val end = if (naturalEnd.isAfter(period.end)) period.end else naturalEnd
            ranges += cursor..end
            cursor = end.plusDays(1)
        }
        return ranges
    }

    /** Income, spending and running savings for each bucket of [period]. */
    fun buckets(entries: List<CashFlowEntry>, currency: String, period: ReportPeriod): List<PeriodBucket> {
        val size = bucketSizeFor(period)
        val inPeriod = reportable(entries, currency, period.start, period.end)
        var running = 0L
        return bucketRanges(period, size).map { range ->
            val totals = totals(inPeriod.filter { it.date in range })
            running = Math.addExact(running, totals.netSavings)
            PeriodBucket(
                start = range.start,
                end = range.endInclusive,
                size = size,
                totals = totals,
                cumulativeSavings = running,
                savingsRate = savingsRate(totals),
            )
        }
    }

    /**
     * Calendar months for the trend: every month the period touches, extended back to at least
     * [MIN_TREND_MONTHS] and capped at the last [MAX_TREND_MONTHS].
     */
    fun trendMonths(period: ReportPeriod): List<YearMonth> {
        val last = YearMonth.from(period.end)
        val first = YearMonth.from(period.start)
        val span = ChronoUnit.MONTHS.between(first, last) + 1
        val count = span.coerceIn(MIN_TREND_MONTHS.toLong(), MAX_TREND_MONTHS.toLong())
        return (count - 1 downTo 0).map { last.minusMonths(it) }
    }

    /** Totals of each of [months]. */
    fun monthlySummaries(entries: List<CashFlowEntry>, currency: String, months: List<YearMonth>): List<MonthSummary> {
        if (months.isEmpty()) return emptyList()
        val relevant = reportable(entries, currency, months.first().atDay(1), months.last().atEndOfMonth())
            .groupBy { YearMonth.from(it.date) }
        return months.map { month ->
            val totals = totals(relevant[month].orEmpty())
            MonthSummary(month, totals, savingsRate(totals))
        }
    }

    /** The month with the highest net savings among months with any activity; the latest wins ties. */
    fun bestSavingMonth(months: List<MonthSummary>): MonthSummary? =
        months.filter { it.totals.income > 0 || it.totals.expenses > 0 }
            .maxWithOrNull(compareBy<MonthSummary> { it.totals.netSavings }.thenBy { it.month })

    // endregion

    // region Balances

    /**
     * True when [account] counts on [date]: it was opened by then (or has a record by then) and was
     * not yet archived. Archived accounts leave net worth on their archive day, as on Wallets.
     */
    private fun existsOn(account: AnalyticsAccount, date: LocalDate, firstRecord: LocalDate?): Boolean {
        val since = listOfNotNull(account.openedOn, firstRecord).min()
        val archived = account.archivedOn
        return !since.isAfter(date) && (archived == null || archived.isAfter(date))
    }

    /** Balance of every account in [currency] that exists at the end of [date]. */
    fun balancesOn(snapshot: AnalyticsSnapshot, currency: String, date: LocalDate): Map<AnalyticsAccount, Long> {
        val entriesByAccount = snapshot.entries.groupBy { it.accountId }
        val movementsByAccount = snapshot.movements.groupBy { it.accountId }
        return snapshot.accounts
            .filter { it.currencyCode == currency }
            .mapNotNull { account ->
                val entries = entriesByAccount[account.id].orEmpty()
                val movements = movementsByAccount[account.id].orEmpty()
                val firstRecord = (entries.map { it.date } + movements.map { it.date }).minOrNull()
                if (!existsOn(account, date, firstRecord)) return@mapNotNull null
                val balance = sum(
                    listOf(account.openingBalance) +
                        entries.filter { !it.date.isAfter(date) }.map { it.signedAmount } +
                        movements.filter { !it.date.isAfter(date) }.map { it.amount },
                )
                account to balance
            }
            .toMap()
    }

    /** Sum of every account balance in [currency] at the end of [date]. */
    fun netWorthOn(snapshot: AnalyticsSnapshot, currency: String, date: LocalDate): Long =
        sum(balancesOn(snapshot, currency, date).values)

    /** Net-worth change from the day before [month] began to [endDay] (the month end, or today). */
    fun netWorthChange(snapshot: AnalyticsSnapshot, currency: String, month: YearMonth, endDay: LocalDate): NetWorthChange =
        NetWorthChange(
            month = month,
            startValue = netWorthOn(snapshot, currency, month.atDay(1).minusDays(1)),
            endValue = netWorthOn(snapshot, currency, endDay),
        )

    /** Each account's balance on [date] and its share of the positive balances, largest first. */
    fun accountDistribution(snapshot: AnalyticsSnapshot, currency: String, date: LocalDate): List<AccountBalanceShare> {
        val balances = balancesOn(snapshot, currency, date)
        val positiveTotal = sum(balances.values.filter { it > 0 })
        return balances
            .map { (account, balance) ->
                AccountBalanceShare(
                    accountId = account.id,
                    name = account.name,
                    colorArgb = account.colorArgb,
                    balance = balance,
                    percent = if (balance > 0) percentOf(balance, positiveTotal)!! else BigDecimal.ZERO.setScale(1),
                )
            }
            .sortedWith(compareByDescending<AccountBalanceShare> { it.balance }.thenBy { it.name })
    }

    // endregion

    // region Budgets

    /** Spending against each budget of [month] in [currency], most used first. */
    fun budgetConsumption(snapshot: AnalyticsSnapshot, currency: String, month: YearMonth): List<BudgetConsumption> {
        val spentByCategory = reportable(snapshot.entries, currency, month.atDay(1), month.atEndOfMonth())
            .filter { it.kind == CashFlowKind.EXPENSE }
            .groupBy { it.categoryKey }
            .mapValues { (_, list) -> sum(list.map { it.amount }) }
        return snapshot.budgets
            .filter { it.month == month && it.currencyCode == currency && it.limit > 0 }
            .map { budget ->
                val spent = spentByCategory[budget.categoryKey] ?: 0L
                BudgetConsumption(
                    categoryKey = budget.categoryKey,
                    categoryName = budget.categoryName,
                    limit = budget.limit,
                    spent = spent,
                    percentUsed = percentOf(spent, budget.limit)!!,
                )
            }
            .sortedWith(compareByDescending<BudgetConsumption> { it.percentUsed }.thenBy { it.categoryName })
    }

    // endregion

    /** The whole report for [period] as of [today], in [requestedCurrency] when it has data. */
    fun report(
        snapshot: AnalyticsSnapshot,
        period: ReportPeriod,
        today: LocalDate,
        requestedCurrency: String? = null,
    ): FinancialReport {
        val currency = resolveCurrency(snapshot, requestedCurrency)
        val previous = period.previous()
        // Balances are read at the period end, or today while the period is still running.
        val asOf = if (today.isBefore(period.end)) today else period.end

        val inPeriod = reportable(snapshot.entries, currency, period.start, period.end)
        val totals = totals(inPeriod)
        val byCategory = expensesByCategory(inPeriod)
        val trend = monthlySummaries(snapshot.entries, currency, trendMonths(period))
        val lastMonth = YearMonth.from(period.end)
        val changeEnd = minOf(asOf.coerceAtLeast(lastMonth.atDay(1).minusDays(1)), lastMonth.atEndOfMonth())

        val budgetMonth = YearMonth.from(asOf.coerceAtLeast(period.start))

        val metrics = ReportMetrics(
            totalIncome = totals.income,
            totalExpenses = totals.expenses,
            netSavings = totals.netSavings,
            savingsRate = savingsRate(totals),
            averageDailySpending = dailyAverage(totals.expenses, period.elapsedDays(today)),
            highestSpendingCategory = byCategory.firstOrNull(),
            bestSavingMonth = bestSavingMonth(trend),
            monthlyChange = netWorthChange(snapshot, currency, lastMonth, changeEnd),
            netWorth = netWorthOn(snapshot, currency, asOf),
            previousTotals = totals(snapshot.entries, currency, previous),
        )

        return FinancialReport(
            period = period,
            previousPeriod = previous,
            currencyCode = currency,
            availableCurrencies = currencies(snapshot),
            asOf = asOf,
            metrics = metrics,
            buckets = buckets(snapshot.entries, currency, period),
            expenseByCategory = byCategory,
            monthlyTrend = trend,
            accountBalances = accountDistribution(snapshot, currency, asOf),
            budgetMonth = budgetMonth,
            budgets = budgetConsumption(snapshot, currency, budgetMonth),
            hasActivity = inPeriod.isNotEmpty(),
        )
    }
}
