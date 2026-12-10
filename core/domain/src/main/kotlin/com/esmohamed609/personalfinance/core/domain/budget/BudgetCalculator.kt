package com.esmohamed609.personalfinance.core.domain.budget

import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies
import com.esmohamed609.personalfinance.core.model.budget.BudgetAlert
import com.esmohamed609.personalfinance.core.model.budget.BudgetAlertLevel
import com.esmohamed609.personalfinance.core.model.budget.BudgetCategory
import com.esmohamed609.personalfinance.core.model.budget.BudgetMonthOverview
import com.esmohamed609.personalfinance.core.model.budget.BudgetPeriod
import com.esmohamed609.personalfinance.core.model.budget.BudgetPlan
import com.esmohamed609.personalfinance.core.model.budget.BudgetTotals
import com.esmohamed609.personalfinance.core.model.budget.CategoryBudgetStatus
import com.esmohamed609.personalfinance.core.model.budget.CategorySpending
import java.math.BigInteger
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth

/**
 * Pure budget math. Amounts are Long minor units; percentages are computed with exact integer
 * arithmetic, so a threshold is never reached early or late because of floating point.
 */
object BudgetCalculator {

    /**
     * The budget in force for each category in [month]: the latest version whose effective month is
     * not after [month], unless that version is a removal.
     */
    fun plansFor(plans: List<BudgetPlan>, month: YearMonth): Map<Long, BudgetPlan> =
        plans.asSequence()
            .filter { !it.effectiveMonth.isAfter(month) }
            .groupBy { it.categoryId }
            .mapNotNull { (categoryId, versions) ->
                val current = versions.maxBy { it.effectiveMonth }
                if (current.isRemoved) null else categoryId to current
            }
            .toMap()

    /** Spent as a whole percentage of [limit], rounded down. */
    fun percentUsed(spent: Long, limit: Long): Int {
        if (limit <= 0 || spent <= 0) return 0
        val percent = BigInteger.valueOf(spent).multiply(HUNDRED).divide(BigInteger.valueOf(limit))
        return percent.min(BigInteger.valueOf(Int.MAX_VALUE.toLong())).toInt()
    }

    /** The highest threshold that [spent] has reached against [limit], or null below the lowest. */
    fun alertLevel(spent: Long, limit: Long): BudgetAlertLevel? {
        if (limit <= 0) return null
        val scaledSpent = BigInteger.valueOf(spent).multiply(HUNDRED)
        return BudgetAlertLevel.entries.lastOrNull { level ->
            scaledSpent >= BigInteger.valueOf(limit).multiply(BigInteger.valueOf(level.percent.toLong()))
        }
    }

    /** Change from [previous] to [current] in whole percent, rounded half up; null when [previous] is 0. */
    fun changePercent(current: Long, previous: Long): Int? {
        if (previous <= 0) return null
        return (current - previous).toBigDecimal()
            .multiply(100.toBigDecimal())
            .divide(previous.toBigDecimal(), 0, RoundingMode.HALF_UP)
            .toInt()
    }

    /** Builds the dashboard for [month] from raw budgets, categories and both months' spending. */
    fun overview(
        month: YearMonth,
        today: LocalDate,
        plans: List<BudgetPlan>,
        categories: List<BudgetCategory>,
        spending: List<CategorySpending>,
        previousSpending: List<CategorySpending>,
    ): BudgetMonthOverview {
        val period = BudgetPeriod(month)
        val current = plansFor(plans, month)
        val previous = plansFor(plans, month.minusMonths(1))
        val categoriesById = categories.associateBy { it.id }
        val spentBy = spending.groupingBy { it.categoryId to it.currencyCode }
            .fold(0L) { acc, item -> Math.addExact(acc, item.amount) }
        val previousSpentBy = previousSpending.groupingBy { it.categoryId to it.currencyCode }
            .fold(0L) { acc, item -> Math.addExact(acc, item.amount) }

        val items = current.values.mapNotNull { plan ->
            val category = categoriesById[plan.categoryId] ?: return@mapNotNull null
            val key = plan.categoryId to plan.currencyCode
            val spent = spentBy[key] ?: 0L
            val previousSpent = previousSpentBy[key] ?: 0L
            CategoryBudgetStatus(
                category = category,
                plan = plan,
                limit = plan.amount,
                currencyCode = plan.currencyCode,
                spent = spent,
                remaining = Math.subtractExact(plan.amount, spent),
                percentUsed = percentUsed(spent, plan.amount),
                alertLevel = alertLevel(spent, plan.amount),
                previousSpent = previousSpent,
                previousLimit = previous[plan.categoryId]?.takeIf { it.currencyCode == plan.currencyCode }?.amount,
                changeFromPrevious = changePercent(spent, previousSpent),
            )
        }.sortedWith(
            compareByDescending<CategoryBudgetStatus> { it.spent.toBigDecimal().divide(it.limit.toBigDecimal(), 8, RoundingMode.DOWN) }
                .thenBy { it.category.name.lowercase() },
        )

        val totals = items.groupBy { it.currencyCode }
            .map { (code, list) ->
                val limit = list.fold(0L) { acc, it -> Math.addExact(acc, it.limit) }
                val spent = list.fold(0L) { acc, it -> Math.addExact(acc, it.spent) }
                val previousSpent = list.fold(0L) { acc, it -> Math.addExact(acc, it.previousSpent) }
                BudgetTotals(
                    currencyCode = code,
                    limit = limit,
                    spent = spent,
                    remaining = Math.subtractExact(limit, spent),
                    percentUsed = percentUsed(spent, limit),
                    alertLevel = alertLevel(spent, limit),
                    previousSpent = previousSpent,
                    changeFromPrevious = changePercent(spent, previousSpent),
                )
            }
            .sortedWith(
                compareByDescending<BudgetTotals> { it.currencyCode == SupportedCurrencies.DEFAULT }
                    .thenByDescending { it.limit }
                    .thenBy { it.currencyCode },
            )

        val alerts = items.mapNotNull { status ->
            status.alertLevel?.let {
                BudgetAlert(status.category, it, status.percentUsed, status.remaining, status.currencyCode)
            }
        }.sortedWith(compareByDescending<BudgetAlert> { it.level }.thenByDescending { it.percentUsed })

        val available = categories.filter { !it.isArchived && it.id !in current }

        return BudgetMonthOverview(
            period = period,
            today = today,
            items = items,
            totals = totals,
            alerts = alerts,
            availableCategories = available,
        )
    }

    private val HUNDRED: BigInteger = BigInteger.valueOf(100)
}
