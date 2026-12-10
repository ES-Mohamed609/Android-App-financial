package com.esmohamed609.personalfinance.core.domain.savings

import com.esmohamed609.personalfinance.core.domain.dashboard.SavingsGoalsSource
import com.esmohamed609.personalfinance.core.model.dashboard.GoalProgress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Savings goals for the Home dashboard: active goals first, then completed ones that are not
 * archived. Amounts come from the same ledger balance the Goals tab shows.
 */
class SavingsDashboardSource(private val observeOverview: ObserveSavingsOverviewUseCase) : SavingsGoalsSource {
    override fun observeGoals(): Flow<List<GoalProgress>> = observeOverview().map { overview ->
        (overview.activeGoals + overview.completedGoals).map { progress ->
            val goal = progress.goal
            GoalProgress(
                key = "goal:${goal.id}",
                name = goal.name,
                saved = progress.currentAmount,
                target = goal.targetAmount,
                currencyCode = goal.currencyCode,
                targetDate = goal.targetDate,
            )
        }
    }
}
