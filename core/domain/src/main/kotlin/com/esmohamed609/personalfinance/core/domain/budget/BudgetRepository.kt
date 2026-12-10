package com.esmohamed609.personalfinance.core.domain.budget

import com.esmohamed609.personalfinance.core.model.budget.BudgetCategory
import com.esmohamed609.personalfinance.core.model.budget.BudgetPlan
import com.esmohamed609.personalfinance.core.model.budget.CategorySpending
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.YearMonth

/** Local source of truth for budgets and the expense totals they are measured against. */
interface BudgetRepository {
    /** Every budget version of every category. */
    fun observePlans(): Flow<List<BudgetPlan>>

    /** Every expense category, archived included: built-in ones first, then custom ones. */
    fun observeCategories(): Flow<List<BudgetCategory>>

    /**
     * Expense totals per category and currency for dates in [start]..[end], both inclusive.
     * Only real expenses count: transfers and savings movements are never expenses.
     */
    fun observeSpending(start: LocalDate, end: LocalDate): Flow<List<CategorySpending>>

    suspend fun getCategory(id: Long): BudgetCategory?

    /** Every version of one category's budget, oldest month first. */
    suspend fun getPlans(categoryId: Long): List<BudgetPlan>

    /**
     * Stores [plan], replacing any version for the same category and month. An id of 0 gets a new
     * id; any other id is kept, which lets Undo restore the exact row.
     */
    suspend fun upsertPlan(plan: BudgetPlan): Long

    /** Deletes the version of [categoryId] for [month]; false when there was none. */
    suspend fun deletePlan(categoryId: Long, month: YearMonth): Boolean
}
