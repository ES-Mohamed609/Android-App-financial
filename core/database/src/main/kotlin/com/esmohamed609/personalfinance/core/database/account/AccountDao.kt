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
     * Every account with its current balance:
     *
     *     opening balance + income − expenses − transfers out + transfers in
     *
     * summed in SQLite as 64-bit integers (exact minor units). Archived accounts keep their records
     * in the sum. Must stay identical to [balanceOf]; see docs/financial-rules.md.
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
            )
            - COALESCE(
                (SELECT SUM(transfers.amount) FROM transfers WHERE transfers.from_account_id = accounts.id),
                0
            )
            + COALESCE(
                (SELECT SUM(transfers.amount) FROM transfers WHERE transfers.to_account_id = accounts.id),
                0
            ) AS current_balance
        FROM accounts
        ORDER BY is_active DESC, created_at ASC, id ASC
        """,
    )
    fun observeAccountsWithBalance(): Flow<List<AccountWithBalanceRow>>

    /**
     * One account's current balance, with the same formula as [observeAccountsWithBalance]; null
     * when the account doesn't exist. Inside a transaction it sees that transaction's own writes,
     * which is what the transfer engine's balance checks rely on.
     */
    @Query(
        """
        SELECT accounts.opening_balance
            + COALESCE((SELECT SUM(incomes.amount) FROM incomes WHERE incomes.account_id = accounts.id), 0)
            - COALESCE((SELECT SUM(expenses.amount) FROM expenses WHERE expenses.account_id = accounts.id), 0)
            - COALESCE((SELECT SUM(transfers.amount) FROM transfers WHERE transfers.from_account_id = accounts.id), 0)
            + COALESCE((SELECT SUM(transfers.amount) FROM transfers WHERE transfers.to_account_id = accounts.id), 0)
        FROM accounts
        WHERE accounts.id = :id
        """,
    )
    suspend fun balanceOf(id: Long): Long?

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
