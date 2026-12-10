package com.esmohamed609.personalfinance.core.domain.transfer

import com.esmohamed609.personalfinance.core.domain.TransactionRunner
import com.esmohamed609.personalfinance.core.domain.account.AccountBalances
import com.esmohamed609.personalfinance.core.domain.account.FakeAccountRepository
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountColor
import com.esmohamed609.personalfinance.core.model.account.AccountIcon
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.transfer.Transfer
import com.esmohamed609.personalfinance.core.model.transfer.TransferDetails
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import java.time.Instant

/**
 * In-memory ledger with a transaction runner that restores a snapshot when the block throws, the
 * way SQLite rolls back. Failures can be injected at each write.
 */
class FakeLedger {
    val accounts = FakeAccountRepository()
    private val transferRows = MutableStateFlow<List<Transfer>>(emptyList())
    private var nextId = 1L

    /** Extra non-transfer movement per account, standing in for income and expenses. */
    val otherMovements = mutableMapOf<Long, Long>()

    var failOnInsert = false
    var failOnUpdate = false
    var failOnDelete = false

    /** Makes the balance query ignore transfers, to prove the post-write verification rolls back. */
    var balanceIgnoresTransfers = false

    var transactionsStarted = 0
        private set
    var rollbacks = 0
        private set

    val transfers: List<Transfer> get() = transferRows.value

    val repository = object : TransferRepository {
        override fun observeTransferDetails(): Flow<List<TransferDetails>> =
            combine(transferRows, accounts.observeAccountsWithBalance()) { rows, accountList ->
                val byId = accountList.associateBy { it.account.id }
                rows.sortedWith(compareByDescending<Transfer> { it.date }.thenByDescending { it.id }).map {
                    TransferDetails(
                        transfer = it,
                        fromAccountName = byId.getValue(it.fromAccountId).account.name,
                        fromAccountIsActive = byId.getValue(it.fromAccountId).account.isActive,
                        toAccountName = byId.getValue(it.toAccountId).account.name,
                        toAccountIsActive = byId.getValue(it.toAccountId).account.isActive,
                    )
                }
            }

        override suspend fun getTransfer(id: Long) = transferRows.value.firstOrNull { it.id == id }

        override suspend fun getByIdempotencyKey(key: String) = transferRows.value.firstOrNull { it.idempotencyKey == key }

        override suspend fun insert(transfer: Transfer): Long {
            // Write first, then fail, so a missing rollback would leave a half-applied record.
            val id = if (transfer.id == 0L) nextId++ else transfer.id.also { nextId = maxOf(nextId, it + 1) }
            check(transferRows.value.none { it.id == id }) { "UNIQUE constraint failed: transfers.id" }
            check(transferRows.value.none { it.idempotencyKey == transfer.idempotencyKey }) {
                "UNIQUE constraint failed: transfers.idempotency_key"
            }
            check(accounts.all.any { it.id == transfer.fromAccountId } && accounts.all.any { it.id == transfer.toAccountId }) {
                "FOREIGN KEY constraint failed"
            }
            transferRows.value = transferRows.value + transfer.copy(id = id)
            if (failOnInsert) throw IllegalStateException("disk I/O error")
            return id
        }

        override suspend fun update(transfer: Transfer): Boolean {
            if (transferRows.value.none { it.id == transfer.id }) return false
            transferRows.value = transferRows.value.map { if (it.id == transfer.id) transfer else it }
            if (failOnUpdate) throw IllegalStateException("disk I/O error")
            return true
        }

        override suspend fun delete(id: Long): Boolean {
            if (transferRows.value.none { it.id == id }) return false
            transferRows.value = transferRows.value.filterNot { it.id == id }
            if (failOnDelete) throw IllegalStateException("disk I/O error")
            return true
        }

        override suspend fun countForAccount(accountId: Long) =
            transferRows.value.count { it.fromAccountId == accountId || it.toAccountId == accountId }
    }

    val balances = AccountBalances { id -> balanceOf(id) }

    fun balanceOf(id: Long): Long? {
        val account = accounts.all.firstOrNull { it.id == id } ?: return null
        val moved = if (balanceIgnoresTransfers) {
            0L
        } else {
            transferRows.value.sumOf { t ->
                when (id) {
                    t.toAccountId -> t.amount
                    t.fromAccountId -> -t.amount
                    else -> 0L
                }
            }
        }
        return account.openingBalance + (otherMovements[id] ?: 0L) + moved
    }

    /** Sum of every account's balance in [currency]. */
    fun total(currency: String = "EGP"): Long =
        accounts.all.filter { it.currencyCode == currency }.sumOf { balanceOf(it.id)!! }

    val runner = object : TransactionRunner {
        private var depth = 0

        override val isInTransaction: Boolean get() = depth > 0

        override suspend fun <T> inTransaction(block: suspend () -> T): T {
            if (depth > 0) return block()
            transactionsStarted++
            val snapshot = transferRows.value
            val snapshotNextId = nextId
            depth++
            try {
                return block()
            } catch (failure: Throwable) {
                transferRows.value = snapshot
                nextId = snapshotNextId
                rollbacks++
                throw failure
            } finally {
                depth--
            }
        }
    }

    suspend fun account(
        name: String,
        opening: Long,
        currency: String = "EGP",
        active: Boolean = true,
    ): Long {
        val id = accounts.createAccount(
            Account(
                id = 0,
                name = name,
                type = AccountType.CASH,
                currencyCode = currency,
                openingBalance = opening,
                createdAt = Instant.EPOCH,
                icon = AccountIcon.CASH,
                color = AccountColor.EMERALD,
                isActive = true,
            ),
        )
        if (!active) accounts.setArchived(id, Instant.EPOCH)
        return id
    }
}
