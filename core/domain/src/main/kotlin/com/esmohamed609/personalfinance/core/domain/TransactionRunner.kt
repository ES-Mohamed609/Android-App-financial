package com.esmohamed609.personalfinance.core.domain

/**
 * Runs a block as one database transaction: every write inside [inTransaction] is committed
 * together, or, if the block throws, none of them is.
 *
 * The Room implementation lives in core:data. Blocks may be nested; the outermost one decides,
 * and a failure in an inner block makes the whole outer transaction roll back.
 */
interface TransactionRunner {
    suspend fun <T> inTransaction(block: suspend () -> T): T

    /** True when called inside an open transaction on this thread. */
    val isInTransaction: Boolean get() = false
}
