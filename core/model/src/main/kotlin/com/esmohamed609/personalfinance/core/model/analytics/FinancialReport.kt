package com.esmohamed609.personalfinance.core.model.analytics

import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

/** Income, spending and savings over one range of days, in one currency. */
data class CashFlowTotals(
    val income: Long,
    val expenses: Long,
) {
    /** Income minus expenses; negative when more was spent than earned. */
    val netSavings: Long get() = Math.subtractExact(income, expenses)

    companion object {
        val ZERO = CashFlowTotals(0, 0)
    }
}

/** One slice of a chart's time axis, such as a day, a week or a month. */
data class PeriodBucket(
    val start: LocalDate,
    val end: LocalDate,
    val size: BucketSize,
    val totals: CashFlowTotals,
    /** Net savings from the start of the report up to the end of this bucket. */
    val cumulativeSavings: Long,
    /** Net savings as a share of income, in percent with one decimal; null without income. */
    val savingsRate: BigDecimal?,
)

/** One calendar month's figures. */
data class MonthSummary(
    val month: YearMonth,
    val totals: CashFlowTotals,
    val savingsRate: BigDecimal?,
)

/** Spending in one category. */
data class CategoryTotal(
    val categoryKey: String,
    val categoryName: String,
    val amount: Long,
    val count: Int,
    /** 0..100, one decimal, rounded half up. */
    val percent: BigDecimal,
)

/** One account's balance at the end of the report. */
data class AccountBalanceShare(
    val accountId: Long,
    val name: String,
    val colorArgb: Long,
    val balance: Long,
    /** Share of the sum of positive balances, one decimal; 0 for zero or negative balances. */
    val percent: BigDecimal,
)

/** How much of one budget was spent. */
data class BudgetConsumption(
    val categoryKey: String,
    val categoryName: String,
    val limit: Long,
    val spent: Long,
    /** spent / limit in percent with one decimal; can pass 100. */
    val percentUsed: BigDecimal,
) {
    val remaining: Long get() = limit - spent
    val isOverBudget: Boolean get() = spent > limit
}

/** Change in net worth over one calendar month. */
data class NetWorthChange(
    val month: YearMonth,
    val startValue: Long,
    val endValue: Long,
) {
    val amount: Long get() = endValue - startValue

    /** Relative change in percent with one decimal; null when the month started at zero or below. */
    val percent: BigDecimal?
        get() = if (startValue <= 0) {
            null
        } else {
            BigDecimal.valueOf(amount).multiply(BigDecimal(100))
                .divide(BigDecimal.valueOf(startValue), 1, java.math.RoundingMode.HALF_UP)
        }
}

/** The headline figures of a report. */
data class ReportMetrics(
    val totalIncome: Long,
    val totalExpenses: Long,
    val netSavings: Long,
    /** Net savings over income in percent, one decimal; null when there was no income. */
    val savingsRate: BigDecimal?,
    /** Spending divided by the days of the period that have passed. */
    val averageDailySpending: Long,
    val highestSpendingCategory: CategoryTotal?,
    /** The month with the highest net savings among [FinancialReport.monthlyTrend]; null without data. */
    val bestSavingMonth: MonthSummary?,
    /** Net-worth change over the report's last month. */
    val monthlyChange: NetWorthChange,
    /** Sum of account balances at the end of the report (or today, if the report ends later). */
    val netWorth: Long,
    /** The same totals for the period just before, for comparison. */
    val previousTotals: CashFlowTotals,
)

/** Everything the Reports screen shows for one period and one currency. */
data class FinancialReport(
    val period: ReportPeriod,
    val previousPeriod: ReportPeriod,
    /** Currency of every figure. Amounts in other currencies are never converted or added. */
    val currencyCode: String,
    /** Every currency that has records or accounts, the default first. */
    val availableCurrencies: List<String>,
    /** The day balances are measured at: the period end, or today when the period is still running. */
    val asOf: LocalDate,
    val metrics: ReportMetrics,
    val buckets: List<PeriodBucket>,
    val expenseByCategory: List<CategoryTotal>,
    val monthlyTrend: List<MonthSummary>,
    val accountBalances: List<AccountBalanceShare>,
    val budgetMonth: YearMonth,
    val budgets: List<BudgetConsumption>,
    /** True when the period has at least one income or expense in this currency. */
    val hasActivity: Boolean,
)
