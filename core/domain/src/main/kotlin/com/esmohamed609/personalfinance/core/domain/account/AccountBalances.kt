package com.esmohamed609.personalfinance.core.domain.account

/**
 * Reads an account's current balance straight from the ledger.
 *
 * balance = opening balance + income − expenses − transfers out + transfers in, in minor units of the
 * account's currency. See docs/financial-rules.md. Safe to call inside a TransactionRunner block,
 * where it sees the block's own uncommitted writes.
 */
fun interface AccountBalances {
    /** The balance in minor units, or null when the account doesn't exist. */
    suspend fun balanceOf(accountId: Long): Long?
}
