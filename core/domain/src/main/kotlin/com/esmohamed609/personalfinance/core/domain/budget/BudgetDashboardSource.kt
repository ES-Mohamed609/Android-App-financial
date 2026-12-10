package com.esmohamed609.personalfinance.core.domain.budget

import com.esmohamed609.personalfinance.core.domain.dashboard.BudgetUsageSource
import com.esmohamed609.personalfinance.core.model.dashboard.BudgetUsage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.YearMonth

/** Feeds the Home dashboard's budget card from the same numbers as the Budget Dashboard. */
class BudgetDashboardSource(private val observeMonth: ObserveBudgetMonthUseCase) : BudgetUsageSource {
    override fun observeUsage(month: YearMonth): Flow<List<BudgetUsage>> =
        observeMonth(month).map { overview ->
            overview.items.map { BudgetUsage(it.category.name, it.spent, it.limit, it.currencyCode) }
        }
}
