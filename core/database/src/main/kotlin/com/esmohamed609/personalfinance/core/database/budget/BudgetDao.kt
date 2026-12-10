package com.esmohamed609.personalfinance.core.database.budget

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.esmohamed609.personalfinance.core.database.expense.ExpenseCategoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BudgetDao {

    @Query("SELECT * FROM budgets ORDER BY category_id, effective_month")
    fun observeBudgets(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE category_id = :categoryId ORDER BY effective_month")
    suspend fun getBudgets(categoryId: Long): List<BudgetEntity>

    /** Replaces the version for the same category and month, thanks to the unique index. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(budget: BudgetEntity): Long

    @Query("DELETE FROM budgets WHERE category_id = :categoryId AND effective_month = :month")
    suspend fun delete(categoryId: Long, month: Int): Int

    /** Expense categories in the same order as the expense screens. */
    @Query("SELECT * FROM expense_categories ORDER BY (default_key IS NULL) ASC, id ASC")
    fun observeCategories(): Flow<List<ExpenseCategoryEntity>>

    @Query("SELECT * FROM expense_categories WHERE id = :id")
    suspend fun getCategory(id: Long): ExpenseCategoryEntity?

    /**
     * Expense totals per category and currency for epoch days [startDay]..[endDay], inclusive.
     * Reads only `expenses`: transfers and savings movements are stored elsewhere and never count.
     */
    @Query(
        """
        SELECT category_id, currency_code, SUM(amount) AS total
        FROM expenses
        WHERE date BETWEEN :startDay AND :endDay
        GROUP BY category_id, currency_code
        """,
    )
    fun observeSpending(startDay: Long, endDay: Long): Flow<List<CategorySpendingRow>>
}
