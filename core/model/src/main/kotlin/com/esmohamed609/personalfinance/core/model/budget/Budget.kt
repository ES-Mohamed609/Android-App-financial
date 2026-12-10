package com.esmohamed609.personalfinance.core.model.budget

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/**
 * One version of a category's monthly spending limit.
 *
 * A budget applies from [effectiveMonth] to every later month until the next version for the same
 * category. Editing or removing a budget writes a new version for the current month, so earlier
 * months keep the limit they really had and the previous month comparison stays honest.
 *
 * @property amount the monthly limit in minor units of [currencyCode]; ignored when [isRemoved].
 * @property isRemoved marks "no budget from [effectiveMonth] on" while keeping older versions.
 */
data class BudgetPlan(
    val id: Long,
    val categoryId: Long,
    val effectiveMonth: YearMonth,
    val amount: Long,
    val currencyCode: String,
    val isRemoved: Boolean = false,
    val createdAt: Instant,
    val updatedAt: Instant,
)

/** An expense category as budgets see it. Custom categories have no [defaultKey]. */
data class BudgetCategory(
    val id: Long,
    val name: String,
    /** Storage key of a built-in expense category, such as "FOOD"; null for custom categories. */
    val defaultKey: String?,
    val isArchived: Boolean = false,
) {
    val isCustom: Boolean get() = defaultKey == null
}

/** Total expenses of one category in one currency over a period. */
data class CategorySpending(
    val categoryId: Long,
    val currencyCode: String,
    val amount: Long,
)

/**
 * Spending thresholds that raise an in-app alert, lowest first. A threshold is reached when spending
 * is at least that share of the limit, compared exactly in minor units.
 */
enum class BudgetAlertLevel(val percent: Int) {
    HALF(50),
    THREE_QUARTERS(75),
    NINETY(90),
    EXCEEDED(100),
    ;

    companion object {
        val thresholds: List<Int> = entries.map { it.percent }
    }
}

/** A calendar month as an inclusive range of days. */
data class BudgetPeriod(val month: YearMonth) {
    val start: LocalDate get() = month.atDay(1)
    val end: LocalDate get() = month.atEndOfMonth()
    val previous: BudgetPeriod get() = BudgetPeriod(month.minusMonths(1))

    operator fun contains(date: LocalDate): Boolean = !date.isBefore(start) && !date.isAfter(end)

    companion object {
        fun of(date: LocalDate) = BudgetPeriod(YearMonth.from(date))
    }
}

/** How one category's budget is doing in a month. */
data class CategoryBudgetStatus(
    val category: BudgetCategory,
    val plan: BudgetPlan,
    val limit: Long,
    val currencyCode: String,
    val spent: Long,
    /** Limit minus spent; negative once the budget is exceeded. */
    val remaining: Long,
    /** Spent as a whole percentage of the limit, rounded down so 100 only shows once reached. */
    val percentUsed: Int,
    /** The highest threshold reached, or null below 50%. */
    val alertLevel: BudgetAlertLevel?,
    /** Spending in the same category and currency during the previous calendar month. */
    val previousSpent: Long,
    /** The limit that applied to the previous month, or null when there was none. */
    val previousLimit: Long?,
    /** Change of [spent] against [previousSpent] in whole percent; null when last month was zero. */
    val changeFromPrevious: Int?,
) {
    /** Fraction of the limit used, for progress bars; can go above 1. */
    val progress: Float get() = if (limit <= 0) 0f else (spent.toDouble() / limit).toFloat()
    val isExceeded: Boolean get() = alertLevel == BudgetAlertLevel.EXCEEDED
}

/** All budgets of one currency added together. */
data class BudgetTotals(
    val currencyCode: String,
    val limit: Long,
    val spent: Long,
    val remaining: Long,
    val percentUsed: Int,
    val alertLevel: BudgetAlertLevel?,
    /** Spending of the same categories last month. */
    val previousSpent: Long,
    val changeFromPrevious: Int?,
) {
    val progress: Float get() = if (limit <= 0) 0f else (spent.toDouble() / limit).toFloat()
}

/** A category whose spending has reached a threshold this month. */
data class BudgetAlert(
    val category: BudgetCategory,
    val level: BudgetAlertLevel,
    val percentUsed: Int,
    val remaining: Long,
    val currencyCode: String,
)

/** Everything the budget dashboard shows for one month. */
data class BudgetMonthOverview(
    val period: BudgetPeriod,
    val today: LocalDate,
    /** Budgets in this month, highest usage first. */
    val items: List<CategoryBudgetStatus>,
    /** One entry per currency, the default currency first. */
    val totals: List<BudgetTotals>,
    /** Reached thresholds, most severe first. */
    val alerts: List<BudgetAlert>,
    /** Active categories without a budget this month, which a new budget can use. */
    val availableCategories: List<BudgetCategory>,
) {
    val month: YearMonth get() = period.month
    val isCurrentMonth: Boolean get() = today in period

    /** Budgets can only be changed for the current month; past months are history. */
    val isEditable: Boolean get() = isCurrentMonth
    val daysLeft: Int get() = if (isCurrentMonth) period.end.dayOfMonth - today.dayOfMonth + 1 else 0
}
