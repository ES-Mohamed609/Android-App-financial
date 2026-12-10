package com.esmohamed609.personalfinance.core.data

import androidx.room.withTransaction
import com.esmohamed609.personalfinance.core.database.FinanceDatabase
import com.esmohamed609.personalfinance.core.domain.TransactionRunner

/**
 * [TransactionRunner] on Room: the block runs in one SQLite transaction that commits when it
 * returns and rolls back when it throws. Room serializes write transactions, so two blocks never
 * interleave their reads and writes.
 */
class RoomTransactionRunner(private val database: FinanceDatabase) : TransactionRunner {
    override suspend fun <T> inTransaction(block: suspend () -> T): T = database.withTransaction { block() }

    override val isInTransaction: Boolean get() = database.inTransaction()
}
