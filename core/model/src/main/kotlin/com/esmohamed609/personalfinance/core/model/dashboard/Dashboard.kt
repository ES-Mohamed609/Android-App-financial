package com.esmohamed609.personalfinance.core.model.dashboard

import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.income.CurrencyAmount
import com.esmohamed609.personalfinance.core.model.income.DateRange
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/** The time window the dashboard summarizes. */
sealed interface DashboardPeriod {
    /** One calendar month. */
    data class Month(val month: YearMonth) : DashboardPeriod

    /** An explicit inclusive range of days chosen by the user. */
    data class Custom(val start: LocalDate, val end: LocalDate) : DashboardPeriod {
        init {
            require(!start.isAfter(end)) { "start must not be after end" }
        }
    }

    val range: DateRange
        get() = when (this) {
            is Month -> DateRange.month(month)
            is Custom -> DateRange(start, end)
        }

    /** The period of the same length right before this one, for comparisons. */
    fun previous(): DashboardPeriod = when (this) {
        is Month -> Month(month.minusMonths(1))
        is Custom -> {
            val days = java.time.temporal.ChronoUnit.DAYS.between(start, end) + 1
            Custom(start.minusDays(days), start.minusDays(1))
        }
    }
}

/** What kind of movement a [DashboardEntry] is. Transfers are never income or expense. */
enum class DashboardEntryKind { INCOME, EXPENSE, TRANSFER }

/**
 * One money movement as the dashboard shows it, whatever feature recorded it.
 *
 * @property key unique across kinds, e.g. "income:12", so lists can key on it.
 * @property amount positive, in minor units of [currencyCode]. The sign comes from [kind].
 * @property category the income source or expense category, or the transfer route.
 */
data class DashboardEntry(
    val key: String,
    val kind: DashboardEntryKind,
    val amount: Long,
    val currencyCode: String,
    val date: LocalDate,
    val title: String,
    val category: String,
    val accountName: String,
    val createdAt: Instant,
)

/** Spending against one budget in the selected month. */
data class BudgetUsage(
    val name: String,
    val spent: Long,
    val limit: Long,
    val currencyCode: String,
)

/** Progress of one savings goal. */
data class GoalProgress(
    val key: String,
    val name: String,
    val saved: Long,
    val target: Long,
    val currencyCode: String,
    val targetDate: LocalDate?,
)

/** Income and expense of one chart bucket (a day, or a month for long ranges). */
data class CashFlowPoint(
    val start: LocalDate,
    val income: Long,
    val expense: Long,
)

/** How long each [CashFlowPoint] covers. */
enum class CashFlowBucket { DAY, MONTH }

/**
 * Everything the Home dashboard shows, for one [period] and one [currencyCode].
 *
 * Currencies are never added together: every figure is in [currencyCode], the currency of most
 * active accounts. Balances in other currencies are listed in [otherBalances].
 *
 * @property totalBalance sum of the active accounts' current balances. Savings accounts are part
 * of it once; they are never added again on top.
 * @property totalSavings the part of [totalBalance] held in savings accounts.
 * @property netSavings income minus expenses in the period. Transfers are excluded.
 * @property savingsRate [netSavings] as a whole percentage of income, rounded half up; null when
 * there is no income to compare against.
 * @property budgetUsage overall spending vs. limit, null when no budget applies.
 */
data class DashboardSummary(
    val period: DashboardPeriod,
    val currencyCode: String,
    val totalBalance: Long,
    val otherBalances: List<CurrencyAmount>,
    val totalSavings: Long,
    val income: Long,
    val expenses: Long,
    val netSavings: Long,
    val savingsRate: Int?,
    val incomeChange: Int?,
    val expenseChange: Int?,
    val cashFlow: List<CashFlowPoint>,
    val cashFlowBucket: CashFlowBucket,
    val budgets: List<BudgetUsage>,
    val budgetUsage: BudgetUsage?,
    val recent: List<DashboardEntry>,
    val accounts: List<AccountWithBalance>,
    val goals: List<GoalProgress>,
) {
    val hasAccounts: Boolean get() = accounts.isNotEmpty()
}
