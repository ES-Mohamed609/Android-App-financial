package com.esmohamed609.personalfinance.core.domain.income

import com.esmohamed609.personalfinance.core.model.income.Income
import com.esmohamed609.personalfinance.core.model.income.IncomeCategory
import com.esmohamed609.personalfinance.core.model.income.IncomeDetails
import kotlinx.coroutines.flow.Flow

/** Local source of truth for income and income categories. */
interface IncomeRepository {
    /** Every income with its category and account, newest date first. */
    fun observeIncomeDetails(): Flow<List<IncomeDetails>>

    /** Every category, archived included: built-in ones first, then the user's in creation order. */
    fun observeCategories(): Flow<List<IncomeCategory>>

    suspend fun getIncome(id: Long): Income?

    /** Inserts [income] ignoring its id, and returns the new id. */
    suspend fun createIncome(income: Income): Long

    suspend fun updateIncome(income: Income): Boolean

    suspend fun deleteIncome(id: Long): Boolean

    /** Puts a deleted income back with its original id and timestamps. */
    suspend fun restoreIncome(income: Income): Boolean

    suspend fun countForAccount(accountId: Long): Int

    suspend fun countForCategory(categoryId: Long): Int

    suspend fun getCategory(id: Long): IncomeCategory?

    suspend fun getCategories(): List<IncomeCategory>

    suspend fun createCategory(name: String): Long

    suspend fun updateCategory(category: IncomeCategory): Boolean

    suspend fun deleteCategory(id: Long): Boolean
}
