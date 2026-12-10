package com.esmohamed609.personalfinance.core.domain.savings

import com.esmohamed609.personalfinance.core.domain.account.FakeAccountRepository
import com.esmohamed609.personalfinance.core.domain.transfer.Transfer
import com.esmohamed609.personalfinance.core.domain.transfer.TransferEngine
import com.esmohamed609.personalfinance.core.domain.transfer.TransferPurpose
import com.esmohamed609.personalfinance.core.domain.transfer.TransferRequest
import com.esmohamed609.personalfinance.core.domain.transfer.TransferResult
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.savings.SavingsGoal
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovement
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovementType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.time.LocalDate

/**
 * In-memory stand-in for the database: accounts, goals and a transfer table, with a transfer engine
 * that follows the real engine's rules (same currency, idempotency key, no account below zero).
 */
class FakeSavingsLedger(
    val accounts: FakeAccountRepository = FakeAccountRepository(),
) : SavingsRepository, TransferEngine {

    data class Row(
        val id: Long,
        val from: Long,
        val to: Long,
        val amount: Long,
        val date: LocalDate,
        val notes: String,
        val key: String,
        val purpose: TransferPurpose,
        val createdAt: Instant,
    )

    private val goals = MutableStateFlow<List<SavingsGoal>>(emptyList())
    val transfers = MutableStateFlow<List<Row>>(emptyList())
    private var nextGoalId = 1L
    private var nextTransferId = 1L

    /** Set to make the next transfer fail as if the database threw. */
    var failNext: Throwable? = null

    fun balance(accountId: Long): Long {
        val opening = accounts.all.first { it.id == accountId }.openingBalance
        return transfers.value.fold(opening) { acc, t ->
            when (accountId) {
                t.to -> acc + t.amount
                t.from -> acc - t.amount
                else -> acc
            }
        }
    }

    /** Sum of every account, funds included: what total wealth must equal. */
    fun sumOfAllAccounts(currency: String = "EGP"): Long =
        accounts.all.filter { it.currencyCode == currency }.sumOf { balance(it.id) }

    // region TransferEngine
    override suspend fun execute(request: TransferRequest): TransferResult {
        failNext?.let { failNext = null; return TransferResult.Failed(it) }
        transfers.value.firstOrNull { it.key == request.idempotencyKey }?.let {
            return TransferResult.Duplicate(transferModel(it.id))
        }
        val from = accounts.getAccount(request.fromAccountId)
        val to = accounts.getAccount(request.toAccountId)
        if (from == null || to == null || from.currencyCode != to.currencyCode || request.amount <= 0 ||
            !from.isActive || !to.isActive
        ) {
            return TransferResult.Invalid(setOf("invalid"))
        }
        val available = balance(from.id)
        if (available < request.amount) {
            return TransferResult.InsufficientFunds(from.id, available, request.amount)
        }
        val id = nextTransferId++
        transfers.update {
            it + Row(id, from.id, to.id, request.amount, request.date, request.notes, request.idempotencyKey, request.purpose, Instant.ofEpochSecond(id))
        }
        return TransferResult.Executed(transferModel(id))
    }
    // endregion

    // region SavingsRepository
    override fun observeGoals(): Flow<List<SavingsGoalWithBalance>> =
        combine(goals, transfers) { list, _ -> list.map { SavingsGoalWithBalance(it, balance(it.fundAccountId)) } }

    override fun observeMovements(goalId: Long): Flow<List<SavingsMovement>> = transfers.map { rows ->
        val goal = goals.value.firstOrNull { it.id == goalId } ?: return@map emptyList()
        rows.filter { it.from == goal.fundAccountId || it.to == goal.fundAccountId }
            .sortedWith(compareByDescending<Row> { it.date }.thenByDescending { it.createdAt })
            .map { row ->
                val deposit = row.to == goal.fundAccountId
                val other = accounts.all.first { it.id == if (deposit) row.from else row.to }
                SavingsMovement(
                    transferId = row.id,
                    goalId = goalId,
                    type = if (deposit) SavingsMovementType.DEPOSIT else SavingsMovementType.WITHDRAWAL,
                    amount = row.amount,
                    currencyCode = goal.currencyCode,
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

    override suspend fun movementCount(goalId: Long): Int {
        val fund = getGoal(goalId)?.fundAccountId ?: return 0
        return transfers.value.count { it.from == fund || it.to == fund }
    }

    override suspend fun createGoal(goal: SavingsGoal, fundAccount: Account): Long {
        val accountId = accounts.createAccount(fundAccount)
        val id = nextGoalId++
        goals.update { it + goal.copy(id = id, fundAccountId = accountId) }
        return id
    }

    override suspend fun updateGoal(goal: SavingsGoal) {
        goals.update { list -> list.map { if (it.id == goal.id) goal else it } }
        accounts.getAccount(goal.fundAccountId)?.let { accounts.updateAccount(it.copy(name = goal.name, color = goal.color)) }
    }

    override suspend fun deleteGoal(id: Long): Boolean {
        val goal = getGoal(id) ?: return false
        goals.update { list -> list.filterNot { it.id == id } }
        accounts.deleteAccount(goal.fundAccountId)
        return true
    }
    // endregion

    /** The engine's transfer record for a row; only the id matters to savings. */
    private fun transferModel(id: Long) = Transfer(id)
}
