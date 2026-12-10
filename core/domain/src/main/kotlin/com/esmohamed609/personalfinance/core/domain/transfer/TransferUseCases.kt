package com.esmohamed609.personalfinance.core.domain.transfer

import com.esmohamed609.personalfinance.core.domain.TimeProvider
import com.esmohamed609.personalfinance.core.domain.TransactionRunner
import com.esmohamed609.personalfinance.core.domain.account.AccountBalances
import com.esmohamed609.personalfinance.core.domain.account.AccountHistorySource
import com.esmohamed609.personalfinance.core.domain.account.AccountRepository
import com.esmohamed609.personalfinance.core.domain.dashboard.DashboardEntrySource
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardEntry
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardEntryKind
import com.esmohamed609.personalfinance.core.model.transfer.TransferDetails
import com.esmohamed609.personalfinance.core.model.transfer.TransferPurpose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.ZoneId

/** Transfer use cases, grouped for manual dependency wiring. */
class TransferUseCases(
    val engine: TransferEngine,
    val observeHistory: ObserveTransferHistoryUseCase,
    private val timeProvider: TimeProvider,
    private val zone: () -> ZoneId,
) {
    // atZone instead of LocalDate.ofInstant, which needs API 34.
    fun today(): LocalDate = timeProvider.now().atZone(zone()).toLocalDate()

    companion object {
        fun create(
            transfers: TransferRepository,
            accounts: AccountRepository,
            balances: AccountBalances,
            runner: TransactionRunner,
            timeProvider: TimeProvider = TimeProvider.System,
            zone: () -> ZoneId = { ZoneId.systemDefault() },
        ) = TransferUseCases(
            engine = TransferEngine(transfers, accounts, balances, runner, timeProvider, zone),
            observeHistory = ObserveTransferHistoryUseCase(transfers),
            timeProvider = timeProvider,
            zone = zone,
        )
    }
}

/** Every transfer with its account names, newest date first. */
/**
 * Plain transfers between the user's accounts. Savings deposits and withdrawals are transfers too,
 * but they are listed (and managed) in the goal they belong to, not here.
 */
class ObserveTransferHistoryUseCase(private val repository: TransferRepository) {
    operator fun invoke(): Flow<List<TransferDetails>> =
        repository.observeTransferDetails().map { list -> list.filter { it.transfer.purpose == TransferPurpose.TRANSFER } }
}

/** Counts transfers per account, so accounts with transfers can only be archived. */
class TransferAccountHistorySource(private val repository: TransferRepository) : AccountHistorySource {
    override suspend fun recordCount(accountId: Long): Int = repository.countForAccount(accountId)
}

/**
 * Transfers for the Home dashboard's recent list. They have kind TRANSFER, so the dashboard's
 * income and spending totals, which sum by kind, never include them (docs/financial-rules.md).
 */
class TransferDashboardSource(private val repository: TransferRepository) : DashboardEntrySource {
    override fun observeEntries(): Flow<List<DashboardEntry>> =
        repository.observeTransferDetails().map { list ->
            list.map { details ->
                val transfer = details.transfer
                val route = "${details.fromAccountName} → ${details.toAccountName}"
                DashboardEntry(
                    key = "transfer:${transfer.id}",
                    kind = DashboardEntryKind.TRANSFER,
                    amount = transfer.amount,
                    currencyCode = transfer.currencyCode,
                    date = transfer.date,
                    title = transfer.notes.ifBlank { route },
                    category = route,
                    accountName = details.fromAccountName,
                    createdAt = transfer.createdAt,
                )
            }
        }
}
