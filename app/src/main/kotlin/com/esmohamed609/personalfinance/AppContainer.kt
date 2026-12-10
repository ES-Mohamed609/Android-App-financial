package com.esmohamed609.personalfinance

import android.content.Context
import com.esmohamed609.personalfinance.core.data.RoomTransactionRunner
import com.esmohamed609.personalfinance.core.data.account.OfflineAccountRepository
import com.esmohamed609.personalfinance.core.data.account.RoomAccountBalances
import com.esmohamed609.personalfinance.core.data.expense.FileReceiptStore
import com.esmohamed609.personalfinance.core.data.expense.OfflineExpenseRepository
import com.esmohamed609.personalfinance.core.data.income.OfflineIncomeRepository
import com.esmohamed609.personalfinance.core.data.recurring.OfflineRecurringRepository
import com.esmohamed609.personalfinance.core.data.transfer.OfflineTransferRepository
import com.esmohamed609.personalfinance.core.database.FinanceDatabase
import com.esmohamed609.personalfinance.core.domain.TransactionRunner
import com.esmohamed609.personalfinance.core.domain.account.AccountBalances
import com.esmohamed609.personalfinance.core.datastore.PrivacySettingsStore
import com.esmohamed609.personalfinance.core.domain.account.AccountHistoryChecker
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.dashboard.DashboardUseCases
import com.esmohamed609.personalfinance.core.domain.dashboard.ExpenseDashboardSource
import com.esmohamed609.personalfinance.core.domain.dashboard.IncomeDashboardSource
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseAccountHistorySource
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseUseCases
import com.esmohamed609.personalfinance.core.domain.expense.PruneReceiptsUseCase
import com.esmohamed609.personalfinance.core.domain.income.IncomeAccountHistorySource
import com.esmohamed609.personalfinance.core.domain.income.IncomeUseCases
import com.esmohamed609.personalfinance.core.domain.recurring.RecurringAccountHistorySource
import com.esmohamed609.personalfinance.core.domain.recurring.RecurringRunRequester
import com.esmohamed609.personalfinance.core.domain.recurring.RecurringUseCases
import com.esmohamed609.personalfinance.core.domain.recurring.RepositoryRecurringPoster
import com.esmohamed609.personalfinance.core.domain.TimeProvider
import com.esmohamed609.personalfinance.recurring.RecurringWork
import com.esmohamed609.personalfinance.core.domain.transaction.ObserveActivityUseCase
import com.esmohamed609.personalfinance.core.domain.transfer.TransferAccountHistorySource
import com.esmohamed609.personalfinance.core.domain.transfer.TransferDashboardSource
import com.esmohamed609.personalfinance.core.domain.transfer.TransferUseCases

/** Manual dependency wiring for the whole app. Created once by [FinanceApplication]. */
class AppContainer(context: Context) {

    private val appContext: Context = context.applicationContext

    private val database by lazy { FinanceDatabase.create(context) }

    private val accountRepository by lazy { OfflineAccountRepository(database.accountDao()) }

    private val incomeRepository by lazy {
        OfflineIncomeRepository(database.incomeDao(), database.incomeCategoryDao())
    }

    private val expenseRepository by lazy {
        OfflineExpenseRepository(database.expenseDao(), database.expenseCategoryDao())
    }

    private val receiptStore by lazy { FileReceiptStore(context) }

    private val transferRepository by lazy { OfflineTransferRepository(database.transferDao()) }

    private val recurringRepository by lazy { OfflineRecurringRepository(database.recurringDao()) }

    /** One database transaction around a block; used by the transfer engine and any atomic job. */
    val transactionRunner: TransactionRunner by lazy { RoomTransactionRunner(database) }

    /** Current balance of one account, straight from the ledger (see docs/financial-rules.md). */
    val accountBalances: AccountBalances by lazy { RoomAccountBalances(database.accountDao()) }

    /**
     * Every feature that stores records referencing an account registers a source here, so those
     * accounts can only be archived, never deleted, and their currency stays locked.
     */
    private val accountHistoryChecker by lazy {
        AccountHistoryChecker(
            sources = listOf(
                IncomeAccountHistorySource(incomeRepository),
                ExpenseAccountHistorySource(expenseRepository),
                TransferAccountHistorySource(transferRepository),
                RecurringAccountHistorySource(recurringRepository),
            ),
        )
    }

    val accountUseCases: AccountUseCases by lazy {
        AccountUseCases.create(accountRepository, accountHistoryChecker)
    }

    val incomeUseCases: IncomeUseCases by lazy {
        IncomeUseCases.create(incomeRepository, accountRepository)
    }

    val expenseUseCases: ExpenseUseCases by lazy {
        ExpenseUseCases.create(expenseRepository, accountRepository, receiptStore)
    }

    /** The combined income and expense list of the Activity tab. */
    val observeActivity: ObserveActivityUseCase by lazy {
        ObserveActivityUseCase(incomeRepository, expenseRepository, incomeUseCases.clock)
    }

    /** Removes receipt files that no expense uses any more. */
    val pruneReceipts: PruneReceiptsUseCase by lazy { PruneReceiptsUseCase(expenseRepository, receiptStore) }

    /** Account-to-account transfers; the engine is the only writer of transfers. */
    val transferUseCases: TransferUseCases by lazy {
        TransferUseCases.create(transferRepository, accountRepository, accountBalances, transactionRunner)
    }
    /**
     * The Home dashboard reads every feature's records through these sources. Expenses and
     * transfers add a DashboardEntrySource here; budgets and goals replace the None sources.
     */
    val dashboardUseCases: DashboardUseCases by lazy {
        DashboardUseCases.create(
            accountRepository = accountRepository,
            entrySources = listOf(
                IncomeDashboardSource(incomeRepository),
                ExpenseDashboardSource(expenseRepository),
                TransferDashboardSource(transferRepository),
            ),
        )
    }

    val privacySettings: PrivacySettingsStore by lazy { PrivacySettingsStore.create(context) }

    /**
     * Recurring income and expenses. Generated records go through the income and expense
     * repositories inside [transactionRunner], with the engine's balance rule for expenses.
     */
    val recurringUseCases: RecurringUseCases by lazy {
        val poster = RepositoryRecurringPoster(
            accounts = accountRepository,
            income = incomeRepository,
            expenses = expenseRepository,
            balances = accountBalances,
            timeProvider = TimeProvider.System,
        )
        RecurringUseCases.create(
            repository = recurringRepository,
            accounts = accountRepository,
            categories = poster,
            poster = poster,
            runner = transactionRunner,
            runRequester = RecurringRunRequester { RecurringWork.runNow(appContext) },
        )
    }
}
