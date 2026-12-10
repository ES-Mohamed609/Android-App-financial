package com.esmohamed609.personalfinance.core.data.expense

import android.database.sqlite.SQLiteConstraintException
import com.esmohamed609.personalfinance.core.database.expense.ExpenseCategoryDao
import com.esmohamed609.personalfinance.core.database.expense.ExpenseCategoryEntity
import com.esmohamed609.personalfinance.core.database.expense.ExpenseDao
import com.esmohamed609.personalfinance.core.database.expense.ExpenseDetailsRow
import com.esmohamed609.personalfinance.core.database.expense.ExpenseEntity
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseRepository
import com.esmohamed609.personalfinance.core.model.expense.DefaultExpenseCategory
import com.esmohamed609.personalfinance.core.model.expense.Expense
import com.esmohamed609.personalfinance.core.model.expense.ExpenseCategory
import com.esmohamed609.personalfinance.core.model.expense.ExpenseDetails
import com.esmohamed609.personalfinance.core.model.expense.Necessity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate

/** [ExpenseRepository] backed by Room, the single source of truth. */
class OfflineExpenseRepository(
    private val expenseDao: ExpenseDao,
    private val categoryDao: ExpenseCategoryDao,
) : ExpenseRepository {

    override fun observeExpenseDetails(): Flow<List<ExpenseDetails>> =
        expenseDao.observeExpenseDetails().map { rows -> rows.map(ExpenseDetailsRow::toModel) }

    override fun observeCategories(): Flow<List<ExpenseCategory>> =
        categoryDao.observeCategories().map { rows -> rows.map(ExpenseCategoryEntity::toModel) }

    override suspend fun getExpense(id: Long): Expense? = expenseDao.getExpense(id)?.toModel()

    override suspend fun createExpense(expense: Expense): Long = expenseDao.insert(expense.toEntity().copy(id = 0))

    override suspend fun updateExpense(expense: Expense): Boolean = expenseDao.update(expense.toEntity()) > 0

    override suspend fun deleteExpense(id: Long): Boolean = expenseDao.delete(id) > 0

    override suspend fun restoreExpense(expense: Expense): Boolean = try {
        expenseDao.insert(expense.toEntity()) == expense.id
    } catch (conflict: SQLiteConstraintException) {
        // The id was taken again, or the account or category disappeared meanwhile.
        false
    }

    override suspend fun countForAccount(accountId: Long): Int = expenseDao.countForAccount(accountId)

    override suspend fun countForCategory(categoryId: Long): Int = expenseDao.countForCategory(categoryId)

    override suspend fun receiptUris(): Set<String> = expenseDao.receiptUris().toSet()

    override suspend fun getCategory(id: Long): ExpenseCategory? = categoryDao.getCategory(id)?.toModel()

    override suspend fun getCategories(): List<ExpenseCategory> = categoryDao.getCategories().map { it.toModel() }

    override suspend fun createCategory(name: String): Long = categoryDao.insert(ExpenseCategoryEntity(name = name))

    override suspend fun updateCategory(category: ExpenseCategory): Boolean =
        categoryDao.update(category.toEntity()) > 0

    override suspend fun deleteCategory(id: Long): Boolean = try {
        categoryDao.delete(id) > 0
    } catch (inUse: SQLiteConstraintException) {
        false
    }
}

internal fun ExpenseEntity.toModel() = Expense(
    id = id,
    amount = amount,
    currencyCode = currencyCode,
    accountId = accountId,
    categoryId = categoryId,
    date = LocalDate.ofEpochDay(date),
    necessity = Necessity.fromStorageKey(necessity),
    description = description,
    notes = notes,
    receiptUri = receiptUri,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
)

internal fun Expense.toEntity() = ExpenseEntity(
    id = id,
    amount = amount,
    currencyCode = currencyCode,
    accountId = accountId,
    categoryId = categoryId,
    date = date.toEpochDay(),
    necessity = necessity.name,
    description = description,
    notes = notes,
    receiptUri = receiptUri,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
)

internal fun ExpenseCategoryEntity.toModel() = ExpenseCategory(
    id = id,
    name = name,
    defaultKey = DefaultExpenseCategory.fromStorageKey(defaultKey),
    isArchived = isArchived,
)

internal fun ExpenseCategory.toEntity() = ExpenseCategoryEntity(
    id = id,
    name = name,
    defaultKey = defaultKey?.name,
    isArchived = isArchived,
)

internal fun ExpenseDetailsRow.toModel() = ExpenseDetails(
    expense = expense.toModel(),
    category = ExpenseCategory(
        id = expense.categoryId,
        name = categoryName,
        defaultKey = DefaultExpenseCategory.fromStorageKey(categoryDefaultKey),
        isArchived = categoryIsArchived,
    ),
    accountName = accountName,
    accountIsActive = accountIsActive,
)
