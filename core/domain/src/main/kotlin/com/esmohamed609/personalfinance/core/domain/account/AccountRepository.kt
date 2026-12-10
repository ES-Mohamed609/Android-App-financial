package com.esmohamed609.personalfinance.core.domain.account

import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/** Local source of truth for accounts. */
interface AccountRepository {
    /** Every account, active and archived, with its current balance. */
    fun observeAccountsWithBalance(): Flow<List<AccountWithBalance>>

    suspend fun getAccount(id: Long): Account?

    suspend fun getAccounts(): List<Account>

    /** Inserts [account] ignoring its id, and returns the new id. */
    suspend fun createAccount(account: Account): Long

    suspend fun updateAccount(account: Account)

    /** Archives when [archivedAt] is not null, restores when it is null. Returns false if missing. */
    suspend fun setArchived(id: Long, archivedAt: Instant?): Boolean

    /** Removes the account row. Callers must go through [DeleteAccountUseCase]. */
    suspend fun deleteAccount(id: Long): Boolean
}
