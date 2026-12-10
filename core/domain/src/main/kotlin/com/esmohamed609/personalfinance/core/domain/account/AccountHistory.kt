package com.esmohamed609.personalfinance.core.domain.account

/**
 * Something that can hold financial records for an account, such as transactions, transfers,
 * budgets or goal contributions.
 *
 * Every feature that stores records pointing at an account must register a source in
 * [AccountHistoryChecker], so an account with history can never be deleted, only archived.
 */
fun interface AccountHistorySource {
    suspend fun recordCount(accountId: Long): Int
}

/** Answers whether an account has any financial history across all registered sources. */
class AccountHistoryChecker(private val sources: List<AccountHistorySource>) {
    suspend fun hasHistory(accountId: Long): Boolean = sources.any { it.recordCount(accountId) > 0 }
}
