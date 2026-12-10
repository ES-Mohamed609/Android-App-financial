package com.esmohamed609.personalfinance.core.domain.savings

import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.savings.SavingsGoal
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovement
import kotlinx.coroutines.flow.Flow

/** A goal with the current balance of its fund account. */
data class SavingsGoalWithBalance(val goal: SavingsGoal, val balance: Long)

/**
 * Local source of truth for savings goals. Money never moves through this repository: deposits and
 * withdrawals go through the transfer engine, and balances and history are read from transfers.
 */
interface SavingsRepository {
    /** Every goal, any status, with its fund balance. Updates whenever a goal or transfer changes. */
    fun observeGoals(): Flow<List<SavingsGoalWithBalance>>

    /** Deposits and withdrawals of one goal, newest first. */
    fun observeMovements(goalId: Long): Flow<List<SavingsMovement>>

    suspend fun getGoal(id: Long): SavingsGoal?

    suspend fun getGoals(): List<SavingsGoal>

    /** Current balance of the goal's fund account. */
    suspend fun balanceOf(goalId: Long): Long

    /** Number of transfers into or out of the goal's fund. */
    suspend fun movementCount(goalId: Long): Int

    /**
     * Creates [fundAccount] and [goal] together in one transaction, pointing the goal at the new
     * account. Ids in the arguments are ignored. Returns the goal id.
     */
    suspend fun createGoal(goal: SavingsGoal, fundAccount: Account): Long

    /** Saves [goal] and renames its fund account to match, in one transaction. */
    suspend fun updateGoal(goal: SavingsGoal)

    /** Removes the goal and its fund account in one transaction. Callers must check history first. */
    suspend fun deleteGoal(id: Long): Boolean
}
