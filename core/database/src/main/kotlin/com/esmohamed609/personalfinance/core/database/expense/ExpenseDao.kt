package com.esmohamed609.personalfinance.core.database.expense

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ExpenseDao {

    @Query(
        """
        SELECT expenses.*,
            expense_categories.name AS category_name,
            expense_categories.default_key AS category_default_key,
            expense_categories.is_archived AS category_is_archived,
            accounts.name AS account_name,
            accounts.is_active AS account_is_active
        FROM expenses
        INNER JOIN expense_categories ON expense_categories.id = expenses.category_id
        INNER JOIN accounts ON accounts.id = expenses.account_id
        ORDER BY expenses.date DESC, expenses.created_at DESC, expenses.id DESC
        """,
    )
    fun observeExpenseDetails(): Flow<List<ExpenseDetailsRow>>

    @Query("SELECT * FROM expenses WHERE id = :id")
    suspend fun getExpense(id: Long): ExpenseEntity?

    /** Fails on an existing id, which is what Undo relies on to never overwrite a record. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(expense: ExpenseEntity): Long

    @Update
    suspend fun update(expense: ExpenseEntity): Int

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun delete(id: Long): Int

    @Query("SELECT COUNT(*) FROM expenses WHERE account_id = :accountId")
    suspend fun countForAccount(accountId: Long): Int

    @Query("SELECT COUNT(*) FROM expenses WHERE category_id = :categoryId")
    suspend fun countForCategory(categoryId: Long): Int

    /** Sum of an account's expenses in minor units; 0 when it has none. */
    @Query("SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE account_id = :accountId")
    suspend fun totalForAccount(accountId: Long): Long

    /** Every receipt still referenced, so files no record points at can be removed. */
    @Query("SELECT receipt_uri FROM expenses WHERE receipt_uri IS NOT NULL")
    suspend fun receiptUris(): List<String>
}

@Dao
interface ExpenseCategoryDao {

    /** Built-in categories first in seeding order, then the user's in creation order. */
    @Query("SELECT * FROM expense_categories ORDER BY (default_key IS NULL) ASC, id ASC")
    fun observeCategories(): Flow<List<ExpenseCategoryEntity>>

    @Query("SELECT * FROM expense_categories ORDER BY (default_key IS NULL) ASC, id ASC")
    suspend fun getCategories(): List<ExpenseCategoryEntity>

    @Query("SELECT * FROM expense_categories WHERE id = :id")
    suspend fun getCategory(id: Long): ExpenseCategoryEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(category: ExpenseCategoryEntity): Long

    @Update
    suspend fun update(category: ExpenseCategoryEntity): Int

    @Query("DELETE FROM expense_categories WHERE id = :id")
    suspend fun delete(id: Long): Int
}
