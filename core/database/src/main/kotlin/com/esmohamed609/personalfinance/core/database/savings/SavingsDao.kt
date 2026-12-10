package com.esmohamed609.personalfinance.core.database.savings

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SavingsDao {

    /**
     * Every goal with its fund balance, using the same ledger formula as AccountDao.balanceOf
     * (opening + income − expenses − transfers out + transfers in). Only transfers ever reach a fund,
     * but the full formula keeps the two queries identical.
     */
    @Query(
        """
        SELECT savings_goals.*,
            accounts.opening_balance
            + COALESCE((SELECT SUM(incomes.amount) FROM incomes WHERE incomes.account_id = accounts.id), 0)
            - COALESCE((SELECT SUM(expenses.amount) FROM expenses WHERE expenses.account_id = accounts.id), 0)
            - COALESCE((SELECT SUM(transfers.amount) FROM transfers WHERE transfers.from_account_id = accounts.id), 0)
            + COALESCE((SELECT SUM(transfers.amount) FROM transfers WHERE transfers.to_account_id = accounts.id), 0)
            AS balance
        FROM savings_goals
        INNER JOIN accounts ON accounts.id = savings_goals.fund_account_id
        ORDER BY savings_goals.created_at ASC, savings_goals.id ASC
        """,
    )
    fun observeGoalsWithBalance(): Flow<List<SavingsGoalWithBalanceRow>>

    /** Deposits and withdrawals of one goal, newest first. */
    @Query(
        """
        SELECT transfers.id AS transfer_id,
            savings_goals.id AS goal_id,
            transfers.to_account_id = savings_goals.fund_account_id AS is_deposit,
            transfers.amount AS amount,
            transfers.currency_code AS currency_code,
            other.id AS account_id,
            other.name AS account_name,
            transfers.date AS date,
            transfers.notes AS notes,
            transfers.created_at AS created_at
        FROM savings_goals
        INNER JOIN transfers ON transfers.from_account_id = savings_goals.fund_account_id
            OR transfers.to_account_id = savings_goals.fund_account_id
        INNER JOIN accounts AS other ON other.id = CASE
            WHEN transfers.to_account_id = savings_goals.fund_account_id THEN transfers.from_account_id
            ELSE transfers.to_account_id
        END
        WHERE savings_goals.id = :goalId
        ORDER BY transfers.date DESC, transfers.created_at DESC, transfers.id DESC
        """,
    )
    fun observeMovements(goalId: Long): Flow<List<SavingsMovementRow>>

    @Query("SELECT * FROM savings_goals WHERE id = :id")
    suspend fun getGoal(id: Long): SavingsGoalEntity?

    @Query("SELECT * FROM savings_goals ORDER BY created_at ASC, id ASC")
    suspend fun getGoals(): List<SavingsGoalEntity>

    @Query(
        """
        SELECT COUNT(*) FROM transfers
        INNER JOIN savings_goals ON savings_goals.id = :goalId
        WHERE transfers.from_account_id = savings_goals.fund_account_id
            OR transfers.to_account_id = savings_goals.fund_account_id
        """,
    )
    suspend fun movementCount(goalId: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(goal: SavingsGoalEntity): Long

    @Update
    suspend fun update(goal: SavingsGoalEntity): Int

    @Query("DELETE FROM savings_goals WHERE id = :id")
    suspend fun delete(id: Long): Int
}
