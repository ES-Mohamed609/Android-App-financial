package com.esmohamed609.personalfinance.feature.transfers

import com.esmohamed609.personalfinance.core.domain.TransactionRunner
import com.esmohamed609.personalfinance.core.domain.account.AccountBalances
import com.esmohamed609.personalfinance.core.domain.transfer.TransferRepository
import com.esmohamed609.personalfinance.core.model.transfer.Transfer
import com.esmohamed609.personalfinance.core.model.transfer.TransferDetails
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

/** Transfers kept in memory, with a runner that rolls back on failure, for ViewModel tests. */
class InMemoryTransfers(private val accounts: InMemoryAccountRepository) : TransferRepository {
    private val rows = MutableStateFlow<List<Transfer>>(emptyList())
    private var nextId = 1L
    var failWrites = false
    val all: List<Transfer> get() = rows.value

    override fun observeTransferDetails(): Flow<List<TransferDetails>> =
        combine(rows, accounts.observeAccountsWithBalance()) { list, accountList ->
            val byId = accountList.associateBy { it.account.id }
            list.sortedWith(compareByDescending<Transfer> { it.date }.thenByDescending { it.id }).map {
                TransferDetails(
                    it,
                    byId.getValue(it.fromAccountId).account.name,
                    byId.getValue(it.fromAccountId).account.isActive,
                    byId.getValue(it.toAccountId).account.name,
                    byId.getValue(it.toAccountId).account.isActive,
                )
            }
        }

    override suspend fun getTransfer(id: Long) = rows.value.firstOrNull { it.id == id }

    override suspend fun getByIdempotencyKey(key: String) = rows.value.firstOrNull { it.idempotencyKey == key }

    override suspend fun insert(transfer: Transfer): Long {
        if (failWrites) error("disk I/O error")
        val id = if (transfer.id == 0L) nextId++ else transfer.id
        rows.value = rows.value + transfer.copy(id = id)
        return id
    }

    override suspend fun update(transfer: Transfer): Boolean {
        if (failWrites) error("disk I/O error")
        rows.value = rows.value.map { if (it.id == transfer.id) transfer else it }
        return true
    }

    override suspend fun delete(id: Long): Boolean {
        if (failWrites) error("disk I/O error")
        val before = rows.value.size
        rows.value = rows.value.filterNot { it.id == id }
        return rows.value.size < before
    }

    override suspend fun countForAccount(accountId: Long) =
        rows.value.count { it.fromAccountId == accountId || it.toAccountId == accountId }

    val balances = AccountBalances { id ->
        accounts.all.firstOrNull { it.id == id }?.let { account ->
            account.openingBalance + rows.value.sumOf {
                when (id) {
                    it.toAccountId -> it.amount
                    it.fromAccountId -> -it.amount
                    else -> 0L
                }
            }
        }
    }

    val runner = object : TransactionRunner {
        override suspend fun <T> inTransaction(block: suspend () -> T): T {
            val snapshot = rows.value
            return try {
                block()
            } catch (failure: Throwable) {
                rows.value = snapshot
                throw failure
            }
        }
    }
}
