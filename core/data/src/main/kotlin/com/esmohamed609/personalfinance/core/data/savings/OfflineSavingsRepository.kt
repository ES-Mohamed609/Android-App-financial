package com.esmohamed609.personalfinance.core.data.savings

import com.esmohamed609.personalfinance.core.data.account.toEntity
import com.esmohamed609.personalfinance.core.database.account.AccountDao
import com.esmohamed609.personalfinance.core.database.savings.SavingsDao
import com.esmohamed609.personalfinance.core.database.savings.SavingsGoalEntity
import com.esmohamed609.personalfinance.core.database.savings.SavingsMovementRow
import com.esmohamed609.personalfinance.core.domain.TransactionRunner
import com.esmohamed609.personalfinance.core.domain.account.AccountBalances
import com.esmohamed609.personalfinance.core.domain.savings.SavingsGoalWithBalance
import com.esmohamed609.personalfinance.core.domain.savings.SavingsRepository
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountColor
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.savings.GoalIcon
import com.esmohamed609.personalfinance.core.model.savings.GoalStatus
import com.esmohamed609.personalfinance.core.model.savings.SavingsGoal
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovement
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovementType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate

/**
 * [SavingsRepository] backed by Room. Goal rows and their fund accounts are always written together
 * in one transaction; money is never written here (the transfer engine does that).
 */
class OfflineSavingsRepository(
    private val dao: SavingsDao,
    private val accountDao: AccountDao,
    private val balances: AccountBalances,
    private val runner: TransactionRunner,
) : SavingsRepository {

    override fun observeGoals(): Flow<List<SavingsGoalWithBalance>> =
        dao.observeGoalsWithBalance().map { rows ->
            rows.map { SavingsGoalWithBalance(it.goal.toModel(), it.balance) }
        }

    override fun observeMovements(goalId: Long): Flow<List<SavingsMovement>> =
        dao.observeMovements(goalId).map { rows -> rows.map(SavingsMovementRow::toModel) }

    override suspend fun getGoal(id: Long): SavingsGoal? = dao.getGoal(id)?.toModel()

    override suspend fun getGoals(): List<SavingsGoal> = dao.getGoals().map(SavingsGoalEntity::toModel)

    override suspend fun balanceOf(goalId: Long): Long {
        val goal = dao.getGoal(goalId) ?: error("Savings goal $goalId not found")
        return balances.balanceOf(goal.fundAccountId) ?: error("Fund account ${goal.fundAccountId} not found")
    }

    override suspend fun movementCount(goalId: Long): Int = dao.movementCount(goalId)

    override suspend fun createGoal(goal: SavingsGoal, fundAccount: Account): Long = runner.inTransaction {
        require(fundAccount.type == AccountType.SAVINGS_FUND) { "A goal's money must live in a SAVINGS_FUND account" }
        val accountId = accountDao.insert(fundAccount.toEntity().copy(id = 0))
        dao.insert(goal.copy(id = 0, fundAccountId = accountId).toEntity())
    }

    override suspend fun updateGoal(goal: SavingsGoal) {
        runner.inTransaction {
            val stored = dao.getGoal(goal.id) ?: return@inTransaction
            // The fund account is fixed at creation; only the goal's own fields change.
            dao.update(goal.copy(fundAccountId = stored.fundAccountId).toEntity())
            accountDao.getAccount(stored.fundAccountId)?.let { fund ->
                accountDao.update(fund.copy(name = goal.name, color = goal.color.argb, currencyCode = goal.currencyCode))
            }
        }
    }

    override suspend fun deleteGoal(id: Long): Boolean = runner.inTransaction {
        val goal = dao.getGoal(id) ?: return@inTransaction false
        // RESTRICT on transfers makes this throw (and roll back) if any money ever moved.
        dao.delete(id)
        accountDao.delete(goal.fundAccountId) > 0
    }
}

internal fun SavingsGoalEntity.toModel() = SavingsGoal(
    id = id,
    fundAccountId = fundAccountId,
    name = name,
    targetAmount = targetAmount,
    currencyCode = currencyCode,
    startDate = LocalDate.ofEpochDay(startDate),
    targetDate = targetDate?.let(LocalDate::ofEpochDay),
    icon = GoalIcon.fromStorageKey(icon),
    color = AccountColor.fromArgb(color),
    status = GoalStatus.fromStorageKey(status),
    createdAt = Instant.ofEpochMilli(createdAt),
    completedAt = completedAt?.let(Instant::ofEpochMilli),
    archivedAt = archivedAt?.let(Instant::ofEpochMilli),
)

internal fun SavingsGoal.toEntity() = SavingsGoalEntity(
    id = id,
    fundAccountId = fundAccountId,
    name = name,
    targetAmount = targetAmount,
    currencyCode = currencyCode,
    startDate = startDate.toEpochDay(),
    targetDate = targetDate?.toEpochDay(),
    icon = icon.name,
    color = color.argb,
    status = status.name,
    createdAt = createdAt.toEpochMilli(),
    completedAt = completedAt?.toEpochMilli(),
    archivedAt = archivedAt?.toEpochMilli(),
)

internal fun SavingsMovementRow.toModel() = SavingsMovement(
    transferId = transferId,
    goalId = goalId,
    type = if (isDeposit) SavingsMovementType.DEPOSIT else SavingsMovementType.WITHDRAWAL,
    amount = amount,
    currencyCode = currencyCode,
    accountId = accountId,
    accountName = accountName,
    date = LocalDate.ofEpochDay(date),
    note = notes,
    createdAt = Instant.ofEpochMilli(createdAt),
)
