package com.esmohamed609.personalfinance.feature.recurring

import com.esmohamed609.personalfinance.core.domain.account.AccountRepository
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.Instant

class InMemoryAccountRepository : AccountRepository {
    private val accounts = MutableStateFlow<List<Account>>(emptyList())
    private var nextId = 1L
    val all: List<Account> get() = accounts.value

    override fun observeAccountsWithBalance(): Flow<List<AccountWithBalance>> =
        accounts.map { list -> list.map { AccountWithBalance(it, it.openingBalance) } }

    override suspend fun getAccount(id: Long) = accounts.value.firstOrNull { it.id == id }

    override suspend fun getAccounts() = accounts.value

    override suspend fun createAccount(account: Account): Long {
        val id = nextId++
        accounts.update { it + account.copy(id = id) }
        return id
    }

    override suspend fun updateAccount(account: Account) =
        accounts.update { list -> list.map { if (it.id == account.id) account else it } }

    override suspend fun setArchived(id: Long, archivedAt: Instant?): Boolean {
        if (getAccount(id) == null) return false
        accounts.update { list ->
            list.map { if (it.id == id) it.copy(isActive = archivedAt == null, archivedAt = archivedAt) else it }
        }
        return true
    }

    override suspend fun deleteAccount(id: Long): Boolean {
        val before = accounts.value.size
        accounts.update { list -> list.filterNot { it.id == id } }
        return accounts.value.size < before
    }
}
