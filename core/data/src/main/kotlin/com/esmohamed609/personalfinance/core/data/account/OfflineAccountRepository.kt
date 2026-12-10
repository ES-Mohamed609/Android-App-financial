package com.esmohamed609.personalfinance.core.data.account

import com.esmohamed609.personalfinance.core.database.account.AccountDao
import com.esmohamed609.personalfinance.core.database.account.AccountEntity
import com.esmohamed609.personalfinance.core.database.account.AccountWithBalanceRow
import com.esmohamed609.personalfinance.core.domain.account.AccountRepository
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountColor
import com.esmohamed609.personalfinance.core.model.account.AccountIcon
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant

/** [AccountRepository] backed by Room, the single source of truth. */
class OfflineAccountRepository(private val dao: AccountDao) : AccountRepository {

    override fun observeAccountsWithBalance(): Flow<List<AccountWithBalance>> =
        dao.observeAccountsWithBalance().map { rows -> rows.map(AccountWithBalanceRow::toModel) }

    override suspend fun getAccount(id: Long): Account? = dao.getAccount(id)?.toModel()

    override suspend fun getAccounts(): List<Account> = dao.getAccounts().map(AccountEntity::toModel)

    override suspend fun createAccount(account: Account): Long = dao.insert(account.toEntity().copy(id = 0))

    override suspend fun updateAccount(account: Account) {
        dao.update(account.toEntity())
    }

    override suspend fun setArchived(id: Long, archivedAt: Instant?): Boolean =
        dao.setActive(id, isActive = archivedAt == null, archivedAt = archivedAt?.toEpochMilli()) > 0

    override suspend fun deleteAccount(id: Long): Boolean = dao.delete(id) > 0
}

internal fun AccountEntity.toModel() = Account(
    id = id,
    name = name,
    type = AccountType.fromStorageKey(type),
    currencyCode = currencyCode,
    openingBalance = openingBalance,
    createdAt = Instant.ofEpochMilli(createdAt),
    icon = AccountIcon.fromStorageKey(icon),
    color = AccountColor.fromArgb(color),
    isActive = isActive,
    archivedAt = archivedAt?.let(Instant::ofEpochMilli),
)

internal fun AccountWithBalanceRow.toModel() = AccountWithBalance(
    account = account.toModel(),
    currentBalance = currentBalance,
)

internal fun Account.toEntity() = AccountEntity(
    id = id,
    name = name,
    type = type.name,
    currencyCode = currencyCode,
    openingBalance = openingBalance,
    createdAt = createdAt.toEpochMilli(),
    icon = icon.name,
    color = color.argb,
    isActive = isActive,
    archivedAt = archivedAt?.toEpochMilli(),
)
