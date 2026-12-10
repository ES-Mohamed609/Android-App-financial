package com.esmohamed609.personalfinance

import android.content.Context
import com.esmohamed609.personalfinance.core.data.RoomTransactionRunner
import com.esmohamed609.personalfinance.core.data.account.OfflineAccountRepository
import com.esmohamed609.personalfinance.core.data.budget.OfflineBudgetRepository
import com.esmohamed609.personalfinance.core.data.account.RoomAccountBalances
import com.esmohamed609.personalfinance.core.data.expense.FileReceiptStore
import com.esmohamed609.personalfinance.core.data.expense.OfflineExpenseRepository
import com.esmohamed609.personalfinance.core.data.income.OfflineIncomeRepository
import com.esmohamed609.personalfinance.core.data.transfer.OfflineTransferRepository
import com.esmohamed609.personalfinance.core.database.FinanceDatabase
import com.esmohamed609.personalfinance.core.domain.TransactionRunner
import com.esmohamed609.personalfinance.core.domain.account.AccountBalances
import com.esmohamed609.personalfinance.core.datastore.PrivacySettingsStore
import com.esmohamed609.personalfinance.core.domain.account.AccountHistoryChecker
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.budget.BudgetDashboardSource
import com.esmohamed609.personalfinance.core.domain.budget.BudgetUseCases
import com.esmohamed609.personalfinance.core.domain.dashboard.DashboardUseCases
import com.esmohamed609.personalfinance.core.domain.dashboard.ExpenseDashboardSource
import com.esmohamed609.personalfinance.core.domain.dashboard.IncomeDashboardSource
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseAccountHistorySource
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseUseCases
import com.esmohamed609.personalfinance.core.domain.expense.PruneReceiptsUseCase
import com.esmohamed609.personalfinance.core.domain.income.IncomeAccountHistorySource
import com.esmohamed609.personalfinance.core.domain.income.IncomeUseCases
import com.esmohamed609.personalfinance.core.domain.transaction.ObserveActivityUseCase
import com.esmohamed609.personalfinance.core.domain.transfer.TransferAccountHistorySource
import com.esmohamed609.personalfinance.core.domain.transfer.TransferDashboardSource
import com.esmohamed609.personalfinance.core.domain.transfer.TransferUseCases

/** Manual dependency wiring for the whole app. Created once by [FinanceApplication]. */
class AppContainer(context: Context) {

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
            budgets = BudgetDashboardSource(budgetUseCases.observeMonth),
        )
    }

    val privacySettings: PrivacySettingsStore by lazy { PrivacySettingsStore.create(context) }

    /** Monthly category budgets, measured against persisted expenses only. */
    val budgetUseCases: BudgetUseCases by lazy {
        BudgetUseCases.create(OfflineBudgetRepository(database.budgetDao()))
    }
}
