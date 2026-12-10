package com.esmohamed609.personalfinance.feature.budgets

import com.esmohamed609.personalfinance.core.domain.budget.BudgetRepository
import com.esmohamed609.personalfinance.core.model.budget.BudgetCategory
import com.esmohamed609.personalfinance.core.model.budget.BudgetPlan
import com.esmohamed609.personalfinance.core.model.budget.CategorySpending
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.YearMonth

/** An expense as the fake stores it: only what budgets read. */
data class FakeExpense(val categoryId: Long, val amount: Long, val date: LocalDate, val currencyCode: String = "EGP")

/** In-memory [BudgetRepository] with the same replace-by-month rule as the database. */
class FakeBudgetRepository(
    categories: List<BudgetCategory> = DefaultCategories,
) : BudgetRepository {
    val plans = MutableStateFlow<List<BudgetPlan>>(emptyList())
    val categories = MutableStateFlow(categories)
    val expenses = MutableStateFlow<List<FakeExpense>>(emptyList())
    private var nextId = 1L

    fun addExpense(categoryId: Long, amount: Long, date: LocalDate, currencyCode: String = "EGP") =
        expenses.update { it + FakeExpense(categoryId, amount, date, currencyCode) }

    override fun observePlans(): Flow<List<BudgetPlan>> = plans

    override fun observeCategories(): Flow<List<BudgetCategory>> = categories

    override fun observeSpending(start: LocalDate, end: LocalDate): Flow<List<CategorySpending>> =
        expenses.map { list ->
            list.filter { !it.date.isBefore(start) && !it.date.isAfter(end) }
                .groupBy { it.categoryId to it.currencyCode }
                .map { (key, items) -> CategorySpending(key.first, key.second, items.sumOf { it.amount }) }
        }

    override suspend fun getCategory(id: Long) = categories.value.firstOrNull { it.id == id }

    override suspend fun getPlans(categoryId: Long) =
        plans.value.filter { it.categoryId == categoryId }.sortedBy { it.effectiveMonth }

    override suspend fun upsertPlan(plan: BudgetPlan): Long {
        val id = if (plan.id == 0L) nextId++ else plan.id.also { nextId = maxOf(nextId, it + 1) }
        plans.update { list ->
            list.filterNot { (it.categoryId == plan.categoryId && it.effectiveMonth == plan.effectiveMonth) || it.id == id } +
                plan.copy(id = id)
        }
        return id
    }

    override suspend fun deletePlan(categoryId: Long, month: YearMonth): Boolean {
        val before = plans.value.size
        plans.update { list -> list.filterNot { it.categoryId == categoryId && it.effectiveMonth == month } }
        return plans.value.size != before
    }

    companion object {
        val Food = BudgetCategory(1, "Food", "FOOD")
        val Transportation = BudgetCategory(2, "Transportation", "TRANSPORTATION")
        val Shopping = BudgetCategory(3, "Shopping", "SHOPPING")
        val Entertainment = BudgetCategory(4, "Entertainment", "ENTERTAINMENT")
        val Gym = BudgetCategory(100, "Gym", null)
        val OldHobby = BudgetCategory(101, "Old hobby", null, isArchived = true)
        val DefaultCategories = listOf(Food, Transportation, Shopping, Entertainment, Gym, OldHobby)
    }
}
