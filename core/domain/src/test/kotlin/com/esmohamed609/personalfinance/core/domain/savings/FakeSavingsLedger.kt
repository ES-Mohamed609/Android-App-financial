package com.esmohamed609.personalfinance.core.domain.savings

import com.esmohamed609.personalfinance.core.domain.TimeProvider
import com.esmohamed609.personalfinance.core.domain.TransactionRunner
import com.esmohamed609.personalfinance.core.domain.transfer.FakeLedger
import com.esmohamed609.personalfinance.core.domain.transfer.TransferEngine
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.savings.SavingsGoal
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovement
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovementType
import com.esmohamed609.personalfinance.core.model.transfer.Transfer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import java.time.ZoneOffset

/**
 * In-memory savings storage on top of the transfer engine's [FakeLedger]: deposits and withdrawals
 * run through the real [TransferEngine], so these tests exercise the same balance checks,
 * idempotency and rollback as production. The runner also snapshots goals, the way one SQLite
 * transaction covers both tables.
 */
class FakeSavingsLedger(timeProvider: TimeProvider) : SavingsRepository {

    val ledger = FakeLedger()
    val accounts get() = ledger.accounts

    private val goals = MutableStateFlow<List<SavingsGoal>>(emptyList())
    private val transferRows = MutableStateFlow<List<Transfer>>(emptyList())
    private var nextGoalId = 1L

    /** Makes the next goal update throw, to prove a movement and its status change are atomic. */
    var failNextGoalUpdate = false

    /**
     * Behaves like SQLite under Room: nested blocks join the outer transaction, and if any nested
     * block fails the whole transaction rolls back at the end, even when the failure was caught.
     */
    val runner = object : TransactionRunner {
        private var depth = 0
        private var doomed = false

        override suspend fun <T> inTransaction(block: suspend () -> T): T {
            if (depth > 0) {
                depth++
                try {
                    return block()
                } catch (failure: Throwable) {
                    doomed = true
                    throw failure
                } finally {
                    depth--
                }
            }
            val goalSnapshot = goals.value
            val transferIds = ledger.transfers.map { it.id }.toSet()
            fun rollback() {
                goals.value = goalSnapshot
                ledger.transfers.filter { it.id !in transferIds }.forEach { row ->
                    // Direct removal, bypassing injected failures.
                    ledger.failOnDelete = false
                    kotlinx.coroutines.runBlocking { ledger.repository.delete(row.id) }
                }
                rollbacks++
            }
            depth++
            doomed = false
            try {
                val result = block()
                if (doomed) rollback()
                return result
            } catch (failure: Throwable) {
                rollback()
                throw failure
            } finally {
                depth--
                refreshTransfers()
            }
        }
    }

    var rollbacks = 0
        private set

    val engine = TransferEngine(
        transfers = ledger.repository,
        accounts = ledger.accounts,
        balances = ledger.balances,
        runner = runner,
        timeProvider = timeProvider,
        zone = { ZoneOffset.UTC },
    )

    val transfers: List<Transfer> get() = ledger.transfers

    private fun refreshTransfers() {
        transferRows.value = ledger.transfers
    }

    fun balance(accountId: Long): Long = ledger.balanceOf(accountId)!!

    /** Sum of every account, goal funds included: what total wealth must equal. */
    fun sumOfAllAccounts(currency: String = "EGP"): Long = ledger.total(currency)

    override fun observeGoals(): Flow<List<SavingsGoalWithBalance>> =
        combine(goals, transferRows) { list, _ -> list.map { SavingsGoalWithBalance(it, balance(it.fundAccountId)) } }

    override fun observeMovements(goalId: Long): Flow<List<SavingsMovement>> =
        combine(goals, transferRows) { list, rows ->
            val goal = list.firstOrNull { it.id == goalId } ?: return@combine emptyList()
            rows.filter { it.fromAccountId == goal.fundAccountId || it.toAccountId == goal.fundAccountId }
                .sortedWith(compareByDescending<Transfer> { it.date }.thenByDescending { it.createdAt }.thenByDescending { it.id })
                .map { row ->
                    val deposit = row.toAccountId == goal.fundAccountId
                    val other = accounts.all.first { it.id == if (deposit) row.fromAccountId else row.toAccountId }
                    SavingsMovement(
                        transferId = row.id,
                        goalId = goalId,
                        type = if (deposit) SavingsMovementType.DEPOSIT else SavingsMovementType.WITHDRAWAL,
                        amount = row.amount,
                        currencyCode = row.currencyCode,
                        accountId = other.id,
                        accountName = other.name,
                        date = row.date,
                        note = row.notes,
                        createdAt = row.createdAt,
                    )
                }
        }

    override suspend fun getGoal(id: Long): SavingsGoal? = goals.value.firstOrNull { it.id == id }

    override suspend fun getGoals(): List<SavingsGoal> = goals.value

    override suspend fun balanceOf(goalId: Long): Long = balance(getGoal(goalId)!!.fundAccountId)

    override suspend fun movementCount(goalId: Long): Int =
        getGoal(goalId)?.let { ledger.repository.countForAccount(it.fundAccountId) } ?: 0

    override suspend fun createGoal(goal: SavingsGoal, fundAccount: Account): Long {
        val accountId = accounts.createAccount(fundAccount)
        val id = nextGoalId++
        goals.update { it + goal.copy(id = id, fundAccountId = accountId) }
        return id
    }

    override suspend fun updateGoal(goal: SavingsGoal) {
        if (failNextGoalUpdate) {
            failNextGoalUpdate = false
            throw IllegalStateException("disk I/O error")
        }
        goals.update { list -> list.map { if (it.id == goal.id) goal else it } }
        accounts.getAccount(goal.fundAccountId)?.let { accounts.updateAccount(it.copy(name = goal.name, color = goal.color)) }
    }

    override suspend fun deleteGoal(id: Long): Boolean {
        val goal = getGoal(id) ?: return false
        goals.update { list -> list.filterNot { it.id == id } }
        accounts.deleteAccount(goal.fundAccountId)
        return true
    }
}
