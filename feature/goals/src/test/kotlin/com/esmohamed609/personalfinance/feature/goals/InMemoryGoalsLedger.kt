package com.esmohamed609.personalfinance.feature.goals

import com.esmohamed609.personalfinance.core.domain.TransactionRunner
import com.esmohamed609.personalfinance.core.domain.account.AccountBalances
import com.esmohamed609.personalfinance.core.domain.account.AccountRepository
import com.esmohamed609.personalfinance.core.domain.savings.SavingsGoalWithBalance
import com.esmohamed609.personalfinance.core.domain.savings.SavingsRepository
import com.esmohamed609.personalfinance.core.domain.transfer.TransferRepository
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.savings.SavingsGoal
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovement
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovementType
import com.esmohamed609.personalfinance.core.model.transfer.Transfer
import com.esmohamed609.personalfinance.core.model.transfer.TransferDetails
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import java.time.Instant

/**
 * Accounts, transfers and goals in memory, wired so balances include transfers. The feature tests
 * run the real transfer engine and savings use cases on top of it.
 */
class InMemoryGoalsLedger {
    private val accounts = MutableStateFlow<List<Account>>(emptyList())
    private val transfers = MutableStateFlow<List<Transfer>>(emptyList())
    private val goals = MutableStateFlow<List<SavingsGoal>>(emptyList())
    private var nextAccountId = 1L
    private var nextTransferId = 1L
    private var nextGoalId = 1L

    /** Makes the next transfer insert throw, as a database failure would. */
    var failNextInsert = false

    val allTransfers: List<Transfer> get() = transfers.value

    fun balance(id: Long): Long {
        val account = accounts.value.first { it.id == id }
        return transfers.value.fold(account.openingBalance) { acc, t ->
            when (id) {
                t.toAccountId -> acc + t.amount
                t.fromAccountId -> acc - t.amount
                else -> acc
            }
        }
    }

    val accountRepository = object : AccountRepository {
        override fun observeAccountsWithBalance(): Flow<List<AccountWithBalance>> =
            combine(accounts, transfers) { list, _ -> list.map { AccountWithBalance(it, balance(it.id)) } }

        override suspend fun getAccount(id: Long) = accounts.value.firstOrNull { it.id == id }

        override suspend fun getAccounts() = accounts.value

        override suspend fun createAccount(account: Account): Long {
            val id = nextAccountId++
            accounts.update { it + account.copy(id = id) }
            return id
        }

        override suspend fun updateAccount(account: Account) =
            accounts.update { list -> list.map { if (it.id == account.id) account else it } }

        override suspend fun setArchived(id: Long, archivedAt: Instant?): Boolean {
            accounts.update { list -> list.map { if (it.id == id) it.copy(isActive = archivedAt == null, archivedAt = archivedAt) else it } }
            return true
        }

        override suspend fun deleteAccount(id: Long): Boolean {
            accounts.update { list -> list.filterNot { it.id == id } }
            return true
        }
    }

    val balances = AccountBalances { id -> accounts.value.firstOrNull { it.id == id }?.let { balance(id) } }

    val runner = object : TransactionRunner {
        override suspend fun <T> inTransaction(block: suspend () -> T): T {
            val snapshot = transfers.value
            try {
                return block()
            } catch (failure: Throwable) {
                transfers.value = snapshot
                throw failure
            }
        }
    }

    val transferRepository = object : TransferRepository {
        override fun observeTransferDetails(): Flow<List<TransferDetails>> = emptyFlow()

        override suspend fun getTransfer(id: Long) = transfers.value.firstOrNull { it.id == id }

        override suspend fun getByIdempotencyKey(key: String) = transfers.value.firstOrNull { it.idempotencyKey == key }

        override suspend fun insert(transfer: Transfer): Long {
            if (failNextInsert) {
                failNextInsert = false
                throw IllegalStateException("disk I/O error")
            }
            val id = nextTransferId++
            transfers.update { it + transfer.copy(id = id) }
            return id
        }

        override suspend fun update(transfer: Transfer): Boolean {
            transfers.update { list -> list.map { if (it.id == transfer.id) transfer else it } }
            return true
        }

        override suspend fun delete(id: Long): Boolean {
            transfers.update { list -> list.filterNot { it.id == id } }
            return true
        }

        override suspend fun countForAccount(accountId: Long) =
            transfers.value.count { it.fromAccountId == accountId || it.toAccountId == accountId }
    }

    val savingsRepository = object : SavingsRepository {
        override fun observeGoals(): Flow<List<SavingsGoalWithBalance>> =
            combine(goals, transfers) { list, _ -> list.map { SavingsGoalWithBalance(it, balance(it.fundAccountId)) } }

        override fun observeMovements(goalId: Long): Flow<List<SavingsMovement>> =
            combine(goals, transfers, accounts) { list, rows, accountList ->
                val goal = list.firstOrNull { it.id == goalId } ?: return@combine emptyList()
                rows.filter { it.fromAccountId == goal.fundAccountId || it.toAccountId == goal.fundAccountId }
                    .sortedWith(compareByDescending<Transfer> { it.date }.thenByDescending { it.id })
                    .map { row ->
                        val deposit = row.toAccountId == goal.fundAccountId
                        val other = accountList.first { it.id == if (deposit) row.fromAccountId else row.toAccountId }
                        SavingsMovement(
                            row.id, goalId,
                            if (deposit) SavingsMovementType.DEPOSIT else SavingsMovementType.WITHDRAWAL,
                            row.amount, row.currencyCode, other.id, other.name, row.date, row.notes, row.createdAt,
                        )
                    }
            }

        override suspend fun getGoal(id: Long) = goals.value.firstOrNull { it.id == id }

        override suspend fun getGoals() = goals.value

        override suspend fun balanceOf(goalId: Long) = balance(getGoal(goalId)!!.fundAccountId)

        override suspend fun movementCount(goalId: Long) =
            getGoal(goalId)?.let { transferRepository.countForAccount(it.fundAccountId) } ?: 0

        override suspend fun createGoal(goal: SavingsGoal, fundAccount: Account): Long {
            val accountId = accountRepository.createAccount(fundAccount)
            val id = nextGoalId++
            goals.update { it + goal.copy(id = id, fundAccountId = accountId) }
            return id
        }

        override suspend fun updateGoal(goal: SavingsGoal) =
            goals.update { list -> list.map { if (it.id == goal.id) goal else it } }

        override suspend fun deleteGoal(id: Long): Boolean {
            val goal = getGoal(id) ?: return false
            goals.update { list -> list.filterNot { it.id == id } }
            accountRepository.deleteAccount(goal.fundAccountId)
            return true
        }
    }
}
