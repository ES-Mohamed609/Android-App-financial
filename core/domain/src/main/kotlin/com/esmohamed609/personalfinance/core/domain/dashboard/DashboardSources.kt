package com.esmohamed609.personalfinance.core.domain.dashboard

import com.esmohamed609.personalfinance.core.domain.expense.ExpenseRepository
import com.esmohamed609.personalfinance.core.domain.income.IncomeRepository
import com.esmohamed609.personalfinance.core.model.dashboard.BudgetUsage
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardEntry
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardEntryKind
import com.esmohamed609.personalfinance.core.model.dashboard.GoalProgress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.YearMonth

/*
 * Extension points for the Home dashboard. Each feature that records money movements registers a
 * [DashboardEntrySource] in AppContainer; budgets and savings goals plug in through their own
 * source. The dashboard never re-implements a feature's rules: a source only maps the feature's
 * own records into dashboard types.
 */

/** Every movement one feature has recorded, as dashboard entries. */
fun interface DashboardEntrySource {
    fun observeEntries(): Flow<List<DashboardEntry>>
}

/** Budget spending for one calendar month. */
fun interface BudgetUsageSource {
    fun observeUsage(month: YearMonth): Flow<List<BudgetUsage>>

    companion object {
        /** Used until budgets exist. */
        val None = BudgetUsageSource { flowOf(emptyList()) }
    }
}

/** Progress of the user's active savings goals. */
fun interface SavingsGoalsSource {
    fun observeGoals(): Flow<List<GoalProgress>>

    companion object {
        /** Used until savings goals exist. */
        val None = SavingsGoalsSource { flowOf(emptyList()) }
    }
}

/** Income records as dashboard entries. */
class IncomeDashboardSource(private val repository: IncomeRepository) : DashboardEntrySource {
    override fun observeEntries(): Flow<List<DashboardEntry>> =
        repository.observeIncomeDetails().map { list ->
            list.map { details ->
                val income = details.income
                DashboardEntry(
                    key = "income:${income.id}",
                    kind = DashboardEntryKind.INCOME,
                    amount = income.amount,
                    currencyCode = income.currencyCode,
                    date = income.date,
                    title = income.description.ifBlank { details.category.name },
                    category = details.category.name,
                    accountName = details.accountName,
                    createdAt = income.createdAt,
                )
            }
        }
}

/** Expenses for the dashboard: every row is real spending. */
class ExpenseDashboardSource(private val repository: ExpenseRepository) : DashboardEntrySource {
    override fun observeEntries(): Flow<List<DashboardEntry>> =
        repository.observeExpenseDetails().map { list ->
            list.map { details ->
                val expense = details.expense
                DashboardEntry(
                    key = "expense:${expense.id}",
                    kind = DashboardEntryKind.EXPENSE,
                    amount = expense.amount,
                    currencyCode = expense.currencyCode,
                    date = expense.date,
                    title = expense.description.ifBlank { details.category.name },
                    category = details.category.name,
                    accountName = details.accountName,
                    createdAt = expense.createdAt,
                )
            }
        }
}
