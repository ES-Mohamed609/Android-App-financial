package com.esmohamed609.personalfinance.feature.budgets

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.esmohamed609.personalfinance.core.designsystem.preview.FinancePreviewSurface
import com.esmohamed609.personalfinance.core.designsystem.preview.ThemePreviews
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.domain.budget.BudgetCalculator
import com.esmohamed609.personalfinance.core.model.budget.BudgetCategory
import com.esmohamed609.personalfinance.core.model.budget.BudgetMonthOverview
import com.esmohamed609.personalfinance.core.model.budget.BudgetPlan
import com.esmohamed609.personalfinance.core.model.budget.CategorySpending
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/** Sample data for previews, screen tests and screenshots: the four budgets from the request. */
internal val PreviewToday: LocalDate = LocalDate.of(2026, 12, 18)

internal object PreviewBudgetCategories {
    val Food = BudgetCategory(1, "Food", "FOOD")
    val Transportation = BudgetCategory(2, "Transportation", "TRANSPORTATION")
    val Shopping = BudgetCategory(3, "Shopping", "SHOPPING")
    val Entertainment = BudgetCategory(6, "Entertainment", "ENTERTAINMENT")
    val Health = BudgetCategory(7, "Health", "HEALTH")
    val Gym = BudgetCategory(100, "Gym", null)
    val all = listOf(Food, Transportation, Shopping, Entertainment, Health, Gym)
}

internal fun previewOverview(
    month: YearMonth = YearMonth.from(PreviewToday),
    today: LocalDate = PreviewToday,
    withBudgets: Boolean = true,
): BudgetMonthOverview {
    val c = PreviewBudgetCategories
    val start = YearMonth.of(2026, 11)
    fun plan(category: BudgetCategory, egp: Long, from: YearMonth = start) =
        BudgetPlan(category.id, category.id, from, egp * 100, "EGP", false, Instant.EPOCH, Instant.EPOCH)
    fun spent(category: BudgetCategory, egp: Long) = CategorySpending(category.id, "EGP", egp * 100)
    val plans = if (withBudgets) {
        listOf(
            plan(c.Food, 3_500),
            plan(c.Food, 4_000, YearMonth.of(2026, 12)),
            plan(c.Transportation, 2_000),
            plan(c.Shopping, 1_500),
            plan(c.Entertainment, 1_000),
            plan(c.Gym, 600, YearMonth.of(2026, 12)),
        )
    } else {
        emptyList()
    }
    return BudgetCalculator.overview(
        month = month,
        today = today,
        plans = plans,
        categories = c.all,
        spending = listOf(
            spent(c.Food, 3_640),
            spent(c.Transportation, 1_150),
            spent(c.Shopping, 820),
            spent(c.Entertainment, 1_080),
            spent(c.Gym, 150),
        ),
        previousSpending = listOf(
            spent(c.Food, 3_300),
            spent(c.Transportation, 1_700),
            spent(c.Shopping, 1_450),
            spent(c.Entertainment, 640),
        ),
    )
}

@ThemePreviews
@Composable
private fun BudgetDashboardPreview() {
    FinancePreviewSurface {
        BudgetDashboardScreen(
            uiState = BudgetUiState.Success(previewOverview()),
            onPreviousMonth = {},
            onNextMonth = {},
            onAddBudget = {},
            onBudgetClick = {},
            onRetry = {},
        )
    }
}

@ThemePreviews
@Composable
private fun BudgetSummaryCardPreview() {
    FinancePreviewSurface {
        BudgetSummaryCard(
            uiState = BudgetUiState.Success(previewOverview()),
            onOpen = {},
            modifier = Modifier.padding(FinanceTheme.spacing.lg),
        )
    }
}
