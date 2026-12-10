package com.esmohamed609.personalfinance.core.database.income

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface IncomeDao {

    @Query(
        """
        SELECT incomes.*,
            income_categories.name AS category_name,
            income_categories.default_key AS category_default_key,
            income_categories.is_archived AS category_is_archived,
            accounts.name AS account_name,
            accounts.is_active AS account_is_active
        FROM incomes
        INNER JOIN income_categories ON income_categories.id = incomes.category_id
        INNER JOIN accounts ON accounts.id = incomes.account_id
        ORDER BY incomes.date DESC, incomes.created_at DESC, incomes.id DESC
        """,
    )
    fun observeIncomeDetails(): Flow<List<IncomeDetailsRow>>

    @Query("SELECT * FROM incomes WHERE id = :id")
    suspend fun getIncome(id: Long): IncomeEntity?

    /** Fails on an existing id, which is what Undo relies on to never overwrite a record. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(income: IncomeEntity): Long

    @Update
    suspend fun update(income: IncomeEntity): Int

    @Query("DELETE FROM incomes WHERE id = :id")
    suspend fun delete(id: Long): Int

    @Query("SELECT COUNT(*) FROM incomes WHERE account_id = :accountId")
    suspend fun countForAccount(accountId: Long): Int

    @Query("SELECT COUNT(*) FROM incomes WHERE category_id = :categoryId")
    suspend fun countForCategory(categoryId: Long): Int

    /** Sum of an account's income in minor units; 0 when it has none. */
    @Query("SELECT COALESCE(SUM(amount), 0) FROM incomes WHERE account_id = :accountId")
    suspend fun totalForAccount(accountId: Long): Long
}

@Dao
interface IncomeCategoryDao {

    /** Built-in categories first in seeding order, then the user's in creation order. */
    @Query("SELECT * FROM income_categories ORDER BY (default_key IS NULL) ASC, id ASC")
    fun observeCategories(): Flow<List<IncomeCategoryEntity>>

    @Query("SELECT * FROM income_categories ORDER BY (default_key IS NULL) ASC, id ASC")
    suspend fun getCategories(): List<IncomeCategoryEntity>

    @Query("SELECT * FROM income_categories WHERE id = :id")
    suspend fun getCategory(id: Long): IncomeCategoryEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(category: IncomeCategoryEntity): Long

    @Update
    suspend fun update(category: IncomeCategoryEntity): Int

    @Query("DELETE FROM income_categories WHERE id = :id")
    suspend fun delete(id: Long): Int
}
