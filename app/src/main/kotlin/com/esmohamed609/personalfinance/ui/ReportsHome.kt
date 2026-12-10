package com.esmohamed609.personalfinance.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.esmohamed609.personalfinance.R
import com.esmohamed609.personalfinance.core.designsystem.component.EmptyState
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCard
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.navigation.TopLevelDestination

/**
 * The Reports tab until full reports exist: the monthly budget card on top, which opens the Budget
 * Dashboard, and the reports placeholder below it.
 */
@Composable
internal fun ReportsHome(budgetCard: @Composable () -> Unit, modifier: Modifier = Modifier) {
    val ui = TopLevelDestination.REPORTS.ui
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = FinanceTheme.spacing.screenHorizontal, vertical = FinanceTheme.spacing.lg),
        verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.md),
    ) {
        budgetCard()
        FinanceCard {
            EmptyState(
                title = stringResource(ui.placeholderTitleRes),
                message = stringResource(ui.placeholderMessageRes),
                icon = ui.selectedIcon,
            )
        }
    }
}
