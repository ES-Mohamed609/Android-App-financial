package com.esmohamed609.personalfinance.core.data.account

import com.esmohamed609.personalfinance.core.database.account.AccountDao
import com.esmohamed609.personalfinance.core.domain.account.AccountBalances

/** [AccountBalances] computed by SQLite from every record of the account. */
class RoomAccountBalances(private val dao: AccountDao) : AccountBalances {
    override suspend fun balanceOf(accountId: Long): Long? = dao.balanceOf(accountId)
}
