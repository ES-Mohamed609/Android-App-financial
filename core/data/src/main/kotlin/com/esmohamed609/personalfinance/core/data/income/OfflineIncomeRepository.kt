package com.esmohamed609.personalfinance.core.data.income

import android.database.sqlite.SQLiteConstraintException
import com.esmohamed609.personalfinance.core.database.income.IncomeCategoryDao
import com.esmohamed609.personalfinance.core.database.income.IncomeCategoryEntity
import com.esmohamed609.personalfinance.core.database.income.IncomeDao
import com.esmohamed609.personalfinance.core.database.income.IncomeDetailsRow
import com.esmohamed609.personalfinance.core.database.income.IncomeEntity
import com.esmohamed609.personalfinance.core.domain.income.IncomeRepository
import com.esmohamed609.personalfinance.core.model.income.DefaultIncomeCategory
import com.esmohamed609.personalfinance.core.model.income.Income
import com.esmohamed609.personalfinance.core.model.income.IncomeCategory
import com.esmohamed609.personalfinance.core.model.income.IncomeDetails
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate

/** [IncomeRepository] backed by Room, the single source of truth. */
class OfflineIncomeRepository(
    private val incomeDao: IncomeDao,
    private val categoryDao: IncomeCategoryDao,
) : IncomeRepository {

    override fun observeIncomeDetails(): Flow<List<IncomeDetails>> =
        incomeDao.observeIncomeDetails().map { rows -> rows.map(IncomeDetailsRow::toModel) }

    override fun observeCategories(): Flow<List<IncomeCategory>> =
        categoryDao.observeCategories().map { rows -> rows.map(IncomeCategoryEntity::toModel) }

    override suspend fun getIncome(id: Long): Income? = incomeDao.getIncome(id)?.toModel()

    override suspend fun createIncome(income: Income): Long = incomeDao.insert(income.toEntity().copy(id = 0))

    override suspend fun updateIncome(income: Income): Boolean = incomeDao.update(income.toEntity()) > 0

    override suspend fun deleteIncome(id: Long): Boolean = incomeDao.delete(id) > 0

    override suspend fun restoreIncome(income: Income): Boolean = try {
        incomeDao.insert(income.toEntity()) == income.id
    } catch (conflict: SQLiteConstraintException) {
        // The id was taken again, or the account or category disappeared meanwhile.
        false
    }

    override suspend fun countForAccount(accountId: Long): Int = incomeDao.countForAccount(accountId)

    override suspend fun countForCategory(categoryId: Long): Int = incomeDao.countForCategory(categoryId)

    override suspend fun getCategory(id: Long): IncomeCategory? = categoryDao.getCategory(id)?.toModel()

    override suspend fun getCategories(): List<IncomeCategory> = categoryDao.getCategories().map { it.toModel() }

    override suspend fun createCategory(name: String): Long = categoryDao.insert(IncomeCategoryEntity(name = name))

    override suspend fun updateCategory(category: IncomeCategory): Boolean =
        categoryDao.update(category.toEntity()) > 0

    override suspend fun deleteCategory(id: Long): Boolean = try {
        categoryDao.delete(id) > 0
    } catch (inUse: SQLiteConstraintException) {
        false
    }
}

internal fun IncomeEntity.toModel() = Income(
    id = id,
    amount = amount,
    currencyCode = currencyCode,
    accountId = accountId,
    categoryId = categoryId,
    date = LocalDate.ofEpochDay(date),
    description = description,
    notes = notes,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
)

internal fun Income.toEntity() = IncomeEntity(
    id = id,
    amount = amount,
    currencyCode = currencyCode,
    accountId = accountId,
    categoryId = categoryId,
    date = date.toEpochDay(),
    description = description,
    notes = notes,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
)

internal fun IncomeCategoryEntity.toModel() = IncomeCategory(
    id = id,
    name = name,
    defaultKey = DefaultIncomeCategory.fromStorageKey(defaultKey),
    isArchived = isArchived,
)

internal fun IncomeCategory.toEntity() = IncomeCategoryEntity(
    id = id,
    name = name,
    defaultKey = defaultKey?.name,
    isArchived = isArchived,
)

internal fun IncomeDetailsRow.toModel() = IncomeDetails(
    income = income.toModel(),
    category = IncomeCategory(
        id = income.categoryId,
        name = categoryName,
        defaultKey = DefaultIncomeCategory.fromStorageKey(categoryDefaultKey),
        isArchived = categoryIsArchived,
    ),
    accountName = accountName,
    accountIsActive = accountIsActive,
)
