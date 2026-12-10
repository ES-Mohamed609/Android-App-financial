package com.esmohamed609.personalfinance.core.domain.dashboard

import com.esmohamed609.personalfinance.core.domain.TimeProvider
import com.esmohamed609.personalfinance.core.domain.account.AccountRepository
import com.esmohamed609.personalfinance.core.domain.account.ObserveAccountsOverviewUseCase
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardEntry
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardPeriod
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Dashboard use cases, grouped for manual dependency wiring. */
class DashboardUseCases(
    val observeDashboard: ObserveDashboardUseCase,
    private val timeProvider: TimeProvider,
    private val zone: () -> ZoneId,
) {
    // atZone instead of LocalDate.ofInstant, which needs API 34.
    fun today(): LocalDate = timeProvider.now().atZone(zone()).toLocalDate()

    companion object {
        fun create(
            accountRepository: AccountRepository,
            entrySources: List<DashboardEntrySource>,
            budgets: BudgetUsageSource = BudgetUsageSource.None,
            goals: SavingsGoalsSource = SavingsGoalsSource.None,
            timeProvider: TimeProvider = TimeProvider.System,
            zone: () -> ZoneId = { ZoneId.systemDefault() },
        ) = DashboardUseCases(
            observeDashboard = ObserveDashboardUseCase(
                ObserveAccountsOverviewUseCase(accountRepository),
                entrySources,
                budgets,
                goals,
            ),
            timeProvider = timeProvider,
            zone = zone,
        )
    }
}

/** Live dashboard figures for the period the user picked, straight from the local database. */
@OptIn(ExperimentalCoroutinesApi::class)
class ObserveDashboardUseCase(
    private val observeAccounts: ObserveAccountsOverviewUseCase,
    private val entrySources: List<DashboardEntrySource>,
    private val budgets: BudgetUsageSource,
    private val goals: SavingsGoalsSource,
) {
    operator fun invoke(period: Flow<DashboardPeriod>): Flow<DashboardSummary> =
        period.flatMapLatest { current ->
            combine(
                observeAccounts(),
                observeAllEntries(),
                budgets.observeUsage(budgetMonth(current)),
                goals.observeGoals(),
            ) { overview, entries, budgetList, goalList ->
                DashboardCalculator.summarize(current, overview, entries, budgetList, goalList)
            }
        }

    private fun observeAllEntries(): Flow<List<DashboardEntry>> =
        if (entrySources.isEmpty()) {
            flowOf(emptyList())
        } else {
            combine(entrySources.map { it.observeEntries() }) { lists -> lists.flatMap { it } }
        }

    /** Budgets are monthly: a custom range shows the month it ends in. */
    private fun budgetMonth(period: DashboardPeriod): YearMonth = when (period) {
        is DashboardPeriod.Month -> period.month
        is DashboardPeriod.Custom -> YearMonth.from(period.end)
    }
}
