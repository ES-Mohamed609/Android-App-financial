package com.esmohamed609.personalfinance.core.domain

/**
 * Runs a block as one database transaction: every write inside [inTransaction] is committed
 * together, or, if the block throws, none of them is.
 *
 * The Room implementation lives in core:data. Blocks may be nested; the outermost one decides.
 */
interface TransactionRunner {
    suspend fun <T> inTransaction(block: suspend () -> T): T
}
