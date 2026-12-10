package com.esmohamed609.personalfinance

import android.content.Context
import com.esmohamed609.personalfinance.core.data.account.OfflineAccountRepository
import com.esmohamed609.personalfinance.core.data.income.OfflineIncomeRepository
import com.esmohamed609.personalfinance.core.database.FinanceDatabase
import com.esmohamed609.personalfinance.core.datastore.PrivacySettingsStore
import com.esmohamed609.personalfinance.core.domain.account.AccountHistoryChecker
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.dashboard.DashboardUseCases
import com.esmohamed609.personalfinance.core.domain.dashboard.IncomeDashboardSource
import com.esmohamed609.personalfinance.core.domain.analytics.AccountAnalyticsSource
import com.esmohamed609.personalfinance.core.domain.analytics.AnalyticsUseCases
import com.esmohamed609.personalfinance.core.domain.analytics.IncomeAnalyticsSource
import com.esmohamed609.personalfinance.core.domain.income.IncomeAccountHistorySource
import com.esmohamed609.personalfinance.core.domain.income.IncomeUseCases

/** Manual dependency wiring for the whole app. Created once by [FinanceApplication]. */
class AppContainer(context: Context) {

    private val database by lazy { FinanceDatabase.create(context) }

    private val accountRepository by lazy { OfflineAccountRepository(database.accountDao()) }

    private val incomeRepository by lazy {
        OfflineIncomeRepository(database.incomeDao(), database.incomeCategoryDao())
    }

    /**
     * Every feature that stores records referencing an account registers a source here, so those
     * accounts can only be archived, never deleted, and their currency stays locked.
     */
    private val accountHistoryChecker by lazy {
        AccountHistoryChecker(sources = listOf(IncomeAccountHistorySource(incomeRepository)))
    }

    val accountUseCases: AccountUseCases by lazy {
        AccountUseCases.create(accountRepository, accountHistoryChecker)
    }

    val incomeUseCases: IncomeUseCases by lazy {
        IncomeUseCases.create(incomeRepository, accountRepository)
    }

    /**
     * The Home dashboard reads every feature's records through these sources. Expenses and
     * transfers add a DashboardEntrySource here; budgets and goals replace the None sources.
     */
    val dashboardUseCases: DashboardUseCases by lazy {
        DashboardUseCases.create(
            accountRepository = accountRepository,
            entrySources = listOf(IncomeDashboardSource(incomeRepository)),
        )
    }

    val privacySettings: PrivacySettingsStore by lazy { PrivacySettingsStore.create(context) }

    /**
     * Reports and other summaries read every feature's records through these sources. Each feature
     * that stores income, spending, transfers, accounts or budgets adds its source here.
     */
    val analyticsUseCases: AnalyticsUseCases by lazy {
        AnalyticsUseCases.create(
            sources = listOf(
                AccountAnalyticsSource(accountRepository),
                IncomeAnalyticsSource(incomeRepository),
            ),
        )
    }
}
