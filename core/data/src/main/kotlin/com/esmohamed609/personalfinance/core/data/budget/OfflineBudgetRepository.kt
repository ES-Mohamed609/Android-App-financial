package com.esmohamed609.personalfinance.core.data.budget

import com.esmohamed609.personalfinance.core.database.budget.BudgetDao
import com.esmohamed609.personalfinance.core.database.budget.BudgetEntity
import com.esmohamed609.personalfinance.core.database.expense.ExpenseCategoryEntity
import com.esmohamed609.personalfinance.core.domain.budget.BudgetRepository
import com.esmohamed609.personalfinance.core.model.budget.BudgetCategory
import com.esmohamed609.personalfinance.core.model.budget.BudgetPlan
import com.esmohamed609.personalfinance.core.model.budget.CategorySpending
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/** [BudgetRepository] backed by Room. Spending is read straight from the `expenses` table. */
class OfflineBudgetRepository(private val dao: BudgetDao) : BudgetRepository {

    override fun observePlans(): Flow<List<BudgetPlan>> =
        dao.observeBudgets().map { rows -> rows.map(BudgetEntity::toModel) }

    override fun observeCategories(): Flow<List<BudgetCategory>> =
        dao.observeCategories().map { rows -> rows.map(ExpenseCategoryEntity::toBudgetCategory) }

    override fun observeSpending(start: LocalDate, end: LocalDate): Flow<List<CategorySpending>> =
        dao.observeSpending(start.toEpochDay(), end.toEpochDay()).map { rows ->
            rows.map { CategorySpending(it.categoryId, it.currencyCode, it.total) }
        }

    override suspend fun getCategory(id: Long): BudgetCategory? = dao.getCategory(id)?.toBudgetCategory()

    override suspend fun getPlans(categoryId: Long): List<BudgetPlan> = dao.getBudgets(categoryId).map { it.toModel() }

    override suspend fun upsertPlan(plan: BudgetPlan): Long = dao.upsert(plan.toEntity())

    override suspend fun deletePlan(categoryId: Long, month: YearMonth): Boolean =
        dao.delete(categoryId, month.toStorage()) > 0
}

internal fun YearMonth.toStorage(): Int = year * 100 + monthValue

internal fun monthFromStorage(value: Int): YearMonth = YearMonth.of(value / 100, value % 100)

private fun BudgetEntity.toModel() = BudgetPlan(
    id = id,
    categoryId = categoryId,
    effectiveMonth = monthFromStorage(effectiveMonth),
    amount = amount,
    currencyCode = currencyCode,
    isRemoved = isRemoved,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
)

private fun BudgetPlan.toEntity() = BudgetEntity(
    id = id,
    categoryId = categoryId,
    effectiveMonth = effectiveMonth.toStorage(),
    amount = amount,
    currencyCode = currencyCode,
    isRemoved = isRemoved,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
)

private fun ExpenseCategoryEntity.toBudgetCategory() = BudgetCategory(
    id = id,
    name = name,
    defaultKey = defaultKey,
    isArchived = isArchived,
)
