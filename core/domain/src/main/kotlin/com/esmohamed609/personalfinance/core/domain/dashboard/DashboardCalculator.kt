package com.esmohamed609.personalfinance.core.domain.dashboard

import com.esmohamed609.personalfinance.core.domain.income.IncomeCalculator
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.account.AccountsOverview
import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies
import com.esmohamed609.personalfinance.core.model.dashboard.BudgetUsage
import com.esmohamed609.personalfinance.core.model.dashboard.CashFlowBucket
import com.esmohamed609.personalfinance.core.model.dashboard.CashFlowPoint
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardEntry
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardEntryKind
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardPeriod
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardSummary
import com.esmohamed609.personalfinance.core.model.dashboard.GoalProgress
import com.esmohamed609.personalfinance.core.model.income.CurrencyAmount
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * Pure dashboard math. All sums are exact Long minor units (overflow-checked through
 * [IncomeCalculator.sum]); percentages use BigDecimal half-up rounding. Currencies are never mixed.
 *
 * Rules (see docs/financial-rules.md on the transfers branch):
 * - Total balance is the sum of active account balances; transfers between accounts change nothing.
 * - Savings accounts are part of the total balance once; total savings is that part, never added on top.
 * - Income and expenses come only from income and expense records. Transfers, including savings
 *   deposits and withdrawals, are neither.
 * - Savings rate = (income − expenses) / income, null when income is zero.
 */
object DashboardCalculator {

    /** Ranges up to this many days are charted per day, longer ones per month. */
    const val MAX_DAILY_BUCKETS = 92

    /** How many entries Recent Transactions shows. */
    const val RECENT_LIMIT = 5

    /** The currency every figure is shown in: the one the account totals list first. */
    fun primaryCurrency(overview: AccountsOverview): String =
        overview.totals.firstOrNull()?.currencyCode ?: SupportedCurrencies.DEFAULT

    /** Account types whose balance counts as savings. */
    fun isSavingsAccount(type: AccountType): Boolean = type == AccountType.SAVINGS_ACCOUNT

    fun summarize(
        period: DashboardPeriod,
        overview: AccountsOverview,
        entries: List<DashboardEntry>,
        budgets: List<BudgetUsage> = emptyList(),
        goals: List<GoalProgress> = emptyList(),
    ): DashboardSummary {
        val currency = primaryCurrency(overview)
        val range = period.range
        val inPeriod = entries.filter { it.date in range }
        val previousRange = period.previous().range
        val inPrevious = entries.filter { it.date in previousRange }

        val income = total(inPeriod, DashboardEntryKind.INCOME, currency)
        val expenses = total(inPeriod, DashboardEntryKind.EXPENSE, currency)
        val net = Math.subtractExact(income, expenses)

        val active = overview.activeAccounts
        // Savings goal funds aren't listed in the overview but are part of the balance, once.
        val totalBalance = overview.wealthIn(currency)
        val totalSavings = IncomeCalculator.sum(
            active.filter { it.account.currencyCode == currency && isSavingsAccount(it.account.type) }
                .map { it.currentBalance } + overview.savingsFundIn(currency),
        )
        val (bucket, points) = cashFlow(period, inPeriod.filter { it.currencyCode == currency })
        val primaryBudgets = budgets.filter { it.currencyCode == currency }

        return DashboardSummary(
            period = period,
            currencyCode = currency,
            totalBalance = totalBalance,
            otherBalances = (overview.totals + overview.savingsFundTotals).map { it.currencyCode }.distinct()
                .filter { it != currency }
                .map { CurrencyAmount(it, overview.wealthIn(it)) },
            totalSavings = totalSavings,
            income = income,
            expenses = expenses,
            netSavings = net,
            savingsRate = savingsRate(income, expenses),
            incomeChange = IncomeCalculator.changePercent(income, total(inPrevious, DashboardEntryKind.INCOME, currency)),
            expenseChange = IncomeCalculator.changePercent(expenses, total(inPrevious, DashboardEntryKind.EXPENSE, currency)),
            cashFlow = points,
            cashFlowBucket = bucket,
            budgets = budgets.sortedByDescending { usageFraction(it) },
            budgetUsage = if (primaryBudgets.isEmpty()) {
                null
            } else {
                BudgetUsage(
                    name = "",
                    spent = IncomeCalculator.sum(primaryBudgets.map { it.spent }),
                    limit = IncomeCalculator.sum(primaryBudgets.map { it.limit }),
                    currencyCode = currency,
                )
            },
            recent = inPeriod
                .sortedWith(compareByDescending<DashboardEntry> { it.date }.thenByDescending { it.createdAt })
                .take(RECENT_LIMIT),
            accounts = active,
            goals = goals,
        )
    }

    fun total(entries: List<DashboardEntry>, kind: DashboardEntryKind, currency: String): Long =
        IncomeCalculator.sum(entries.filter { it.kind == kind && it.currencyCode == currency }.map { it.amount })

    /** (income − expenses) / income as a whole percent, half up; null without income. */
    fun savingsRate(income: Long, expenses: Long): Int? =
        if (income <= 0L) null else IncomeCalculator.percent(Math.subtractExact(income, expenses), income)

    /** spent / limit, 0 for a zero limit. Used only for ordering and bar lengths. */
    fun usageFraction(usage: BudgetUsage): Float =
        if (usage.limit <= 0L) 0f else (usage.spent.toDouble() / usage.limit.toDouble()).toFloat()

    /** Income and expense per day (or per month for long ranges), covering the whole period. */
    fun cashFlow(period: DashboardPeriod, entries: List<DashboardEntry>): Pair<CashFlowBucket, List<CashFlowPoint>> {
        val range = period.range
        val start: LocalDate = range.start!!
        val end: LocalDate = range.end!!
        val days = ChronoUnit.DAYS.between(start, end) + 1
        return if (days <= MAX_DAILY_BUCKETS) {
            val byDay = entries.groupBy { it.date }
            CashFlowBucket.DAY to (0 until days).map { offset ->
                val day = start.plusDays(offset)
                val list = byDay[day].orEmpty()
                CashFlowPoint(day, sumOf(list, DashboardEntryKind.INCOME), sumOf(list, DashboardEntryKind.EXPENSE))
            }
        } else {
            val byMonth = entries.groupBy { YearMonth.from(it.date) }
            val first = YearMonth.from(start)
            val months = ChronoUnit.MONTHS.between(first, YearMonth.from(end)) + 1
            CashFlowBucket.MONTH to (0 until months).map { offset ->
                val month = first.plusMonths(offset)
                val list = byMonth[month].orEmpty()
                CashFlowPoint(
                    month.atDay(1),
                    sumOf(list, DashboardEntryKind.INCOME),
                    sumOf(list, DashboardEntryKind.EXPENSE),
                )
            }
        }
    }

    private fun sumOf(list: List<DashboardEntry>, kind: DashboardEntryKind): Long =
        IncomeCalculator.sum(list.filter { it.kind == kind }.map { it.amount })
}
