package com.esmohamed609.personalfinance.core.domain.transfer

import com.esmohamed609.personalfinance.core.model.transfer.Transfer
import com.esmohamed609.personalfinance.core.model.transfer.TransferDetails
import kotlinx.coroutines.flow.Flow

/**
 * Storage for transfers. Only [TransferEngine] writes through it, always inside a transaction,
 * so balances are checked and kept consistent; everything else only reads.
 */
interface TransferRepository {
    /** Every transfer with its account names, newest date first. */
    fun observeTransferDetails(): Flow<List<TransferDetails>>

    suspend fun getTransfer(id: Long): Transfer?

    suspend fun getByIdempotencyKey(key: String): Transfer?

    /**
     * Inserts [transfer] and returns its id. A zero id gets a new one; any other id is kept (Undo).
     * Throws if the id or the idempotency key already exists, or an account is missing.
     */
    suspend fun insert(transfer: Transfer): Long

    suspend fun update(transfer: Transfer): Boolean

    suspend fun delete(id: Long): Boolean

    /** Transfers that leave or enter the account. */
    suspend fun countForAccount(accountId: Long): Int
}
