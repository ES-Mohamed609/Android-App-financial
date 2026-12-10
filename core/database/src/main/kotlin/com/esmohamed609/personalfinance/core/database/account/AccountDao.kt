package com.esmohamed609.personalfinance.core.database.account

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {

    /**
     * Every account with its current balance: the opening balance plus all of its income minus all
     * of its expenses, summed in SQLite as 64-bit integers (exact minor units). Archived accounts
     * keep their records in the sum. Transfers will add and subtract here once they exist.
     */
    @Query(
        """
        SELECT accounts.*,
            accounts.opening_balance
            + COALESCE(
                (SELECT SUM(incomes.amount) FROM incomes WHERE incomes.account_id = accounts.id),
                0
            )
            - COALESCE(
                (SELECT SUM(expenses.amount) FROM expenses WHERE expenses.account_id = accounts.id),
                0
            ) AS current_balance
        FROM accounts
        ORDER BY is_active DESC, created_at ASC, id ASC
        """,
    )
    fun observeAccountsWithBalance(): Flow<List<AccountWithBalanceRow>>

    @Query("SELECT * FROM accounts ORDER BY created_at ASC, id ASC")
    suspend fun getAccounts(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun getAccount(id: Long): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(account: AccountEntity): Long

    @Update
    suspend fun update(account: AccountEntity): Int

    @Query("UPDATE accounts SET is_active = :isActive, archived_at = :archivedAt WHERE id = :id")
    suspend fun setActive(id: Long, isActive: Boolean, archivedAt: Long?): Int

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun delete(id: Long): Int
}
