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
     * Every account with its current balance.
     *
     * There are no transactions yet, so the balance is the opening balance. When a transactions
     * table is added, extend this query with a LEFT JOIN that sums the account's movements.
     */
    @Query(
        """
        SELECT accounts.*, accounts.opening_balance AS current_balance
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
