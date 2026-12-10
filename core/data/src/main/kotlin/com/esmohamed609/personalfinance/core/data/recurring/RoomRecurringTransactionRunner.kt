package com.esmohamed609.personalfinance.core.data.recurring

import androidx.room.withTransaction
import com.esmohamed609.personalfinance.core.database.FinanceDatabase
import com.esmohamed609.personalfinance.core.domain.recurring.RecurringTransactionRunner

/** Runs a block in one Room transaction; an exception rolls everything back. */
class RoomRecurringTransactionRunner(private val database: FinanceDatabase) : RecurringTransactionRunner {
    override suspend fun <T> inTransaction(block: suspend () -> T): T = database.withTransaction { block() }
}
